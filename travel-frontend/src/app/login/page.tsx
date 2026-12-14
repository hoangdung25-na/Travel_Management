"use client";

import { Suspense, useEffect, useRef, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import Link from "next/link";
import Script from "next/script";
import { useAuth } from "@/lib/auth-context";
import { useToast } from "@/lib/toast-context";
import { ApiError } from "@/lib/api-client";
import { Button } from "@/components/ui/Button";

function sanitizeRedirect(raw: string | null): string {
  if (!raw) return "/";
  const trimmed = raw.trim();
  // Chặn Open Redirect: chỉ chấp nhận relative path nội bộ bắt đầu bằng "/" và không bắt đầu bằng "//"
  if (!trimmed.startsWith("/") || trimmed.startsWith("//") || trimmed.startsWith("/\\")) {
    return "/";
  }
  return trimmed;
}

function LoginForm() {
  const { login, loginWithGoogle } = useAuth();
  const { notify } = useToast();
  const router = useRouter();
  const searchParams = useSearchParams();
  const redirect = sanitizeRedirect(searchParams.get("redirect"));

  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [loading, setLoading] = useState(false);
  const googleClientId = process.env.NEXT_PUBLIC_GOOGLE_CLIENT_ID?.trim() ?? "";
  const googleClientConfigured = Boolean(googleClientId);

  const googleBtnRef = useRef<HTMLDivElement>(null);

  // Kích hoạt Google Identity Services (chỉ chấp nhận Google ID Token thật để backend verify chữ ký)
  useEffect(() => {
    const clientId = googleClientId;
    if (!clientId) {
      return;
    }

    const initGoogleGsi = () => {
      // @ts-expect-error google GIS window object
      const google = window.google;
      if (google?.accounts?.id) {
        google.accounts.id.initialize({
          client_id: clientId,
          callback: async (response: { credential: string }) => {
            try {
              setLoading(true);
              const profile = await loginWithGoogle(response.credential);
              notify("success", `Đăng nhập Google thành công: ${profile.email}`);
              router.replace(redirect);
              router.refresh();
            } catch (err) {
              if (err instanceof ApiError) notify("error", err.message);
              else notify("error", "Đăng nhập bằng Google thất bại. Vui lòng thử lại.");
            } finally {
              setLoading(false);
            }
          },
          auto_select: false,
          cancel_on_tap_outside: true,
        });

        google.accounts.id.prompt();

        if (googleBtnRef.current) {
          googleBtnRef.current.innerHTML = "";
          google.accounts.id.renderButton(googleBtnRef.current, {
            theme: "outline",
            size: "large",
            width: 350,
            text: "signin_with",
            shape: "rectangular",
            logo_alignment: "left",
          });
        }
      }
    };

    const timer = setInterval(() => {
      // @ts-expect-error google GIS window object
      if (window.google?.accounts?.id) {
        initGoogleGsi();
        clearInterval(timer);
      }
    }, 300);

    return () => clearInterval(timer);
  }, [loginWithGoogle, notify, redirect, router]);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setLoading(true);
    try {
      await login({ username, password });
      notify("success", "Đăng nhập thành công.");
      router.replace(redirect);
      router.refresh();
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Không thể đăng nhập, vui lòng kiểm tra lại tài khoản và mật khẩu.");
    } finally {
      setLoading(false);
    }
  }

  function handleGoogleLoginClick() {
    // @ts-expect-error google GIS window object
    const google = window.google;
    const clientId = process.env.NEXT_PUBLIC_GOOGLE_CLIENT_ID?.trim();

    if (google?.accounts?.id && clientId) {
      google.accounts.id.prompt();
    } else {
      notify(
        "error",
        "Đăng nhập Google chưa được cấu hình (thiếu NEXT_PUBLIC_GOOGLE_CLIENT_ID)."
      );
    }
  }

  return (
    <div className="mx-auto max-w-sm px-4 py-20">
      <p className="text-xs uppercase tracking-[0.2em] text-[#E2603F] mb-2 text-center font-bold">
        Chào mừng trở lại
      </p>
      <h1 className="font-display text-3xl text-center mb-8 font-extrabold text-stone-900">
        Đăng nhập
      </h1>

      <form onSubmit={handleSubmit} className="space-y-4">
        <div>
          <input
            required
            type="email"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            placeholder="Email"
            className="w-full rounded-lg border border-[#e7e0d3] px-4 py-2.5 text-sm bg-white focus:outline-none focus:border-[#E2603F]"
          />
        </div>

        <div>
          <input
            required
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder="Mật khẩu"
            className="w-full rounded-lg border border-[#e7e0d3] px-4 py-2.5 text-sm bg-white focus:outline-none focus:border-[#E2603F]"
          />
          <div className="flex justify-end pt-1.5">
            <Link
              href="/forgot-password"
              className="text-xs text-[#E2603F] hover:underline font-semibold"
            >
              Quên mật khẩu?
            </Link>
          </div>
        </div>

        <Button type="submit" className="w-full font-bold shadow-md" loading={loading}>
          Đăng nhập
        </Button>
      </form>

      <div className="flex items-center gap-3 my-6">
        <div className="flex-1 h-px bg-[#e7e0d3]" />
        <span className="text-xs text-stone-500">hoặc</span>
        <div className="flex-1 h-px bg-[#e7e0d3]" />
      </div>

      {/* Vùng hiển thị nút Google */}
      <div className="space-y-3">
        {googleClientConfigured && (
          <div ref={googleBtnRef} className="w-full flex justify-center min-h-[44px]" />
        )}

        <button
          onClick={handleGoogleLoginClick}
          type="button"
          className="w-full py-2.5 px-4 bg-white border border-[#e7e0d3] hover:border-stone-400 text-stone-700 font-medium rounded-lg text-sm flex items-center justify-center gap-2.5 shadow-sm transition-all hover:bg-[#FBF8F2]"
        >
          <svg className="w-4 h-4 shrink-0" viewBox="0 0 24 24">
            <path
              fill="#4285F4"
              d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z"
            />
            <path
              fill="#34A853"
              d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z"
            />
            <path
              fill="#FBBC05"
              d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.06H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.94l2.85-2.22.81-.63z"
            />
            <path
              fill="#EA4335"
              d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.06l3.66 2.84c.87-2.6 3.3-4.52 6.16-4.52z"
            />
          </svg>
          <span>Đăng nhập bằng Google</span>
        </button>
      </div>

      <p className="text-center text-sm text-stone-600 mt-8">
        Chưa có tài khoản?{" "}
        <Link href="/register" className="text-[#E2603F] font-bold hover:underline">
          Đăng ký ngay
        </Link>
      </p>
    </div>
  );
}

export default function LoginPage() {
  return (
    <>
      <Script src="https://accounts.google.com/gsi/client" strategy="afterInteractive" />
      <Suspense>
        <LoginForm />
      </Suspense>
    </>
  );
}
