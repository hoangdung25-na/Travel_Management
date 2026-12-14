"use client";

import Link from "next/link";
import { Clock, Send, Plane, Bus, Calendar } from "lucide-react";
import { TourScheduleVm, TourVm } from "@/lib/types";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { formatCurrency, formatDayMonth } from "@/lib/format";

type TourCardModel = TourVm & { schedules?: TourScheduleVm[] };

const FALLBACK_TOUR_IMAGE =
  "https://images.unsplash.com/photo-1559592413-7cec4d0cae2b?auto=format&fit=crop&w=800&q=80";

function isAirTransport(transport?: string): boolean {
  if (!transport) return false;
  const lower = transport.toLowerCase();
  return (
    lower.includes("air") ||
    lower.includes("hàng không") ||
    lower.includes("máy bay") ||
    lower.includes("vietjet") ||
    lower.includes("bamboo") ||
    lower.includes("pacific")
  );
}

function formatDateChip(iso: string): string {
  const formatted = formatDayMonth(iso);
  return formatted === "—" ? "" : formatted.replace("/", "-");
}

export function TourCard({ tour }: { tour: TourCardModel }) {
  const imageUrl = tour.imageUrl || FALLBACK_TOUR_IMAGE;

  const minPrice =
    tour.minPrice ??
    (tour.schedules && tour.schedules.length > 0 ? tour.schedules[0].priceAdult : 0);

  const availableSeats =
    tour.availableSeats ??
    (tour.schedules && tour.schedules.length > 0 ? tour.schedules[0].availableSeats : 0);

  const rawDates: string[] =
    tour.upcomingDepartureDates && tour.upcomingDepartureDates.length > 0
      ? tour.upcomingDepartureDates
      : (tour.schedules ?? [])
          .map((s) => s.departureTime)
          .filter((dt): dt is string => Boolean(dt))
          .slice(0, 3);

  const dateChips = rawDates
    .map(formatDateChip)
    .filter(Boolean)
    .slice(0, 3);

  const departureText = tour.departureLocation || tour.destinationCity || "Hồ Chí Minh / Hà Nội";
  const transportText = tour.transportation || "Xe du lịch đời mới";
  const airTransport = isAirTransport(tour.transportation);

  return (
    <Link
      href={`/tours/${tour.tourId}`}
      className="group flex flex-col h-full rounded-2xl bg-white border border-[#e7e0d3] overflow-hidden shadow-sm hover:shadow-xl hover:-translate-y-1 hover:border-[#E2603F]/40 transition-all duration-300"
    >
      {/* Thumbnail */}
      <div className="relative aspect-[16/10] w-full overflow-hidden bg-stone-100">
        <img
          src={imageUrl}
          alt={tour.title}
          loading="lazy"
          onError={(e) => {
            e.currentTarget.src = FALLBACK_TOUR_IMAGE;
          }}
          className="h-full w-full object-cover group-hover:scale-105 transition-transform duration-500"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-black/45 via-transparent to-transparent" />

        {/* Non-published status or low-seat badge */}
        {tour.status !== "PUBLISHED" ? (
          <div className="absolute top-2.5 right-2.5">
            <StatusBadge status={tour.status} />
          </div>
        ) : availableSeats > 0 && availableSeats <= 5 ? (
          <span className="absolute top-2.5 left-2.5 bg-[#E2603F] text-white text-[11px] font-bold px-2.5 py-0.5 rounded-md shadow">
            Chỉ còn {availableSeats} chỗ
          </span>
        ) : null}

        {/* Duration Pill (Bottom-Left, matching reference image 3) */}
        <div className="absolute bottom-2.5 left-2.5 inline-flex items-center gap-1.5 bg-[#0D2B2B]/85 backdrop-blur-sm text-white text-xs font-semibold px-2.5 py-1 rounded-lg shadow-sm">
          <Clock size={12} className="text-[#D4A24C] shrink-0" />
          <span>{tour.duration || "3 Ngày 2 Đêm"}</span>
        </div>
      </div>

      {/* Body */}
      <div className="p-4 flex-1 flex flex-col">
        {/* Title */}
        <h3 className="font-display font-bold text-[15px] text-[#1c1917] leading-snug line-clamp-2 min-h-[2.6rem] mb-2.5 group-hover:text-[#E2603F] transition-colors">
          {tour.title}
        </h3>

        {/* Metadata Stack */}
        <div className="space-y-1.5 text-xs text-stone-600 mb-3.5">
          {/* Departure */}
          <div className="flex items-center gap-1.5 min-w-0">
            <Send size={13} className="text-[#E2603F] shrink-0" />
            <span className="truncate">
              Khởi hành từ{" "}
              <strong className="text-stone-800 font-semibold">{departureText}</strong>
            </span>
          </div>

          {/* Transport */}
          <div className="flex items-center gap-1.5 min-w-0">
            {airTransport ? (
              <>
                <Plane size={13} className="text-[#E2603F] shrink-0" />
                <span className="truncate font-medium text-stone-700">{transportText}</span>
                <Bus size={13} className="text-[#E2603F]/75 shrink-0 ml-0.5" />
              </>
            ) : (
              <>
                <Bus size={13} className="text-[#E2603F] shrink-0" />
                <span className="truncate font-medium text-stone-700">{transportText}</span>
              </>
            )}
          </div>

          {/* Upcoming Departure Date Chips */}
          <div className="flex items-center gap-1.5 pt-0.5 flex-wrap">
            <Calendar size={13} className="text-stone-400 shrink-0" />
            {dateChips.length > 0 ? (
              <div className="flex items-center gap-1.5 flex-wrap">
                {dateChips.map((chip, idx) => (
                  <span
                    key={`${chip}-${idx}`}
                    className={`px-2 py-0.5 rounded-md text-[11px] font-bold border ${
                      idx === 0
                        ? "bg-[#fdf8ef] border-[#D4A24C]/60 text-[#0D2B2B]"
                        : "bg-[#F5F0E6] border-[#e7e0d3] text-stone-700"
                    }`}
                  >
                    {chip}
                  </span>
                ))}
              </div>
            ) : (
              <span className="px-2 py-0.5 rounded-md text-[11px] font-semibold bg-[#F5F0E6] border border-[#e7e0d3] text-stone-600">
                {availableSeats > 0 ? `Còn ${availableSeats} chỗ` : "Liên hệ lịch mới"}
              </span>
            )}
          </div>
        </div>

        {/* Footer: Price + Detail CTA */}
        <div className="pt-3 mt-auto border-t border-dashed border-[#e7e0d3] flex items-end justify-between gap-2">
          <div className="min-w-0">
            <span className="text-[11px] text-stone-500 block leading-none mb-1">Giá từ</span>
            <span className="font-display font-extrabold text-[17px] text-[#E2603F] leading-none tracking-tight block truncate">
              {minPrice > 0 ? formatCurrency(minPrice) : "Liên hệ"}
            </span>
          </div>

          <span className="inline-flex items-center justify-center bg-[#0D2B2B] group-hover:bg-[#E2603F] text-white font-display font-semibold text-xs px-4 py-2.5 rounded-xl transition-colors shrink-0 shadow-sm min-h-[38px]">
            Chi tiết
          </span>
        </div>
      </div>
    </Link>
  );
}
