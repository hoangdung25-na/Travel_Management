"use client";

import { useEffect, useState } from "react";

const FALLBACK_HOLD_DURATION_MS = 15 * 60 * 1000;

/**
 * Đếm ngược thời gian giữ chỗ dựa trên `expiresAt` và `serverTime` từ backend
 * để loại bỏ sai lệch đồng hồ máy khách (clock skew).
 */
export function useCountdown(
  expiresAtIso: string | null,
  serverTimeIso?: string | null,
  fallbackCreatedAtIso?: string | null
) {
  const [remainingMs, setRemainingMs] = useState<number | null>(null);

  useEffect(() => {
    const deadlineMs = expiresAtIso
      ? new Date(expiresAtIso).getTime()
      : fallbackCreatedAtIso
        ? new Date(fallbackCreatedAtIso).getTime() + FALLBACK_HOLD_DURATION_MS
        : null;

    if (!deadlineMs || Number.isNaN(deadlineMs)) {
      setRemainingMs(null);
      return;
    }

    const clockOffsetMs = serverTimeIso ? new Date(serverTimeIso).getTime() - Date.now() : 0;

    function tick() {
      const estimatedServerNow = Date.now() + clockOffsetMs;
      setRemainingMs(Math.max(0, deadlineMs! - estimatedServerNow));
    }
    tick();
    const interval = setInterval(tick, 1000);
    return () => clearInterval(interval);
  }, [expiresAtIso, serverTimeIso, fallbackCreatedAtIso]);

  const expired = remainingMs !== null && remainingMs <= 0;
  const minutes = remainingMs !== null ? Math.floor(remainingMs / 60000) : null;
  const seconds = remainingMs !== null ? Math.floor((remainingMs % 60000) / 1000) : null;

  return { remainingMs, minutes, seconds, expired };
}
