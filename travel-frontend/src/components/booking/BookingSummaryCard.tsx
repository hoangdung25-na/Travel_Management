"use client";

import { Building2, Bus, CalendarDays, Clock, MapPin, Plane, Ship } from "lucide-react";
import { TourDetailVm, TourScheduleVm } from "@/lib/types";
import { formatCurrency, formatDate } from "@/lib/format";

interface BookingSummaryCardProps {
  tour: TourDetailVm;
  schedule: TourScheduleVm | null;
  adultCount: number;
  childCount: number;
  infantCount: number;
}

function resolveTransportIcon(transportation: string) {
  const lower = transportation.toLowerCase();
  if (
    lower.includes("airlines") ||
    lower.includes("air") ||
    lower.includes("hàng không") ||
    lower.includes("máy bay")
  ) {
    return <Plane size={13} className="text-[#E2603F]" />;
  }
  if (lower.includes("du thuyền") || lower.includes("tàu thủy")) {
    return <Ship size={13} className="text-teal-700" />;
  }
  return <Bus size={13} className="text-teal-700" />;
}

export function BookingSummaryCard({
  tour,
  schedule,
  adultCount,
  childCount,
  infantCount,
}: BookingSummaryCardProps) {
  const coverImage =
    tour.images?.find((img) => img.isPrimary)?.imageUrl ||
    tour.images?.[0]?.imageUrl ||
    tour.imageUrl ||
    tour.destinations?.[0]?.imageUrl ||
    "https://images.unsplash.com/photo-1559592413-7cec4d0cae2b?auto=format&fit=crop&w=900&q=80";

  const destinationNames =
    tour.destinations && tour.destinations.length > 0
      ? Array.from(new Set(tour.destinations.map((d) => d.city || d.name))).join(", ")
      : "Điểm đến theo lịch trình";

  const originLabel = tour.departureLocation?.trim() || "Hà Nội";
  const transportLabel = tour.transportation?.trim() || "Xe du lịch đời mới";

  const adultSubtotal = schedule ? adultCount * schedule.priceAdult : 0;
  const childSubtotal = schedule ? childCount * schedule.priceChild : 0;
  const totalAmount = adultSubtotal + childSubtotal;

  return (
    <aside className="sticky top-24 rounded-3xl border border-[#e7e0d3] bg-white overflow-hidden shadow-lg">
      {/* Cover Image + Overlay Title */}
      <div className="relative h-48 w-full overflow-hidden bg-[#0D2B2B]">
        {/* eslint-disable-next-line @next/next/no-img-element */}
        <img
          src={coverImage}
          alt={tour.title}
          className="h-full w-full object-cover"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-[#0D2B2B]/90 via-[#0D2B2B]/30 to-transparent" />
        <div className="absolute bottom-3.5 left-4 right-4 text-white">
          <h3 className="font-bold text-sm sm:text-base leading-snug line-clamp-2">
            {tour.title}
          </h3>
        </div>
      </div>

      {/* Tour Metadata */}
      <div className="p-5 sm:p-6 space-y-4">
        <dl className="space-y-2.5 text-xs">
          <div className="flex items-start justify-between gap-3">
            <dt className="text-stone-500 shrink-0">Mã tour:</dt>
            <dd className="font-mono font-extrabold text-stone-900 text-right">{tour.code}</dd>
          </div>

          <div className="flex items-start justify-between gap-3">
            <dt className="text-stone-500 shrink-0 flex items-center gap-1">
              <MapPin size={13} className="text-[#E2603F]" /> Hành trình:
            </dt>
            <dd className="font-semibold text-stone-800 text-right">
              {originLabel} → {destinationNames}
            </dd>
          </div>

          <div className="flex items-start justify-between gap-3">
            <dt className="text-stone-500 shrink-0 flex items-center gap-1">
              <Clock size={13} className="text-[#D4A24C]" /> Thời gian:
            </dt>
            <dd className="font-semibold text-stone-800 text-right">
              {tour.duration || "3 ngày 2 đêm"}
            </dd>
          </div>

          {schedule && (
            <>
              <div className="flex items-start justify-between gap-3">
                <dt className="text-stone-500 shrink-0 flex items-center gap-1">
                  <CalendarDays size={13} className="text-[#E2603F]" /> Ngày đi:
                </dt>
                <dd className="font-extrabold text-[#E2603F] text-right">
                  {formatDate(schedule.departureTime)}
                </dd>
              </div>

              <div className="flex items-start justify-between gap-3">
                <dt className="text-stone-500 shrink-0">Ngày về:</dt>
                <dd className="font-semibold text-stone-700 text-right">
                  {formatDate(schedule.arrivalTime)}
                </dd>
              </div>
            </>
          )}

          <div className="flex items-start justify-between gap-3">
            <dt className="text-stone-500 shrink-0 flex items-center gap-1">
              <Building2 size={13} className="text-[#0D2B2B]" /> Lưu trú:
            </dt>
            <dd className="font-semibold text-stone-700 text-right line-clamp-1">
              {tour.hotelName || `Khách sạn ${tour.hotelStarRating ?? 4} sao`}
            </dd>
          </div>

          <div className="flex items-start justify-between gap-3">
            <dt className="text-stone-500 shrink-0 flex items-center gap-1">
              {resolveTransportIcon(transportLabel)} Phương tiện:
            </dt>
            <dd className="font-bold text-[#0D2B2B] text-right">{transportLabel}</dd>
          </div>
        </dl>

        {/* Price Breakdown */}
        <div className="pt-4 border-t border-[#e7e0d3] space-y-2.5">
          <p className="text-[11px] font-extrabold uppercase tracking-wider text-stone-400">
            Chi tiết giá
          </p>

          <div className="space-y-1.5 text-xs">
            <div className="flex items-center justify-between text-stone-700">
              <span>Người lớn × {adultCount}</span>
              <span className="font-bold text-stone-900">{formatCurrency(adultSubtotal)}</span>
            </div>

            {childCount > 0 && (
              <div className="flex items-center justify-between text-stone-700">
                <span>Trẻ em × {childCount}</span>
                <span className="font-bold text-stone-900">{formatCurrency(childSubtotal)}</span>
              </div>
            )}

            {infantCount > 0 && (
              <div className="flex items-center justify-between text-stone-700">
                <span>Em bé × {infantCount}</span>
                <span className="font-bold text-emerald-700">0 ₫ (Miễn phí · Không chiếm ghế)</span>
              </div>
            )}
          </div>

          <div className="pt-3 border-t border-[#f5f0e6] flex items-baseline justify-between">
            <span className="text-sm font-extrabold text-stone-900">Tổng cộng</span>
            <span className="font-display text-2xl font-extrabold text-[#E2603F]">
              {formatCurrency(totalAmount)}
            </span>
          </div>
        </div>
      </div>
    </aside>
  );
}
