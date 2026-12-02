"use client";

import { Suspense, useEffect, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import {
  CheckCircle2,
  XCircle,
  Clock,
  Ticket,
  ArrowLeft,
  Building2,
  Bus,
  MapPin,
} from "lucide-react";
import { bookingService } from "@/lib/services/booking-service";
import { BookingDetailVm } from "@/lib/types";
import { formatCurrency } from "@/lib/format";
import { BookingStepper } from "@/components/booking/BookingStepper";

const MAX_POLL_ATTEMPTS = 20; // 20 x 1.5s = 30s
const POLL_INTERVAL_MS = 1500;

function PaymentResultContent() {
  const searchParams = useSearchParams();
  const bookingId = searchParams.get("bookingId") || "";
  const code = searchParams.get("code") || "";
  const valid = searchParams.get("valid") !== "false";

  const [booking, setBooking] = useState<BookingDetailVm | null>(null);
  const [polling, setPolling] = useState<boolean>(Boolean(bookingId));
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!bookingId) {
      setPolling(false);
      return;
    }

    let cancelled = false;
    let attempts = 0;

    async function pollBooking() {
      while (!cancelled && attempts < MAX_POLL_ATTEMPTS) {
        attempts += 1;
        try {
          const detail = await bookingService.getById(bookingId);
          if (cancelled) return;
          setBooking(detail);
          if (detail.status === "CONFIRMED" || detail.status === "CANCELLED") {
            setPolling(false);
            return;
          }
        } catch (err) {
          if (cancelled) return;
          setError(err instanceof Error ? err.message : "Không thể tra cứu trạng thái đơn hàng.");
          setPolling(false);
          return;
        }
        await new Promise((r) => setTimeout(r, POLL_INTERVAL_MS));
      }
      if (!cancelled) {
        setPolling(false);
      }
    }

    pollBooking();
    return () => {
      cancelled = true;
    };
  }, [bookingId]);

  if (!bookingId) {
    return (
      <div className="mx-auto max-w-xl px-4 py-20 text-center space-y-5">
        <div className="w-16 h-16 bg-rose-100 text-rose-600 rounded-full flex items-center justify-center mx-auto">
          <XCircle size={36} />
        </div>
        <h1 className="text-2xl font-extrabold text-stone-900">Không Tìm Thấy Thông Tin Giao Dịch</h1>
        <p className="text-sm text-stone-500">
          Liên kết phản hồi từ cổng thanh toán thiếu mã đơn hàng hoặc chữ ký không hợp lệ.
        </p>
        <Link
          href="/account/bookings"
          className="inline-flex items-center gap-2 bg-[#0D2B2B] text-white font-semibold text-sm px-6 py-3 rounded-xl"
        >
          <ArrowLeft size={16} /> Về Đơn Đặt Tour Của Tôi
        </Link>
      </div>
    );
  }

  if (polling) {
    return (
      <div className="mx-auto max-w-xl px-4 py-24 text-center space-y-5">
        <div className="w-12 h-12 border-4 border-[#E2603F] border-t-transparent rounded-full animate-spin mx-auto" />
        <h1 className="text-xl font-extrabold text-stone-900">Đang Đối Soát Kết Quả Thanh Toán...</h1>
        <p className="text-sm text-stone-500">
          Hệ thống đang xác nhận giao dịch từ VNPAY IPN và đồng bộ trạng thái vé điện tử của bạn.
        </p>
      </div>
    );
  }

  if (error) {
    return (
      <div className="mx-auto max-w-xl px-4 py-20 text-center space-y-5">
        <div className="w-16 h-16 bg-amber-100 text-amber-600 rounded-full flex items-center justify-center mx-auto">
          <Clock size={36} />
        </div>
        <h1 className="text-2xl font-extrabold text-stone-900">Không Thể Tra Cứu Đơn Hàng</h1>
        <p className="text-sm text-stone-500">{error}</p>
        <Link
          href="/account/bookings"
          className="inline-flex items-center gap-2 bg-[#0D2B2B] text-white font-semibold text-sm px-6 py-3 rounded-xl"
        >
          <ArrowLeft size={16} /> Kiểm Tra Đơn Hàng Của Tôi
        </Link>
      </div>
    );
  }

  if (booking?.status === "CONFIRMED") {
    return (
      <div className="mx-auto max-w-4xl px-4 sm:px-6 py-10 space-y-8">
        <div className="rounded-3xl border border-[#e7e0d3] bg-white px-4 sm:px-8 py-5 shadow-sm">
          <BookingStepper currentStep={4} />
        </div>

        <div className="rounded-3xl border border-[#e7e0d3] bg-white p-8 text-center space-y-6 shadow-sm">
          <div className="w-16 h-16 bg-emerald-100 text-emerald-600 rounded-full flex items-center justify-center mx-auto shadow-md">
            <CheckCircle2 size={36} />
          </div>
          <div className="space-y-2">
            <h1 className="text-2xl font-extrabold text-stone-900">Thanh Toán Thành Công &amp; Đã Xuất Vé!</h1>
            <p className="text-stone-500 text-sm">
              Mã vé điện tử của bạn:{" "}
              <strong className="font-mono text-stone-900">{booking.bookingCode}</strong> · Tổng thanh toán:{" "}
              <strong className="text-[#E2603F]">{formatCurrency(booking.totalAmount)}</strong>
            </p>
          </div>

          <div className="text-left bg-[#FBF8F2] border border-[#e7e0d3] rounded-2xl p-5 space-y-2.5 text-xs text-stone-700 max-w-lg mx-auto">
            <p className="font-bold text-stone-900 text-sm flex items-center gap-2">
              <Ticket size={15} className="text-[#E2603F]" />
              {booking.tourTitle || "Thông tin chuyến đi"}
            </p>
            <p className="flex items-center gap-1.5">
              <Building2 size={14} className="text-[#D4A24C] shrink-0" />
              <span>
                <strong>Khách sạn:</strong> {booking.hotelName || "Theo chương trình tour"}
              </span>
            </p>
            <p className="flex items-center gap-1.5">
              <Bus size={14} className="text-teal-700 shrink-0" />
              <span>
                <strong>Điểm đón:</strong> {booking.pickupLocation || "Theo thông báo hướng dẫn viên"}
              </span>
            </p>
            <p className="flex items-center gap-1.5">
              <MapPin size={14} className="text-[#E2603F] shrink-0" />
              <span>
                <strong>Điểm trả:</strong> {booking.dropoffLocation || "Điểm đón ban đầu"}
              </span>
            </p>
          </div>

          <div className="pt-2 flex flex-wrap justify-center gap-4">
            <Link
              href={`/account/bookings/${booking.bookingId}`}
              className="bg-[#E2603F] hover:bg-[#d55333] text-white font-semibold text-sm px-6 py-3 rounded-xl shadow-md transition-all"
            >
              Xem Vé Điện Tử &amp; Mã QR
            </Link>
            <Link
              href="/account/bookings"
              className="bg-[#0D2B2B] hover:bg-[#123A3A] text-white font-semibold text-sm px-6 py-3 rounded-xl shadow-md transition-all"
            >
              Đơn Đặt Tour Của Tôi
            </Link>
          </div>
        </div>
      </div>
    );
  }

  const isFailed = booking?.status === "CANCELLED" || (code !== "" && code !== "00") || !valid;

  return (
    <div className="mx-auto max-w-2xl px-4 py-16 text-center space-y-6">
      <div
        className={`w-16 h-16 rounded-full flex items-center justify-center mx-auto shadow-md ${
          isFailed ? "bg-rose-100 text-rose-600" : "bg-amber-100 text-amber-600"
        }`}
      >
        {isFailed ? <XCircle size={36} /> : <Clock size={36} />}
      </div>
      <div className="space-y-2">
        <h1 className="text-2xl font-extrabold text-stone-900">
          {isFailed ? "Thanh Toán Không Thành Công / Đã Hủy" : "Đang Chờ Xác Nhận Từ Ngân Hàng"}
        </h1>
        <p className="text-stone-500 text-sm max-w-md mx-auto">
          {isFailed
            ? `Giao dịch không hoàn tất (mã phản hồi: ${code || "N/A"}). Đơn hàng đã được hủy và số chỗ đã được hoàn trả.`
            : "Giao dịch của bạn đang được hệ thống ngân hàng đối soát. Vui lòng kiểm tra lại trong danh sách đơn đặt tour sau ít phút."}
        </p>
      </div>
      <div className="flex flex-wrap justify-center gap-3">
        <Link
          href={`/account/bookings/${bookingId}`}
          className="bg-[#E2603F] hover:bg-[#d55333] text-white font-semibold text-sm px-6 py-3 rounded-xl"
        >
          Xem Chi Tiết Đơn Hàng
        </Link>
        <Link
          href="/tours"
          className="bg-[#0D2B2B] hover:bg-[#123A3A] text-white font-semibold text-sm px-6 py-3 rounded-xl"
        >
          Khám Phá Tour Khác
        </Link>
      </div>
    </div>
  );
}

export default function PaymentResultPage() {
  return (
    <Suspense
      fallback={
        <div className="mx-auto max-w-xl px-4 py-24 text-center text-stone-500">
          Đang tải kết quả thanh toán...
        </div>
      }
    >
      <PaymentResultContent />
    </Suspense>
  );
}
