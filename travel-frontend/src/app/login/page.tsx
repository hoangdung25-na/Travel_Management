"use client";

import { Suspense, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import Link from "next/link";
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
  const { login } = useAuth();
  const { notify } = useToast();
  const router = useRouter();
  const searchParams = useSearchParams();
  const redirect = sanitizeRedirect(searchParams.get("redirect"));

  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [loading, setLoading] = useState(false);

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
    <Suspense>
      <LoginForm />
    </Suspense>
  );
}
