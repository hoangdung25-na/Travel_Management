"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useState,
  ReactNode,
} from "react";
import Cookies from "js-cookie";
import { useRouter } from "next/navigation";
import { authService } from "./services/auth-service";
import {
  ACCESS_TOKEN_COOKIE,
  REFRESH_TOKEN_COOKIE,
  clearSession,
} from "./api-client";
import { LoginRequest, RegisterRequest, UserProfileVm, UserRole } from "./types";

interface AuthContextValue {
  user: UserProfileVm | null;
  roles: UserRole[];
  isLoading: boolean;
  isAuthenticated: boolean;
  login: (payload: LoginRequest) => Promise<UserProfileVm>;
  loginWithGoogle: (idToken: string) => Promise<UserProfileVm>;
  register: (payload: RegisterRequest) => Promise<void>;
  logout: () => Promise<void>;
  refreshUser: () => Promise<void>;
  switchRole: (role: UserRole) => void;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserProfileVm | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const router = useRouter();

  const refreshUser = useCallback(async () => {
    const token = Cookies.get(ACCESS_TOKEN_COOKIE);
    const refreshToken = Cookies.get(REFRESH_TOKEN_COOKIE);

    if (!token && !refreshToken) {
      setUser(null);
      setIsLoading(false);
      return;
    }

    try {
      const profile = await authService.getProfile();
      setUser(profile);
      localStorage.setItem("tm_user_profile", JSON.stringify(profile));
    } catch {
      // Token hết hạn / bị thu hồi / không hợp lệ -> xóa sạch session, không fallback cache cũ
      clearSession();
      setUser(null);
    } finally {
      setIsLoading(false);
    }
  }, []);

  useEffect(() => {
    const timer = setTimeout(() => {
      void refreshUser();
    }, 0);
    return () => clearTimeout(timer);
  }, [refreshUser]);

  useEffect(() => {
    const onSessionExpired = () => {
      setUser(null);
    };
    window.addEventListener("tm:session-expired", onSessionExpired);
    return () => window.removeEventListener("tm:session-expired", onSessionExpired);
  }, []);

  const login = useCallback(async (payload: LoginRequest): Promise<UserProfileVm> => {
    const tokens = await authService.login(payload);
    Cookies.set(ACCESS_TOKEN_COOKIE, tokens.accessToken, { expires: 7, sameSite: "lax", path: "/" });
    Cookies.set(REFRESH_TOKEN_COOKIE, tokens.refreshToken, { expires: 7, sameSite: "lax", path: "/" });

    const profile = await authService.getProfile();
    setUser(profile);
    localStorage.setItem("tm_user_profile", JSON.stringify(profile));
    return profile;
  }, []);

  const loginWithGoogle = useCallback(async (idToken: string): Promise<UserProfileVm> => {
    const tokens = await authService.loginWithGoogle({ idToken });
    Cookies.set(ACCESS_TOKEN_COOKIE, tokens.accessToken, { expires: 7, sameSite: "lax", path: "/" });
    Cookies.set(REFRESH_TOKEN_COOKIE, tokens.refreshToken, { expires: 7, sameSite: "lax", path: "/" });

    const profile = await authService.getProfile();
    setUser(profile);
    localStorage.setItem("tm_user_profile", JSON.stringify(profile));
    return profile;
  }, []);

  const register = useCallback(async (payload: RegisterRequest) => {
    await authService.register(payload);
  }, []);

  const switchRole = useCallback(
    (newRole: UserRole) => {
      if (!user || !user.roles.includes(newRole)) return;
      const updatedRoles = [newRole, ...user.roles.filter((r) => r !== newRole)];
      const updatedUser: UserProfileVm = {
        ...user,
        roles: updatedRoles,
      };
      setUser(updatedUser);
      localStorage.setItem("tm_user_profile", JSON.stringify(updatedUser));

      if (newRole === "ROLE_ADMIN") router.push("/admin");
      else if (newRole === "ROLE_GUIDE") router.push("/guide");
      else router.push("/");
    },
    [user, router]
  );

  const logout = useCallback(async () => {
    const refreshToken = Cookies.get(REFRESH_TOKEN_COOKIE);
    if (refreshToken) {
      await authService.logout(refreshToken).catch(() => {});
    }
    clearSession();
    setUser(null);
    router.push("/login");
  }, [router]);

  const value: AuthContextValue = {
    user,
    roles: user?.roles ?? [],
    isLoading,
    isAuthenticated: !!user,
    login,
    loginWithGoogle,
    register,
    logout,
    refreshUser,
    switchRole,
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth phải dùng bên trong AuthProvider");
  return ctx;
}
