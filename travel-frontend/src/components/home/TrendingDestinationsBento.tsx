"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { ArrowRight, MapPin } from "lucide-react";
import { DestinationVm } from "@/lib/types";
import { isDomesticCountry } from "./HeroSearchBox";

type DestScope = "domestic" | "international";

const FALLBACK_DEST_IMAGE =
  "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?auto=format&fit=crop&w=900&q=80";

interface TrendingDestinationsBentoProps {
  destinations: DestinationVm[];
}

export function TrendingDestinationsBento({ destinations }: TrendingDestinationsBentoProps) {
  const [scope, setScope] = useState<DestScope>("domestic");

  const hasInternational = useMemo(
    () => destinations.some((d) => !isDomesticCountry(d.country)),
    [destinations]
  );

  const items = useMemo(() => {
    const filtered = destinations.filter((d) =>
      scope === "domestic"
        ? isDomesticCountry(d.country)
        : !isDomesticCountry(d.country)
    );
    const source = filtered.length > 0 ? filtered : destinations;
    return source.slice(0, 5);
  }, [destinations, scope]);

  if (destinations.length === 0) {
    return null;
  }

  return (
    <section className="mx-auto max-w-7xl px-4 sm:px-6">
      {/* Header Row */}
      <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4 mb-6">
        <div>
          <span className="text-xs uppercase tracking-widest text-[#E2603F] font-bold block mb-1">
            Khám Phá Điểm Đến
          </span>
          <h2 className="font-display text-2xl sm:text-3xl font-extrabold text-[#0D2B2B] tracking-tight">
            Điểm Đến Xu Hướng
          </h2>
        </div>

        <div className="flex items-center gap-3 self-start sm:self-auto">
          {hasInternational && (
            <div className="inline-flex items-center p-1 rounded-xl bg-[#f5f0e6] border border-[#e7e0d3]">
              <button
                type="button"
                onClick={() => setScope("domestic")}
                className={`px-3.5 py-1.5 rounded-lg text-xs font-bold transition-all cursor-pointer ${
                  scope === "domestic"
                    ? "bg-[#0D2B2B] text-white shadow-sm"
                    : "text-stone-600 hover:text-[#0D2B2B]"
                }`}
              >
                Trong nước
              </button>
              <button
                type="button"
                onClick={() => setScope("international")}
                className={`px-3.5 py-1.5 rounded-lg text-xs font-bold transition-all cursor-pointer ${
                  scope === "international"
                    ? "bg-[#0D2B2B] text-white shadow-sm"
                    : "text-stone-600 hover:text-[#0D2B2B]"
                }`}
              >
                Nước ngoài
              </button>
            </div>
          )}

          <Link
            href="/tours"
            className="hidden md:inline-flex items-center gap-1.5 text-sm font-bold text-[#E2603F] hover:text-[#d55333] transition-colors"
          >
            <span>Tất cả điểm đến</span>
            <ArrowRight size={15} />
          </Link>
        </div>
      </div>

      {/* Asymmetric Bento Grid: 1 Tall Featured Left + 4 Stacked Right on Desktop; 1 Wide + 2x2 on Mobile */}
      <div className="grid grid-cols-2 lg:grid-cols-3 lg:grid-rows-2 gap-3 sm:gap-4">
        {items.map((dest, index) => {
          const isFeatured = index === 0;
          return (
            <Link
              key={dest.id}
              href={`/tours?destination=${encodeURIComponent(dest.city)}`}
              className={`group relative rounded-2xl overflow-hidden border border-[#e7e0d3] shadow-sm hover:shadow-xl transition-all duration-300 block ${
                isFeatured
                  ? "col-span-2 lg:col-span-1 lg:row-span-2 h-52 sm:h-64 lg:h-auto lg:min-h-[380px]"
                  : "col-span-1 h-40 sm:h-48 lg:h-[184px]"
              }`}
            >
              <img
                src={dest.imageUrl || FALLBACK_DEST_IMAGE}
                alt={dest.name}
                loading="lazy"
                onError={(e) => {
                  e.currentTarget.src = FALLBACK_DEST_IMAGE;
                }}
                className="h-full w-full object-cover group-hover:scale-108 transition-transform duration-500"
              />
              <div className="absolute inset-0 bg-gradient-to-t from-[#0D2B2B]/90 via-[#0D2B2B]/25 to-transparent" />

              {/* Top-Right Glass Badge */}
              <span className="absolute top-3 right-3 px-2.5 py-1 rounded-full bg-black/35 backdrop-blur-md border border-white/20 text-[11px] font-semibold text-white">
                {isFeatured ? "Xu hướng nổi bật" : "Phổ biến"}
              </span>

              {/* Bottom Info */}
              <div className="absolute bottom-3.5 left-3.5 right-3.5 text-white">
                <div className="flex items-center gap-1 text-[11px] text-[#D4A24C] font-semibold mb-0.5">
                  <MapPin size={12} />
                  <span>{dest.country || "Việt Nam"}</span>
                </div>
                <p
                  className={`font-display font-bold leading-tight group-hover:text-[#FACC15] transition-colors ${
                    isFeatured ? "text-xl sm:text-2xl" : "text-base sm:text-lg"
                  }`}
                >
                  {dest.city}
                </p>
                <p className="text-xs text-stone-200 mt-0.5">
                  {dest.tourCount ?? 0} tour khả dụng
                </p>
              </div>
            </Link>
          );
        })}
      </div>
    </section>
  );
}
