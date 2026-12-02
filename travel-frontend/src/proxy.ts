import { NextRequest, NextResponse } from "next/server";
import { createRemoteJWKSet, jwtVerify } from "jose";

const ACCESS_TOKEN_COOKIE = "tm_access_token";

// JWKS endpoint của auth-service để xác thực chữ ký RS256 và hạn sử dụng (exp) của JWT
const JWKS_URL =
  process.env.INTERNAL_AUTH_JWKS_URL ||
  "http://localhost:8081/api/v1/auth/.well-known/jwks.json";

const jwks = createRemoteJWKSet(new URL(JWKS_URL));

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

function redirectToLogin(request: NextRequest, pathname: string) {
  const loginUrl = new URL("/login", request.url);
  loginUrl.searchParams.set("redirect", pathname);
  const res = NextResponse.redirect(loginUrl);
  res.cookies.delete(ACCESS_TOKEN_COOKIE);
  res.cookies.delete("tm_roles");
  return res;
}

export async function proxy(request: NextRequest) {
  const { pathname } = request.nextUrl;
  const matchedRule = PROTECTED_RULES.find((rule) => rule.test(pathname));
  if (!matchedRule) {
    return NextResponse.next();
  }

  const token = request.cookies.get(ACCESS_TOKEN_COOKIE)?.value;
  if (!token) {
    return redirectToLogin(request, pathname);
  }

  try {
    const { payload } = await jwtVerify(token, jwks, {
      algorithms: ["RS256"],
    });

    if (matchedRule.requiredRole) {
      const roles = extractRoles(payload.roles);
      if (!roles.includes(matchedRule.requiredRole)) {
        return NextResponse.redirect(new URL("/", request.url));
      }
    }

    return NextResponse.next();
  } catch {
    // JWT giả mạo, sai chữ ký, hoặc đã hết hạn -> đẩy về /login
    return redirectToLogin(request, pathname);
  }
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
