import { NextRequest, NextResponse } from "next/server";
import { createRemoteJWKSet, jwtVerify } from "jose";

const ACCESS_TOKEN_COOKIE = "tm_access_token";
const REFRESH_TOKEN_COOKIE = "tm_refresh_token";
const COOKIE_MAX_AGE_SECONDS = 60 * 60 * 24 * 7;

// Internal API base URL để gọi refresh-token & JWKS ở server-side
const INTERNAL_API_BASE_URL =
  process.env.INTERNAL_API_BASE_URL ||
  process.env.NEXT_PUBLIC_API_BASE_URL ||
  "http://localhost:8080";

// JWKS endpoint để xác thực chữ ký RS256 và hạn sử dụng (exp) của JWT.
// Ưu tiên INTERNAL_AUTH_JWKS_URL (Docker internal), mặc định đi qua API Gateway để không phụ thuộc cổng 8081 trực tiếp.
const JWKS_URL =
  process.env.INTERNAL_AUTH_JWKS_URL ||
  `${INTERNAL_API_BASE_URL}/api/v1/auth/.well-known/jwks.json`;

let jwks = createRemoteJWKSet(new URL(JWKS_URL), {
  cooldownDuration: 1000,
  cacheMaxAge: 300_000,
});

// Chống race condition khi nhiều request đồng thời gửi cùng 1 refreshToken (single-use rotation):
// Deduplicate các request đang refresh song song + giữ kết quả trong 5 giây grace window.
type RefreshedTokens = { accessToken: string; refreshToken: string };
const inFlightRefreshes = new Map<string, Promise<RefreshedTokens | null>>();
const recentlyRefreshed = new Map<string, { tokens: RefreshedTokens; expiresAt: number }>();
const REFRESH_GRACE_MS = 5000;

function getGraceRefreshed(refreshToken: string): RefreshedTokens | null {
  const now = Date.now();
  // Dọn các entry hết hạn để tránh rò rỉ bộ nhớ
  if (recentlyRefreshed.size > 200) {
    for (const [key, entry] of recentlyRefreshed.entries()) {
      if (entry.expiresAt <= now) recentlyRefreshed.delete(key);
    }
  }
  const hit = recentlyRefreshed.get(refreshToken);
  if (!hit) return null;
  if (hit.expiresAt <= now) {
    recentlyRefreshed.delete(refreshToken);
    return null;
  }
  return hit.tokens;
}

async function verifyAccessToken(token: string) {
  try {
    return await jwtVerify(token, jwks, { algorithms: ["RS256"] });
  } catch (err: unknown) {
    const code = (err as { code?: string })?.code;
    // Nếu auth-service vừa khởi động lại / xoay vòng key (kid mới), làm mới JWKS 1 lần ngay lập tức
    if (code === "ERR_JWKS_NO_MATCHING_KEY" || code === "ERR_JWKS_MULTIPLE_MATCHING_KEYS") {
      jwks = createRemoteJWKSet(new URL(JWKS_URL), {
        cooldownDuration: 1000,
        cacheMaxAge: 300_000,
      });
      return await jwtVerify(token, jwks, { algorithms: ["RS256"] });
    }
    throw err;
  }
}

interface RouteRule {
  test: (pathname: string) => boolean;
  requiredRole?: string;
}

const PROTECTED_RULES: RouteRule[] = [
  { test: (p) => p === "/admin" || p.startsWith("/admin/"), requiredRole: "ROLE_ADMIN" },
  { test: (p) => p === "/guide" || p.startsWith("/guide/"), requiredRole: "ROLE_GUIDE" },
  { test: (p) => p === "/account" || p.startsWith("/account/") },
  { test: (p) => p === "/checkout" || p.startsWith("/checkout/") },
  { test: (p) => /^\/tours\/[^/]+\/book(?:\/|$)/.test(p) },
];

function extractRoles(payloadRoles: unknown): string[] {
  if (Array.isArray(payloadRoles)) {
    return payloadRoles.map((r) => String(r).trim()).filter(Boolean);
  }
  if (typeof payloadRoles === "string") {
    return payloadRoles
      .split(",")
      .map((r) => r.trim())
      .filter(Boolean);
  }
  return [];
}

function isPrefetchRequest(request: NextRequest): boolean {
  return (
    request.headers.get("next-router-prefetch") === "1" ||
    request.headers.get("purpose") === "prefetch"
  );
}

function redirectToLogin(
  request: NextRequest,
  targetPath: string,
  clearCookies: boolean
) {
  const loginUrl = new URL("/login", request.url);
  loginUrl.searchParams.set("redirect", targetPath);
  const res = NextResponse.redirect(loginUrl);
  res.headers.set("Cache-Control", "no-store, no-cache, must-revalidate");
  if (clearCookies) {
    res.cookies.delete({ name: ACCESS_TOKEN_COOKIE, path: "/" });
    res.cookies.delete({ name: REFRESH_TOKEN_COOKIE, path: "/" });
    res.cookies.delete({ name: "tm_roles", path: "/" });
  }
  return res;
}

function attachSessionCookies(res: NextResponse, tokens: RefreshedTokens) {
  res.headers.set("Cache-Control", "no-store, no-cache, must-revalidate");
  res.cookies.set(ACCESS_TOKEN_COOKIE, tokens.accessToken, {
    path: "/",
    sameSite: "lax",
    maxAge: COOKIE_MAX_AGE_SECONDS,
  });
  res.cookies.set(REFRESH_TOKEN_COOKIE, tokens.refreshToken, {
    path: "/",
    sameSite: "lax",
    maxAge: COOKIE_MAX_AGE_SECONDS,
  });
}

async function tryRefreshSession(
  refreshToken: string
): Promise<RefreshedTokens | null> {
  const cached = getGraceRefreshed(refreshToken);
  if (cached) return cached;

  const existing = inFlightRefreshes.get(refreshToken);
  if (existing) return existing;

  const refreshPromise = (async (): Promise<RefreshedTokens | null> => {
    try {
      const response = await fetch(`${INTERNAL_API_BASE_URL}/api/v1/auth/refresh-token`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ refreshToken }),
        cache: "no-store",
      });

      if (!response.ok) {
        console.warn(`[proxy] Refresh token failed with HTTP ${response.status}`);
        return null;
      }
      const json = (await response.json()) as {
        success?: boolean;
        data?: { accessToken?: string; refreshToken?: string } | null;
      };
      const nextAccess = json?.data?.accessToken;
      const nextRefresh = json?.data?.refreshToken;
      if (!json?.success || !nextAccess || !nextRefresh) return null;

      const tokens: RefreshedTokens = {
        accessToken: nextAccess,
        refreshToken: nextRefresh,
      };
      recentlyRefreshed.set(refreshToken, {
        tokens,
        expiresAt: Date.now() + REFRESH_GRACE_MS,
      });
      return tokens;
    } catch (err) {
      console.warn("[proxy] Refresh token request error:", (err as Error)?.message);
      return null;
    } finally {
      inFlightRefreshes.delete(refreshToken);
    }
  })();

  inFlightRefreshes.set(refreshToken, refreshPromise);
  return refreshPromise;
}

function checkRoleAccess(
  request: NextRequest,
  matchedRule: RouteRule,
  payloadRoles: unknown
): NextResponse | null {
  if (matchedRule.requiredRole) {
    const roles = extractRoles(payloadRoles);
    if (!roles.includes(matchedRule.requiredRole)) {
      const res = NextResponse.redirect(new URL("/", request.url));
      res.headers.set("Cache-Control", "no-store, no-cache, must-revalidate");
      return res;
    }
  }
  return null;
}

export async function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  const fullPath = `${pathname}${search}`;
  const matchedRule = PROTECTED_RULES.find((rule) => rule.test(pathname));
  if (!matchedRule) {
    return NextResponse.next();
  }

  const prefetch = isPrefetchRequest(request);
  const token = request.cookies.get(ACCESS_TOKEN_COOKIE)?.value;
  const refreshToken = request.cookies.get(REFRESH_TOKEN_COOKIE)?.value;

  if (token) {
    try {
      const { payload } = await verifyAccessToken(token);
      const roleDenied = checkRoleAccess(request, matchedRule, payload.roles);
      if (roleDenied) return roleDenied;
      const res = NextResponse.next();
      res.headers.set("Cache-Control", "private, no-cache");
      return res;
    } catch (err: unknown) {
      const errCode = (err as { code?: string })?.code ?? (err as Error)?.message ?? "unknown";
      console.warn(`[proxy] Access token verify failed on ${pathname}: ${errCode}`);
      // Access token hết hạn hoặc key xoay vòng -> thử làm mới bằng refreshToken bên dưới
    }
  }

  // Không tiêu thụ refreshToken dùng-1-lần trên request prefetch ngầm của Next.js
  if (prefetch) {
    return redirectToLogin(request, fullPath, false);
  }

  // Thử làm mới phiên đăng nhập ở server-side nếu vẫn còn refreshToken
  if (refreshToken) {
    const refreshed = await tryRefreshSession(refreshToken);
    if (refreshed) {
      try {
        const { payload } = await verifyAccessToken(refreshed.accessToken);
        const roleDenied = checkRoleAccess(request, matchedRule, payload.roles);
        if (roleDenied) {
          attachSessionCookies(roleDenied, refreshed);
          return roleDenied;
        }

        const res = NextResponse.next();
        attachSessionCookies(res, refreshed);
        return res;
      } catch (err: unknown) {
        const errCode = (err as { code?: string })?.code ?? (err as Error)?.message ?? "unknown";
        console.warn(`[proxy] Refreshed token verify failed on ${pathname}: ${errCode}`);
        // Vẫn lưu lại cặp token mới để không làm mất refreshToken vừa xoay vòng
        const res = redirectToLogin(request, fullPath, false);
        attachSessionCookies(res, refreshed);
        return res;
      }
    }
  }

  return redirectToLogin(request, fullPath, true);
}

export const config = {
  matcher: [
    "/admin/:path*",
    "/guide/:path*",
    "/account/:path*",
    "/checkout/:path*",
    "/tours/:id/book",
  ],
};
