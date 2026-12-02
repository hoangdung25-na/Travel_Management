"use client";

import { use, useEffect, useState } from "react";
import Link from "next/link";
import Image from "next/image";
import {
  ArrowLeft,
  Users,
  Building2,
  Bus,
  MapPin,
  CalendarDays,
  Star,
  Ticket,
  CheckCircle2,
  CreditCard,
  UserCheck,
  Phone,
  Mail,
} from "lucide-react";
import { bookingService } from "@/lib/services/booking-service";
import { BookingDetailVm } from "@/lib/types";
import { formatCurrency, formatDate, formatDateTime } from "@/lib/format";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { Button } from "@/components/ui/Button";
import { useToast } from "@/lib/toast-context";
import { ApiError } from "@/lib/api-client";
import { TourLocationMap } from "@/components/tours/TourLocationMap";
import { BookingStatusTimeline } from "@/components/booking/BookingStatusTimeline";

const PASSENGER_TYPE_LABEL: Record<string, string> = {
  ADULT: "Người lớn",
  CHILD: "Trẻ em",
  INFANT: "Em bé",
};

export default function BookingDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { notify } = useToast();
  const [booking, setBooking] = useState<BookingDetailVm | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [cancelling, setCancelling] = useState(false);
  const [showCancelForm, setShowCancelForm] = useState(false);
  const [reason, setReason] = useState("");

  useEffect(() => {
    let active = true;
    setLoadError(null);
    bookingService
      .getById(id)
      .then((res) => {
        if (active) setBooking(res);
      })
      .catch((err) => {
        if (!active) return;
        setBooking(null);
        if (err instanceof ApiError) {
          setLoadError(err.message || "Không thể tải thông tin đơn đặt tour.");
        } else {
          setLoadError("Không thể tải thông tin đơn đặt tour hoặc bạn không có quyền truy cập.");
        }
      });
    return () => {
      active = false;
    };
  }, [id]);

  async function handleCancel() {
    if (!reason.trim()) {
      notify("error", "Vui lòng nhập lý do hủy đơn.");
      return;
    }
    setCancelling(true);
    try {
      await bookingService.cancel(id, { reason });
      notify("success", "Đã hủy đơn đặt tour thành công.");
      const refreshed = await bookingService.getById(id);
      setBooking(refreshed);
      setShowCancelForm(false);
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Không thể hủy đơn, vui lòng thử lại.");
    } finally {
      setCancelling(false);
    }
  }

  if (loadError) {
    return (
      <div className="mx-auto max-w-xl px-4 py-20 text-center space-y-5">
        <div className="rounded-3xl border border-rose-200 bg-rose-50/70 p-8 space-y-4">
          <h1 className="text-xl font-extrabold text-rose-700">Không thể truy cập đơn đặt tour</h1>
          <p className="text-sm text-stone-600">{loadError}</p>
          <Link
            href="/account/bookings"
            className="inline-flex items-center gap-2 bg-[#0D2B2B] hover:bg-[#123A3A] text-white font-semibold text-sm px-5 py-2.5 rounded-xl transition-all"
          >
            <ArrowLeft size={16} /> Quay lại đơn đặt tour của tôi
          </Link>
        </div>
      </div>
    );
  }

  if (!booking) {
    return (
      <div className="mx-auto max-w-3xl px-4 py-24 text-center text-ink-soft">
        Đang tải thông tin đơn đặt tour...
      </div>
    );
  }

  const canCancel = booking.status === "PAYMENT_PENDING" || booking.status === "PENDING";
  const showTicket = booking.status === "CONFIRMED";

  const hotelName = booking.hotelName || "Khách sạn & Resort Tiêu Chuẩn 4 Sao Trung Tâm";
  const hotelStars = booking.hotelStarRating ?? 4;
  const pickupLocation =
    booking.pickupLocation || "Sân bay / Nhà ga trung tâm hoặc Điểm hẹn Văn phòng Lữ hành (07:30)";
  const dropoffLocation =
    booking.dropoffLocation || "Sân bay / Nhà ga trung tâm hoặc Điểm đón ban đầu theo yêu cầu";

  return (
    <div className="mx-auto max-w-4xl px-4 sm:px-6 py-10 space-y-6">
      <Link
        href="/account/bookings"
        className="inline-flex items-center gap-1.5 text-sm font-semibold text-stone-500 hover:text-[#E2603F]"
      >
        <ArrowLeft size={15} /> Đơn đặt tour của tôi
      </Link>

      {/* Top Header Banner */}
      <div className="rounded-3xl bg-[#0D2B2B] text-white p-6 sm:p-8 flex flex-col sm:flex-row sm:items-center justify-between gap-4 shadow-lg border border-[#123A3A]">
        <div className="space-y-1.5">
          <div className="flex flex-wrap items-center gap-3">
            <span className="font-mono text-xs uppercase font-bold tracking-wider bg-[#D4A24C]/20 text-[#D4A24C] px-3 py-1 rounded-md border border-[#D4A24C]/40">
              Mã đơn: {booking.bookingCode}
            </span>
            <StatusBadge status={booking.status} />
          </div>
          <h1 className="text-xl sm:text-2xl font-extrabold tracking-tight">
            {booking.tourTitle || "Vé Điện Tử & Chi Tiết Đơn Đặt Tour"}
          </h1>
          <p className="text-xs text-stone-300">Đặt ngày {formatDate(booking.createdAt)}</p>
        </div>

        {booking.status === "CONFIRMED" && (
          <div className="inline-flex items-center gap-2 bg-emerald-500/20 border border-emerald-400/40 text-emerald-300 px-4 py-2 rounded-2xl text-xs font-bold shrink-0">
            <CheckCircle2 size={16} />
            <span>Đã xác nhận chỗ &amp; khách sạn</span>
          </div>
        )}
      </div>

      {(booking.status === "PAYMENT_PENDING" || booking.status === "PENDING") && (
        <div className="rounded-2xl bg-[#FFF8EB] border border-[#D4A24C]/50 p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <p className="text-sm text-stone-800 font-medium">
            Đơn đặt tour này đang chờ thanh toán để xuất vé điện tử chính thức.
          </p>
          <Link
            href={`/checkout/${booking.bookingId}`}
            className="inline-flex items-center gap-1.5 bg-[#E2603F] hover:bg-[#d55333] text-white font-bold text-xs px-4 py-2.5 rounded-xl shadow-md shrink-0"
          >
            <CreditCard size={14} /> Tiếp tục thanh toán
          </Link>
        </div>
      )}

      {/* Electronic Ticket Stub with QR Code */}
      {showTicket && (
        <div className="ticket-stub relative rounded-3xl border border-[#e7e0d3] bg-white overflow-hidden shadow-sm">
          <div className="p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-6">
            <div className="flex items-center gap-4">
              <Image
                src={`https://api.qrserver.com/v1/create-qr-code/?size=120x120&data=${encodeURIComponent(
                  booking.bookingCode
                )}`}
                alt="Mã QR check-in"
                width={84}
                height={84}
                unoptimized
                className="rounded-xl border border-[#e7e0d3] shrink-0 p-1 bg-white"
              />
              <div className="space-y-1">
                <p className="text-xs font-bold uppercase tracking-wider text-[#E2603F] flex items-center gap-1">
                  <Ticket size={13} /> Vé Điện Tử
                </p>
                <p className="font-mono font-extrabold text-xl text-stone-900">
                  {booking.bookingCode}
                </p>
                <p className="text-xs text-stone-500">
                  Đưa mã QR này cho Hướng dẫn viên tại điểm đón để làm thủ tục lên xe.
                </p>
              </div>
            </div>
          </div>
          <div className="ticket-notch" />
        </div>
      )}

      {/* Contact Person Card */}
      {(booking.contactName || booking.contactPhone || booking.contactEmail || booking.note) && (
        <div className="rounded-3xl border border-[#e7e0d3] bg-white p-6 shadow-sm space-y-3">
          <h2 className="text-base font-bold text-stone-900 flex items-center gap-2 border-b border-[#f5f0e6] pb-3">
            <UserCheck size={18} className="text-[#E2603F]" /> Thông Tin Người Liên Hệ
          </h2>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 text-xs">
            {booking.contactName && (
              <div className="p-3.5 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3]">
                <span className="text-stone-400 block mb-0.5">Họ và tên</span>
                <span className="font-bold text-stone-900">{booking.contactName}</span>
              </div>
            )}
            {booking.contactPhone && (
              <div className="p-3.5 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3]">
                <span className="text-stone-400 block mb-0.5 flex items-center gap-1">
                  <Phone size={11} /> Số điện thoại
                </span>
                <span className="font-bold text-stone-900">{booking.contactPhone}</span>
              </div>
            )}
            {booking.contactEmail && (
              <div className="p-3.5 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3]">
                <span className="text-stone-400 block mb-0.5 flex items-center gap-1">
                  <Mail size={11} /> Email nhận vé
                </span>
                <span className="font-bold text-stone-900 break-all">{booking.contactEmail}</span>
              </div>
            )}
          </div>
          {booking.note && (
            <p className="text-xs text-stone-600 bg-[#FBF8F2] border border-[#e7e0d3] rounded-xl px-3.5 py-2.5">
              <strong>Ghi chú yêu cầu riêng:</strong> {booking.note}
            </p>
          )}
        </div>
      )}

      {/* Schedule, Hotel & Pickup / Dropoff Information */}
      <div className="rounded-3xl border border-[#e7e0d3] bg-white p-6 shadow-sm space-y-5">
        <div className="flex items-center justify-between border-b border-[#f5f0e6] pb-3">
          <h2 className="text-base font-bold text-stone-900 flex items-center gap-2">
            <Building2 size={18} className="text-[#E2603F]" />
            Thông Tin Lịch Trình, Khách Sạn &amp; Điểm Đón / Trả Khách
          </h2>
          {booking.tourId && (
            <Link
              href={`/tours/${booking.tourId}`}
              className="text-xs font-bold text-[#E2603F] hover:underline"
            >
              Xem trang Tour →
            </Link>
          )}
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div className="p-4 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3] space-y-1.5">
            <span className="text-[11px] font-bold uppercase tracking-wider text-stone-500 flex items-center gap-1.5">
              <CalendarDays size={13} className="text-[#E2603F]" /> Thời Gian Khởi Hành &amp; Kết Thúc
            </span>
            <p className="text-sm font-bold text-stone-900">
              Khởi hành: {formatDateTime(booking.departureTime || booking.createdAt)}
            </p>
            {booking.arrivalTime && (
              <p className="text-xs text-stone-600">
                Dự kiến kết thúc: {formatDateTime(booking.arrivalTime)}
              </p>
            )}
            {(booking.departureLocation || booking.transportation) && (
              <p className="text-xs text-[#0D2B2B] font-semibold pt-0.5">
                {booking.departureLocation ? `Từ ${booking.departureLocation} · ` : ""}
                {booking.transportation || "Theo chương trình"}
              </p>
            )}
          </div>

          <div className="p-4 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3] space-y-1.5">
            <div className="flex items-center justify-between">
              <span className="text-[11px] font-bold uppercase tracking-wider text-[#E2603F] flex items-center gap-1.5">
                <Building2 size={13} /> Khách Sạn Lưu Trú
              </span>
              <div className="flex items-center gap-0.5 text-[#D4A24C]">
                {Array.from({ length: hotelStars }).map((_, i) => (
                  <Star key={i} size={11} className="fill-[#D4A24C]" />
                ))}
              </div>
            </div>
            <p className="text-sm font-bold text-stone-900">{hotelName}</p>
            <p className="text-xs text-stone-500">
              Đã bao gồm phòng tiêu chuẩn {hotelStars} sao và ăn sáng theo chương trình tour.
            </p>
          </div>

          <div className="p-4 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3] space-y-1.5">
            <span className="text-[11px] font-bold uppercase tracking-wider text-teal-700 flex items-center gap-1.5">
              <Bus size={13} /> Điểm Đón Khách (Tập Trung)
            </span>
            <p className="text-sm font-bold text-stone-900">{pickupLocation}</p>
            <p className="text-xs text-stone-500">
              Hướng dẫn viên sẽ liên hệ trước giờ khởi hành 30 phút để đón đoàn.
            </p>
          </div>

          <div className="p-4 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3] space-y-1.5">
            <span className="text-[11px] font-bold uppercase tracking-wider text-stone-600 flex items-center gap-1.5">
              <MapPin size={13} className="text-[#E2603F]" /> Điểm Trả Khách Kết Thúc Tour
            </span>
            <p className="text-sm font-bold text-stone-900">{dropoffLocation}</p>
            <p className="text-xs text-stone-500">
              Xe đưa đoàn về lại điểm trả khách an toàn sau khi kết thúc lịch trình.
            </p>
          </div>
        </div>
      </div>

      {/* Passenger Roster & Payment Summary */}
      <div className="rounded-3xl border border-[#e7e0d3] bg-white p-6 shadow-sm">
        <p className="text-base font-bold text-stone-900 mb-4 flex items-center gap-2 border-b border-[#f5f0e6] pb-3">
          <Users size={17} className="text-[#E2603F]" /> Danh Sách Hành Khách (
          {booking.passengers?.length ?? 0})
        </p>
        <div className="space-y-3">
          {(booking.passengers || []).map((p, idx) => (
            <div
              key={p.id || idx}
              className="flex items-center justify-between text-sm border-b border-[#f5f0e6] last:border-0 pb-3 last:pb-0"
            >
              <div>
                <p className="font-bold text-stone-900">{p.fullName}</p>
                <p className="text-xs text-stone-500">
                  {PASSENGER_TYPE_LABEL[p.passengerType] || p.passengerType}
                  {p.gender
                    ? ` · ${p.gender === "FEMALE" ? "Nữ" : p.gender === "OTHER" ? "Khác" : "Nam"}`
                    : ""}
                  {p.nationality ? ` · ${p.nationality}` : ""}
                  {p.idCardNumber ? ` · CCCD/Passport: ${p.idCardNumber}` : ""}
                </p>
              </div>
              <span className="font-bold text-stone-700">
                {p.price > 0 ? formatCurrency(p.price) : "0 ₫ (Miễn phí)"}
              </span>
            </div>
          ))}
        </div>
        <div className="flex justify-between items-center mt-5 pt-4 border-t border-[#e7e0d3]">
          <span className="text-stone-600 font-semibold text-sm">Tổng số tiền thanh toán</span>
          <span className="font-extrabold text-2xl text-[#E2603F]">
            {formatCurrency(booking.totalAmount)}
          </span>
        </div>
      </div>

      {/* Audit Status Timeline */}
      <BookingStatusTimeline history={booking.statusHistory} />

      {/* Interactive Map for Pickup Location & Hotel */}
      <TourLocationMap
        title={booking.tourTitle || `Đơn đặt tour ${booking.bookingCode}`}
        destinationQuery={booking.tourTitle || hotelName}
        hotelName={hotelName}
        pickupLocation={pickupLocation}
        dropoffLocation={dropoffLocation}
        defaultTab="pickup"
      />

      {canCancel && !showCancelForm && (
        <div className="pt-2">
          <Button variant="danger" onClick={() => setShowCancelForm(true)}>
            Yêu cầu hủy đơn đặt tour
          </Button>
        </div>
      )}

      {showCancelForm && (
        <div className="rounded-3xl border border-rose-300 bg-rose-50/70 p-6 space-y-3">
          <p className="text-sm font-bold text-rose-900">Lý do hủy đơn đặt tour</p>
          <textarea
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            rows={3}
            className="w-full rounded-xl border border-rose-200 bg-white px-3 py-2 text-sm focus:outline-none focus:border-rose-500"
            placeholder="Vui lòng cho biết lý do bạn muốn hủy đơn..."
          />
          <div className="flex gap-2">
            <Button variant="danger" loading={cancelling} onClick={handleCancel}>
              Xác nhận hủy
            </Button>
            <Button variant="ghost" onClick={() => setShowCancelForm(false)}>
              Đóng
            </Button>
          </div>
        </div>
      )}
    </div>
  );
}
