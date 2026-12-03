import Link from "next/link";
import { Users, Star, Clock, MapPin, Plane, Bus } from "lucide-react";
import { TourScheduleVm, TourVm } from "@/lib/types";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { formatCurrency } from "@/lib/format";

type TourCardModel = TourVm & { schedules?: TourScheduleVm[] };

export function TourCard({ tour }: { tour: TourCardModel }) {
  const imageUrl =
    tour.imageUrl ??
    "https://images.unsplash.com/photo-1559592413-7cec4d0cae2b?auto=format&fit=crop&w=800&q=80";

  const minPrice =
    tour.minPrice ??
    (tour.schedules && tour.schedules.length > 0 ? tour.schedules[0].priceAdult : 0);

  const availableSeats =
    tour.availableSeats ??
    (tour.schedules && tour.schedules.length > 0 ? tour.schedules[0].availableSeats : 0);

  return (
    <Link
      href={`/tours/${tour.tourId}`}
      className="group block rounded-2xl bg-white border border-[#e7e0d3] overflow-hidden shadow-sm hover:shadow-xl hover:border-[#E2603F]/40 transition-all duration-300 flex flex-col h-full"
    >
      {/* Tour Image & Badges */}
      <div className="relative h-48 w-full overflow-hidden bg-stone-100">
        <img
          src={imageUrl}
          alt={tour.title}
          className="h-full w-full object-cover group-hover:scale-105 transition-transform duration-500"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-[#0D2B2B]/90 via-transparent to-transparent" />

        {/* Top Badge */}
        <div className="absolute top-3 right-3 flex items-center justify-end">
          <StatusBadge status={tour.status} />
        </div>

        {/* Bottom Location & Duration */}
        <div className="absolute bottom-3 left-3 right-3 flex items-center justify-between text-xs text-white">
          <span className="flex items-center gap-1 bg-black/40 px-2 py-0.5 rounded-md backdrop-blur-sm">
            <MapPin size={12} className="text-[#E2603F]" />
            {tour.destinationCity ?? "Việt Nam"}
          </span>
          <span className="flex items-center gap-1 bg-black/40 px-2 py-0.5 rounded-md backdrop-blur-sm">
            <Clock size={12} className="text-[#D4A24C]" />
            {tour.duration ?? "3N2Đ"}
          </span>
        </div>
      </div>

      {/* Content */}
      <div className="p-5 flex-1 flex flex-col justify-between bg-white">
        <div>
          {/* Rating (chỉ hiển thị khi có dữ liệu đánh giá thật) */}
          {typeof tour.rating === "number" && typeof tour.reviewCount === "number" && tour.reviewCount > 0 && (
            <div className="flex items-center gap-1 text-xs text-[#D4A24C] font-semibold mb-1.5">
              <Star size={14} className="fill-[#D4A24C] text-[#D4A24C]" />
              <span>{tour.rating.toFixed(1)}</span>
              <span className="text-stone-400 font-normal">({tour.reviewCount} đánh giá)</span>
            </div>
          )}

          {/* Title */}
          <h3 className="font-bold text-stone-900 text-base leading-snug line-clamp-2 mb-2 group-hover:text-[#E2603F] transition-colors">
            {tour.title}
          </h3>

          {(tour.departureLocation || tour.transportation) && (
            <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-[11px] text-stone-500 mb-2">
              {tour.departureLocation && (
                <span>
                  Khởi hành: <strong className="text-stone-700">{tour.departureLocation}</strong>
                </span>
              )}
              {tour.transportation && (
                <span className="inline-flex items-center gap-1 text-[#0D2B2B] font-semibold">
                  {tour.transportation.toLowerCase().includes("air") ||
                  tour.transportation.toLowerCase().includes("hàng không") ||
                  tour.transportation.toLowerCase().includes("máy bay") ? (
                    <Plane size={11} className="text-[#E2603F]" />
                  ) : (
                    <Bus size={11} className="text-teal-700" />
                  )}
                  {tour.transportation}
                </span>
              )}
            </div>
          )}
        </div>

        {/* Footer info & Price */}
        <div className="pt-3 border-t border-[#f5f0e6] flex items-center justify-between mt-2">
          <div className="flex items-center gap-1 text-xs font-medium text-stone-500">
            <Users size={14} className="text-stone-400" />
            <span>{availableSeats > 0 ? `Còn ${availableSeats} chỗ` : "Hết chỗ"}</span>
          </div>

          <div className="text-right">
            <span className="text-[10px] text-stone-400 block uppercase tracking-wider">Từ</span>
            <span className="font-bold text-lg text-[#E2603F] leading-none">
              {formatCurrency(minPrice)}
            </span>
          </div>
        </div>
      </div>
    </Link>
  );
}
