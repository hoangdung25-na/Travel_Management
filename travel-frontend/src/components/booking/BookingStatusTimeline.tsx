"use client";

import { CheckCircle2, Clock, History, ShieldAlert, UserCheck, Cpu } from "lucide-react";
import { BookingStatus, BookingStatusHistoryVm } from "@/lib/types";
import { formatDateTime } from "@/lib/format";

interface BookingStatusTimelineProps {
  history?: BookingStatusHistoryVm[];
}

const STATUS_TITLE: Record<BookingStatus, string> = {
  PENDING: "Khởi tạo đơn đặt tour",
  SEATS_RESERVED: "Đã giữ chỗ lịch trình",
  PAYMENT_PENDING: "Giữ chỗ thành công · Chờ thanh toán",
  CONFIRMED: "Đã thanh toán & Xác nhận vé điện tử",
  CANCELLED: "Đơn đặt tour đã hủy",
};

function getRoleBadge(role?: string | null): { label: string; className: string } {
  const normalized = (role ?? "").toUpperCase();
  if (normalized.includes("ADMIN")) {
    return {
      label: "Quản trị viên",
      className: "bg-amber-100 text-amber-800 border-amber-200",
    };
  }
  if (normalized.includes("SYSTEM")) {
    return {
      label: "Hệ thống tự động",
      className: "bg-[#0D2B2B]/10 text-[#0D2B2B] border-[#0D2B2B]/20",
    };
  }
  return {
    label: "Khách hàng",
    className: "bg-[#E2603F]/10 text-[#E2603F] border-[#E2603F]/20",
  };
}

export function BookingStatusTimeline({ history }: BookingStatusTimelineProps) {
  if (!history || history.length === 0) {
    return null;
  }

  return (
    <div className="rounded-3xl border border-[#e7e0d3] bg-white p-6 shadow-sm space-y-4">
      <div className="flex items-center justify-between border-b border-[#f5f0e6] pb-3">
        <h3 className="text-base font-bold text-stone-900 flex items-center gap-2">
          <History size={18} className="text-[#E2603F]" />
          Lịch Sử Kiểm Toán &amp; Trạng Thái Đơn Hàng ({history.length})
        </h3>
        <span className="text-[11px] font-semibold text-stone-500">Audit Trail</span>
      </div>

      <ol className="relative border-l-2 border-[#e7e0d3] ml-3 space-y-5 py-1">
        {history.map((item, idx) => {
          const badge = getRoleBadge(item.changedByRole);
          const isCancelled = item.toStatus === "CANCELLED";
          const isConfirmed = item.toStatus === "CONFIRMED";

          return (
            <li key={item.id || idx} className="ml-5 relative">
              <span
                className={`absolute -left-[29px] top-0.5 w-4 h-4 rounded-full border-2 border-white shadow-sm flex items-center justify-center ${
                  isCancelled
                    ? "bg-rose-500"
                    : isConfirmed
                      ? "bg-emerald-600"
                      : "bg-[#E2603F]"
                }`}
              />
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="text-xs sm:text-sm font-bold text-stone-900 flex items-center gap-1.5">
                    {isCancelled ? (
                      <ShieldAlert size={14} className="text-rose-500" />
                    ) : isConfirmed ? (
                      <CheckCircle2 size={14} className="text-emerald-600" />
                    ) : (item.changedByRole ?? "").toUpperCase().includes("SYSTEM") ? (
                      <Cpu size={14} className="text-[#0D2B2B]" />
                    ) : (
                      <UserCheck size={14} className="text-[#E2603F]" />
                    )}
                    {STATUS_TITLE[item.toStatus] || item.toStatus}
                  </span>
                  <span
                    className={`text-[10px] font-bold px-2 py-0.5 rounded-full border ${badge.className}`}
                  >
                    {badge.label}
                  </span>
                </div>

                <span className="text-[11px] font-medium text-stone-400 flex items-center gap-1">
                  <Clock size={11} /> {formatDateTime(item.changedAt)}
                </span>
              </div>

              {item.reason && (
                <p className="mt-1 text-xs text-stone-600 bg-[#FBF8F2] border border-[#e7e0d3] rounded-xl px-3 py-2">
                  {item.reason}
                </p>
              )}
            </li>
          );
        })}
      </ol>
    </div>
  );
}
