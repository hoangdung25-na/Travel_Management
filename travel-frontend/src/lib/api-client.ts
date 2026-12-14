import axios, { AxiosError, InternalAxiosRequestConfig } from "axios";
import Cookies from "js-cookie";
import { ApiResponse, AuthTokenVm } from "./types";
import { resolveErrorMessage, TOKEN_EXPIRED_CODE } from "./error-codes";

export const API_BASE_URL =
  process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";

export const ACCESS_TOKEN_COOKIE = "tm_access_token";
export const REFRESH_TOKEN_COOKIE = "tm_refresh_token";
const LEGACY_ROLES_COOKIE = "tm_roles";

const AUTH_PUBLIC_PATHS = [
  "/api/v1/auth/login",
  "/api/v1/auth/register",
  "/api/v1/auth/refresh-token",
  "/api/v1/auth/logout",
  "/api/v1/auth/google",
  "/api/v1/auth/forgot-password/",
];

// Lỗi nghiệp vụ đã được chuẩn hóa từ ApiResponse, ném ra cho UI bắt và hiển thị.
export class ApiError extends Error {
  code: string;
  errors: string[] | null;
  status?: number;

  constructor(message: string, code: string, errors: string[] | null, status?: number) {
    super(message);
    this.code = code;
    this.errors = errors;
    this.status = status;
  }
}

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
  headers: { "Content-Type": "application/json" },
  timeout: 30000, // Tăng timeout lên 30 giây để xử lý các request AI & Microservices
});

// Zero-Trust: Frontend CHỈ gửi Authorization: Bearer <JWT>.
// Không bao giờ tự gắn X-User-Id / X-User-Roles / X-User-Email từ client.
apiClient.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = Cookies.get(ACCESS_TOKEN_COOKIE);
  if (token) {
    config.headers.set("Authorization", `Bearer ${token}`);
  }
  return config;
});

let isRefreshing = false;
let pendingQueue: Array<{
  resolve: (token: string | null) => void;
  reject: (err: unknown) => void;
}> = [];

export function clearSession() {
  Cookies.remove(ACCESS_TOKEN_COOKIE, { path: "/" });
  Cookies.remove(REFRESH_TOKEN_COOKIE, { path: "/" });
  Cookies.remove(LEGACY_ROLES_COOKIE, { path: "/" });
  if (typeof window !== "undefined") {
    localStorage.removeItem("tm_user_profile");
  }
}

async function performRefresh(): Promise<string | null> {
  const refreshToken = Cookies.get(REFRESH_TOKEN_COOKIE);
  if (!refreshToken) return null;
  try {
    const res = await axios.post<ApiResponse<AuthTokenVm>>(
      `${API_BASE_URL}/api/v1/auth/refresh-token`,
      { refreshToken }
    );
    const data = res.data.data;
    if (!data?.accessToken || !data?.refreshToken) return null;
    Cookies.set(ACCESS_TOKEN_COOKIE, data.accessToken, { expires: 7, sameSite: "lax", path: "/" });
    Cookies.set(REFRESH_TOKEN_COOKIE, data.refreshToken, { expires: 7, sameSite: "lax", path: "/" });
    return data.accessToken;
  } catch {
    return null;
  }
}

function isAuthPublicUrl(url?: string): boolean {
  if (!url) return false;
  return AUTH_PUBLIC_PATHS.some((prefix) => url.includes(prefix));
}

function isProtectedClientPath(pathname: string): boolean {
  return (
    pathname === "/admin" ||
    pathname.startsWith("/admin/") ||
    pathname === "/guide" ||
    pathname.startsWith("/guide/") ||
    pathname === "/account" ||
    pathname.startsWith("/account/") ||
    pathname === "/checkout" ||
    pathname.startsWith("/checkout/") ||
    /^\/tours\/[^/]+\/book(?:\/|$)/.test(pathname)
  );
}

apiClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ApiResponse<unknown>>) => {
    const original = error.config as InternalAxiosRequestConfig & { _retry?: boolean };
    const body = error.response?.data;
    const status = error.response?.status;

    const shouldTryRefresh =
      (status === 401 || body?.code === TOKEN_EXPIRED_CODE) &&
      original &&
      !original._retry &&
      !isAuthPublicUrl(original.url) &&
      Boolean(Cookies.get(REFRESH_TOKEN_COOKIE));

    if (shouldTryRefresh) {
      original._retry = true;

      if (!isRefreshing) {
        isRefreshing = true;
        const newToken = await performRefresh();
        isRefreshing = false;

        if (!newToken) {
          const authErr = new ApiError(
            "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.",
            body?.code ?? "ERR-0401",
            null,
            401
          );
          pendingQueue.forEach((p) => p.reject(authErr));
          pendingQueue = [];
          clearSession();
          if (typeof window !== "undefined") {
            window.dispatchEvent(new Event("tm:session-expired"));
            const currentPath = window.location.pathname;
            if (currentPath !== "/login" && isProtectedClientPath(currentPath)) {
              window.location.href = `/login?redirect=${encodeURIComponent(currentPath + window.location.search)}`;
            }
          }
          return Promise.reject(authErr);
        }

        pendingQueue.forEach((p) => p.resolve(newToken));
        pendingQueue = [];
        original.headers.set("Authorization", `Bearer ${newToken}`);
        return apiClient(original);
      }

      return new Promise((resolve, reject) => {
        pendingQueue.push({
          resolve: (token) => {
            if (!token) {
              reject(error);
              return;
            }
            original.headers.set("Authorization", `Bearer ${token}`);
            resolve(apiClient(original));
          },
          reject,
        });
      });
    }

    const message = resolveErrorMessage(body?.code, body?.message || error.message, body?.errors);
    return Promise.reject(
      new ApiError(message, body?.code ?? "NETWORK_ERROR", body?.errors ?? null, status)
    );
  }
);

// Helper: unwrap ApiResponse.data, ném ApiError nếu success=false
export async function unwrap<T>(promise: Promise<{ data: ApiResponse<T> }>): Promise<T> {
  const res = await promise;
  if (!res.data.success) {
    throw new ApiError(
      resolveErrorMessage(res.data.code, res.data.message, res.data.errors),
      res.data.code,
      res.data.errors
    );
  }
  return res.data.data as T;
}

