"use client";

import { use, useEffect, useState } from "react";
import Link from "next/link";
import {
  Timer,
  ShieldCheck,
  CreditCard,
  CheckCircle2,
  AlertCircle,
  Ticket,
  UserCheck,
  ArrowLeft,
  Building2,
  Bus,
  MapPin,
  Phone,
  Mail,
} from "lucide-react";
import { bookingService } from "@/lib/services/booking-service";
import { paymentService } from "@/lib/services/payment-service";
import { BookingDetailVm, PassengerType, PaymentMethod } from "@/lib/types";
import { formatCurrency, formatDateTime } from "@/lib/format";
import { useCountdown } from "@/lib/use-countdown";
import { useToast } from "@/lib/toast-context";
import { BookingStepper } from "@/components/booking/BookingStepper";

const PAYMENT_METHODS: { value: PaymentMethod; label: string; hint: string }[] = [
  {
    value: "VNPAY",
    label: "VNPAY QR & Thẻ Nội Địa",
    hint: "Quét mã QR hoặc thanh toán bằng thẻ ATM ngân hàng trong nước",
  },
  {
    value: "MOMO",
    label: "Ví Điện Tử MoMo",
    hint: "Thanh toán nhanh qua ứng dụng MoMo",
  },
  {
    value: "STRIPE",
    label: "Thẻ Quốc Tế Visa / Mastercard",
    hint: "Thanh toán bằng thẻ tín dụng hoặc thẻ ghi nợ quốc tế",
  },
];

const PASSENGER_LABEL: Record<PassengerType, string> = {
  ADULT: "Người lớn",
  CHILD: "Trẻ em",
  INFANT: "Em bé",
};

export default function CheckoutPage({ params }: { params: Promise<{ bookingId: string }> }) {
  const { bookingId } = use(params);
  const { notify } = useToast();
  const [booking, setBooking] = useState<BookingDetailVm | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [method, setMethod] = useState<PaymentMethod>("VNPAY");
  const [isProcessing, setIsProcessing] = useState(false);
  const [paymentSuccessModal, setPaymentSuccessModal] = useState(false);

  const { minutes, seconds, expired } = useCountdown(
    booking?.expiresAt ?? null,
    booking?.serverTime ?? null,
    booking?.createdAt ?? null
  );

  useEffect(() => {
    setLoadError(null);
    bookingService
      .getById(bookingId)
      .then(setBooking)
      .catch((err) => {
        setBooking(null);
        setLoadError(err instanceof Error ? err.message : "Không thể tải thông tin đơn giữ chỗ.");
      });
  }, [bookingId]);

  async function handleProcessPayment() {
    if (!booking) return;
    setIsProcessing(true);
    try {
      const paymentInfo = await paymentService.createUrl({
        bookingId,
        paymentMethod: method,
        amount: booking.totalAmount,
      });

      if (
        paymentInfo.paymentUrl &&
        paymentInfo.paymentUrl.startsWith("http") &&
        !paymentInfo.paymentUrl.includes(window.location.host)
      ) {
        window.location.href = paymentInfo.paymentUrl;
        return;
      }

      const updated = await bookingService.getById(bookingId);
      setBooking(updated);
      setPaymentSuccessModal(true);
      notify("success", `Thanh toán qua cổng ${method} ghi nhận thành công!`);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Kết nối cổng thanh toán thất bại!";
      notify("error", msg);
    } finally {
      setIsProcessing(false);
    }
  }

  if (loadError) {
    return (
      <div className="mx-auto max-w-xl px-4 py-20 text-center space-y-5">
        <div className="w-16 h-16 bg-rose-100 text-rose-600 rounded-full flex items-center justify-center mx-auto shadow-md">
          <AlertCircle size={36} />
        </div>
        <h1 className="text-2xl font-extrabold text-stone-900">Không thể tải đơn giữ chỗ</h1>
        <p className="text-stone-500 text-sm">{loadError}</p>
        <Link
          href="/account/bookings"
          className="inline-flex items-center gap-2 bg-[#0D2B2B] text-white font-semibold text-sm px-6 py-3 rounded-xl hover:bg-[#123A3A] transition-all"
        >
          <ArrowLeft size={16} /> Quay lại danh sách đơn hàng
        </Link>
      </div>
    );
  }

  if (!booking) {
    return (
      <div className="mx-auto max-w-xl px-4 py-24 text-center space-y-4">
        <div className="w-10 h-10 border-4 border-[#0D2B2B] border-t-transparent rounded-full animate-spin mx-auto" />
        <p className="text-stone-500 font-medium">Đang tải thông tin đơn giữ chỗ...</p>
      </div>
    );
  }

  if (booking.status === "CONFIRMED" && !paymentSuccessModal) {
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
            <h1 className="text-2xl font-extrabold text-stone-900">Đơn Hàng Đã Được Xác Nhận!</h1>
            <p className="text-stone-500 text-sm">
              Mã vé điện tử của bạn: <strong className="text-stone-800">{booking.bookingCode}</strong>
            </p>
          </div>

          <div className="text-left bg-[#FBF8F2] border border-[#e7e0d3] rounded-2xl p-5 space-y-2.5 text-xs text-stone-700 max-w-lg mx-auto">
            <p className="font-bold text-stone-900 text-sm">
              {booking.tourTitle || "Thông tin chuyến đi"}
            </p>
            {booking.contactName && (
              <p className="flex items-center gap-1.5">
                <UserCheck size={14} className="text-[#0D2B2B] shrink-0" />
                <span>
                  <strong>Người liên hệ:</strong> {booking.contactName}
                  {booking.contactPhone ? ` (${booking.contactPhone})` : ""}
                </span>
              </p>
            )}
            <p className="flex items-center gap-1.5">
              <Building2 size={14} className="text-[#E2603F] shrink-0" />
              <span>
                <strong>Khách sạn lưu trú:</strong>{" "}
                {booking.hotelName || "Khách sạn 4 Sao Trung Tâm"}
              </span>
            </p>
            <p className="flex items-center gap-1.5">
              <Bus size={14} className="text-teal-700 shrink-0" />
              <span>
                <strong>Điểm đón khách:</strong>{" "}
                {booking.pickupLocation || "Sân bay / Trung tâm Thành phố (07:30)"}
              </span>
            </p>
            <p className="flex items-center gap-1.5">
              <MapPin size={14} className="text-[#E2603F] shrink-0" />
              <span>
                <strong>Điểm trả khách:</strong>{" "}
                {booking.dropoffLocation || "Sân bay / Điểm đón ban đầu"}
              </span>
            </p>
          </div>

          <div className="pt-2 flex flex-wrap justify-center gap-4">
            <Link
              href={`/account/bookings/${booking.bookingId}`}
              className="bg-[#E2603F] hover:bg-[#d55333] text-white font-semibold text-sm px-6 py-3 rounded-xl shadow-md transition-all"
            >
              Xem Vé Điện Tử, Điểm Đón &amp; Lịch Sử Đơn
            </Link>
            <Link
              href="/account/bookings"
              className="bg-[#0D2B2B] hover:bg-[#123A3A] text-white font-semibold text-sm px-6 py-3 rounded-xl shadow-md transition-all"
            >
              Quản Lý Đơn Hàng Của Tôi
            </Link>
          </div>
        </div>
      </div>
    );
  }

  if (booking.status === "CANCELLED" || expired) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-16 text-center space-y-6">
        <div className="w-16 h-16 bg-rose-100 text-rose-600 rounded-full flex items-center justify-center mx-auto shadow-md">
          <AlertCircle size={36} />
        </div>
        <div className="space-y-2">
          <h1 className="text-2xl font-extrabold text-stone-900">
            {expired ? "Đã Hết Thời Gian Giữ Chỗ" : "Đơn Đặt Tour Đã Bị Hủy"}
          </h1>
          <p className="text-stone-500 text-sm max-w-md mx-auto">
            Đơn đặt tour đã hết thời gian chờ thanh toán hoặc đã bị hủy. Vui lòng chọn lại lịch khởi hành khác.
          </p>
        </div>
        <Link
          href="/tours"
          className="inline-flex items-center gap-2 bg-[#0D2B2B] text-white font-semibold text-sm px-6 py-3 rounded-xl hover:bg-[#123A3A] transition-all"
        >
          <ArrowLeft size={16} /> Chọn Tour Khác
        </Link>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-4xl px-4 sm:px-6 py-8 sm:py-10 space-y-8">
      {/* Unified 4-Step Progress Bar */}
      <div className="rounded-3xl border border-[#e7e0d3] bg-white px-4 sm:px-8 py-5 shadow-sm">
        <BookingStepper currentStep={paymentSuccessModal ? 4 : 3} />
      </div>

      {/* Top Countdown Header */}
      <div className="rounded-3xl bg-[#0D2B2B] text-white p-6 sm:p-8 flex flex-col sm:flex-row items-center justify-between gap-6 shadow-xl border border-[#123A3A]">
        <div className="space-y-1 text-center sm:text-left">
          <span className="text-xs uppercase tracking-widest text-[#D4A24C] font-bold">
            Bước 3 · Xác nhận &amp; Thanh toán
          </span>
          <h1 className="text-2xl font-extrabold tracking-tight">
            Thanh Toán Đơn Tour {booking.bookingCode}
          </h1>
        </div>

        {/* 15-min Hold Countdown Badge */}
        <div className="flex items-center gap-3 bg-[#D4A24C]/20 border border-[#D4A24C]/40 text-[#D4A24C] px-4 py-2.5 rounded-2xl backdrop-blur-md">
          <Timer size={20} className="animate-spin text-[#D4A24C]" />
          <div className="text-left">
            <p className="text-[10px] uppercase font-bold tracking-wider text-[#D4A24C]">
              Thời gian giữ chỗ
            </p>
            <p className="font-mono font-extrabold text-lg leading-none">
              {minutes !== null
                ? `${String(minutes).padStart(2, "0")}:${String(seconds).padStart(2, "0")}`
                : "14:59"}
            </p>
          </div>
        </div>
      </div>

      {/* Tour Summary, Contact & Passenger List */}
      <div className="bg-white p-6 sm:p-8 rounded-3xl border border-[#e7e0d3] shadow-sm space-y-6">
        <h2 className="text-lg font-bold text-stone-900 border-b border-[#f5f0e6] pb-3 flex items-center gap-2">
          <Ticket size={20} className="text-[#E2603F]" /> Chi Tiết Đơn Hàng &amp; Hành Khách
        </h2>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs font-medium text-stone-600 bg-[#FBF8F2] p-4 rounded-2xl border border-[#e7e0d3]">
          <div>
            <span className="text-stone-400 block text-[11px]">Tên Tour:</span>
            <span className="font-bold text-stone-800 text-sm">
              {booking.tourTitle || "Tour du lịch trọn gói"}
            </span>
          </div>
          <div>
            <span className="text-stone-400 block text-[11px]">Lịch Khởi Hành:</span>
            <span className="font-bold text-stone-800">
              {formatDateTime(booking.departureTime || booking.createdAt)}
            </span>
          </div>
          <div>
            <span className="text-stone-400 block text-[11px]">Khách Sạn Lưu Trú:</span>
            <span className="font-bold text-stone-800">
              {booking.hotelName || "Khách sạn & Resort Tiêu Chuẩn 4 Sao"}
            </span>
          </div>
          <div>
            <span className="text-stone-400 block text-[11px]">Phương Tiện &amp; Khởi Hành:</span>
            <span className="font-bold text-stone-800">
              {booking.transportation || "Theo chương trình"}
              {booking.departureLocation ? ` · Từ ${booking.departureLocation}` : ""}
            </span>
          </div>
          <div className="sm:col-span-2">
            <span className="text-stone-400 block text-[11px]">Điểm Đón Khách:</span>
            <span className="font-bold text-stone-800">
              {booking.pickupLocation || "Đón tại Sân bay / Trung tâm Thành phố"}
            </span>
          </div>
        </div>

        {(booking.contactName || booking.contactPhone || booking.contactEmail || booking.note) && (
          <div className="rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3] p-4 space-y-2 text-xs">
            <span className="font-bold text-stone-800 block">Thông tin người liên hệ:</span>
            <div className="flex flex-wrap gap-x-6 gap-y-1.5 text-stone-700">
              {booking.contactName && (
                <span className="flex items-center gap-1.5 font-semibold">
                  <UserCheck size={13} className="text-[#0D2B2B]" /> {booking.contactName}
                </span>
              )}
              {booking.contactPhone && (
                <span className="flex items-center gap-1.5">
                  <Phone size={13} className="text-[#E2603F]" /> {booking.contactPhone}
                </span>
              )}
              {booking.contactEmail && (
                <span className="flex items-center gap-1.5">
                  <Mail size={13} className="text-teal-700" /> {booking.contactEmail}
                </span>
              )}
            </div>
            {booking.note && (
              <p className="text-stone-500 italic pt-1 border-t border-[#e7e0d3]">
                Ghi chú: {booking.note}
              </p>
            )}
          </div>
        )}

        {/* Passenger Roster */}
        <div className="space-y-2">
          <span className="text-xs font-bold text-stone-700 block">
            Danh Sách Hành Khách ({booking.passengers?.length ?? 0}):
          </span>
          <div className="space-y-2">
            {(booking.passengers || []).map((p, idx) => (
              <div
                key={p.id || idx}
                className="flex items-center justify-between text-xs p-3 bg-[#FBF8F2] rounded-xl border border-[#e7e0d3]"
              >
                <div className="flex flex-wrap items-center gap-2">
                  <UserCheck size={14} className="text-[#E2603F]" />
                  <span className="font-bold text-stone-800">{p.fullName}</span>
                  <span className="bg-[#e7e0d3] text-stone-700 text-[10px] px-2 py-0.5 rounded font-semibold">
                    {PASSENGER_LABEL[p.passengerType] || p.passengerType}
                  </span>
                  {p.nationality && (
                    <span className="text-[11px] text-stone-500">· {p.nationality}</span>
                  )}
                </div>
                <span className="font-bold text-stone-700">
                  {p.price > 0 ? formatCurrency(p.price) : "0 ₫ (Miễn phí)"}
                </span>
              </div>
            ))}
          </div>
        </div>

        {/* Total Payment Amount */}
        <div className="pt-4 border-t border-[#f5f0e6] flex items-baseline justify-between">
          <span className="text-sm font-semibold text-stone-600">Tổng Số Tiền Thanh Toán:</span>
          <span className="text-3xl font-extrabold text-[#E2603F]">
            {formatCurrency(booking.totalAmount)}
          </span>
        </div>
      </div>

      {/* Payment Gateway Selector */}
      <div className="bg-white p-6 sm:p-8 rounded-3xl border border-[#e7e0d3] shadow-sm space-y-6">
        <h2 className="text-lg font-bold text-stone-900 border-b border-[#f5f0e6] pb-3 flex items-center gap-2">
          <CreditCard size={20} className="text-[#E2603F]" /> Chọn Phương Thức Thanh Toán
        </h2>

        <div className="space-y-3">
          {PAYMENT_METHODS.map((m) => (
            <button
              key={m.value}
              type="button"
              onClick={() => setMethod(m.value)}
              className={`w-full text-left p-4 rounded-2xl border transition-all flex items-center gap-4 ${
                method === m.value
                  ? "border-[#E2603F] bg-[#E2603F]/10 shadow-sm"
                  : "border-[#e7e0d3] hover:border-[#E2603F]/40"
              }`}
            >
              <div className="p-3 rounded-xl bg-white shadow-sm text-[#E2603F]">
                <CreditCard size={20} />
              </div>
              <div className="flex-1">
                <p className="text-sm font-bold text-stone-800">{m.label}</p>
                <p className="text-xs text-stone-500 mt-0.5">{m.hint}</p>
              </div>
            </button>
          ))}
        </div>

        {/* Action Button */}
        <div className="pt-4 space-y-3">
          <button
            type="button"
            disabled={isProcessing}
            onClick={handleProcessPayment}
            className="w-full bg-[#E2603F] hover:bg-[#d55333] text-white font-extrabold text-base py-4 rounded-2xl shadow-xl shadow-[#E2603F]/30 transition-all flex items-center justify-center gap-2 disabled:opacity-50"
          >
            {isProcessing ? (
              <span>Đang kết nối cổng {method}...</span>
            ) : (
              <>
                <ShieldCheck size={20} />
                <span>Thanh Toán Ngay {formatCurrency(booking.totalAmount)}</span>
              </>
            )}
          </button>

          <p className="text-center text-xs text-stone-400 flex items-center justify-center gap-1">
            <ShieldCheck size={14} className="text-[#E2603F]" /> Thông tin thanh toán được bảo mật an toàn.
          </p>
        </div>
      </div>

      {/* Success Modal */}
      {paymentSuccessModal && (
        <div className="fixed inset-0 bg-[#0D2B2B]/80 backdrop-blur-sm z-50 flex items-center justify-center p-4">
          <div className="bg-white rounded-3xl max-w-md w-full p-6 text-center space-y-5 shadow-2xl animate-in fade-in zoom-in">
            <div className="w-16 h-16 bg-[#E2603F]/10 text-[#E2603F] rounded-full flex items-center justify-center mx-auto shadow-lg border border-[#E2603F]/20">
              <CheckCircle2 size={36} />
            </div>
            <div className="space-y-1">
              <h3 className="text-xl font-extrabold text-stone-900">Thanh Toán Thành Công!</h3>
              <p className="text-stone-500 text-xs">
                Mã đơn hàng: <strong className="text-stone-800">{booking.bookingCode}</strong>
              </p>
            </div>
            <div className="text-left text-xs text-stone-700 bg-[#FBF8F2] p-3.5 rounded-xl border border-[#e7e0d3] space-y-1.5">
              <p>
                <strong>Khách sạn:</strong> {booking.hotelName || "Khách sạn 4 Sao Trung Tâm"}
              </p>
              <p>
                <strong>Điểm đón:</strong>{" "}
                {booking.pickupLocation || "Sân bay / Trung tâm Thành phố (07:30)"}
              </p>
              <p>
                <strong>Điểm trả:</strong>{" "}
                {booking.dropoffLocation || "Sân bay / Điểm đón ban đầu"}
              </p>
            </div>
            <p className="text-xs text-stone-600 leading-relaxed">
              Chỗ ngồi &amp; khách sạn đã được xác nhận chính thức. Bạn có thể xem vé điện tử kèm mã QR và lịch sử kiểm toán đơn hàng ngay bây giờ.
            </p>
            <div className="pt-2 flex flex-col gap-2">
              <Link
                href={`/account/bookings/${booking.bookingId}`}
                className="w-full py-3 bg-[#E2603F] hover:bg-[#d55333] text-white font-bold text-xs rounded-xl shadow-md transition-colors"
              >
                Xem Vé Điện Tử &amp; Lịch Sử Đơn Hàng
              </Link>
              <Link
                href="/account/bookings"
                className="w-full py-3 bg-[#FBF8F2] hover:bg-[#e7e0d3] text-stone-700 font-semibold text-xs rounded-xl transition-colors"
              >
                Danh Sách Đơn Đặt Tour
              </Link>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
