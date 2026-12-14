"use client";

import { useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { ArrowRight, RotateCcw } from "lucide-react";
import { tourService } from "@/lib/services/tour-service";
import { DestinationVm, TourVm } from "@/lib/types";
import { TourCard } from "@/components/tours/TourCard";
import { TourCardSkeleton } from "@/components/tours/TourCardSkeleton";
import { isDomesticCountry } from "./HeroSearchBox";

type ScopeTab = "all" | "domestic" | "international";

interface FeaturedToursSectionProps {
  destinations: DestinationVm[];
}

export function FeaturedToursSection({ destinations }: FeaturedToursSectionProps) {
  const [scopeTab, setScopeTab] = useState<ScopeTab>("all");
  const [activeDestFilter, setActiveDestFilter] = useState<string>("");
  const [tours, setTours] = useState<TourVm[] | null>(null);

  useEffect(() => {
    let active = true;

    tourService
      .search({
        destination: activeDestFilter || undefined,
        page: 0,
        size: 12,
      })
      .then((res) => {
        if (active) setTours(res?.content ?? []);
      })
      .catch(() => {
        if (active) setTours([]);
      });

    return () => {
      active = false;
    };
  }, [activeDestFilter]);

  const destinationCountryByCity = useMemo(() => {
    const map = new Map<string, string>();
    destinations.forEach((d) => {
      if (d.city && d.country) {
        map.set(d.city.toLowerCase(), d.country);
      }
    });
    return map;
  }, [destinations]);

  const visibleDestinations = useMemo(() => {
    if (scopeTab === "all") return destinations.slice(0, 6);
    const filtered = destinations.filter((d) =>
      scopeTab === "domestic"
        ? isDomesticCountry(d.country)
        : !isDomesticCountry(d.country)
    );
    return filtered.slice(0, 6);
  }, [destinations, scopeTab]);

  const displayedTours = useMemo(() => {
    if (tours === null) return null;
    if (scopeTab === "all") return tours.slice(0, 8);

    return tours
      .filter((tour) => {
        const country =
          tour.destinationCountry ??
          (tour.destinationCity
            ? destinationCountryByCity.get(tour.destinationCity.toLowerCase())
            : undefined);
        return scopeTab === "domestic"
          ? isDomesticCountry(country)
          : !isDomesticCountry(country);
      })
      .slice(0, 8);
  }, [tours, scopeTab, destinationCountryByCity]);

  function handleSelectScope(next: ScopeTab) {
    if (next === scopeTab) return;
    setScopeTab(next);
    if (activeDestFilter !== "") {
      setTours(null);
      setActiveDestFilter("");
    }
  }

  function handleSelectDestFilter(city: string) {
    if (city === activeDestFilter) return;
    setTours(null);
    setActiveDestFilter(city);
  }

  function handleResetFilters() {
    setScopeTab("all");
    if (activeDestFilter !== "") {
      setTours(null);
      setActiveDestFilter("");
    }
  }

  return (
    <section className="mx-auto max-w-7xl px-4 sm:px-6">
      {/* Header Row: Title Left + Segmented Scope Tabs Right */}
      <div className="flex flex-col md:flex-row md:items-end justify-between gap-4 mb-5">
        <div>
          <span className="text-xs uppercase tracking-widest text-[#E2603F] font-bold block mb-1">
            Gợi Ý Dành Cho Bạn
          </span>
          <h2 className="font-display text-2xl sm:text-3xl font-extrabold text-[#0D2B2B] tracking-tight">
            Sản Phẩm Nổi Bật
          </h2>
          <p className="text-sm text-stone-500 mt-1">
            Hành trình chọn lọc, lịch khởi hành rõ ràng và mức giá tối ưu nhất.
          </p>
        </div>

        {/* Segmented Pill Tabs */}
        <div className="inline-flex items-center p-1 rounded-xl bg-[#f5f0e6] border border-[#e7e0d3] self-start md:self-auto overflow-x-auto max-w-full no-scrollbar">
          {(
            [
              { key: "all", label: "Tất cả" },
              { key: "domestic", label: "Tour trong nước" },
              { key: "international", label: "Tour nước ngoài" },
            ] as { key: ScopeTab; label: string }[]
          ).map((tab) => {
            const isActive = scopeTab === tab.key;
            return (
              <button
                key={tab.key}
                type="button"
                onClick={() => handleSelectScope(tab.key)}
                className={`px-3.5 py-2 rounded-lg text-xs sm:text-sm font-bold whitespace-nowrap transition-all cursor-pointer ${
                  isActive
                    ? "bg-[#0D2B2B] text-white shadow-sm"
                    : "text-stone-600 hover:text-[#0D2B2B]"
                }`}
              >
                {tab.label}
              </button>
            );
          })}
        </div>
      </div>

      {/* Quick Destination Filter Pills */}
      {visibleDestinations.length > 0 && (
        <div className="flex items-center gap-2 overflow-x-auto no-scrollbar pb-4 mb-2">
          <button
            type="button"
            onClick={() => handleSelectDestFilter("")}
            className={`px-4 py-2 rounded-full text-xs font-bold transition-all whitespace-nowrap cursor-pointer shrink-0 ${
              activeDestFilter === ""
                ? "bg-[#E2603F] text-white shadow-sm"
                : "bg-white border border-[#e7e0d3] text-stone-600 hover:border-[#E2603F] hover:text-[#E2603F]"
            }`}
          >
            Tất cả điểm đến
          </button>
          {visibleDestinations.map((dest) => {
            const isSelected = activeDestFilter === dest.city;
            return (
              <button
                key={dest.id}
                type="button"
                onClick={() => handleSelectDestFilter(dest.city)}
                className={`px-4 py-2 rounded-full text-xs font-bold transition-all whitespace-nowrap cursor-pointer shrink-0 ${
                  isSelected
                    ? "bg-[#E2603F] text-white shadow-sm"
                    : "bg-white border border-[#e7e0d3] text-stone-600 hover:border-[#E2603F] hover:text-[#E2603F]"
                }`}
              >
                {dest.city}
              </button>
            );
          })}
        </div>
      )}

      {/* 4-Column Responsive Tour Grid (Matches Reference Image 3 & Saigontourist) */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
        {displayedTours === null &&
          Array.from({ length: 8 }).map((_, i) => <TourCardSkeleton key={i} />)}

        {displayedTours?.length === 0 && (
          <div className="col-span-full rounded-2xl border border-[#e7e0d3] bg-white p-10 text-center space-y-3">
            <p className="text-stone-600 text-sm font-medium">
              Chưa có tour nào phù hợp với bộ lọc hiện tại.
            </p>
            <button
              type="button"
              onClick={handleResetFilters}
              className="inline-flex items-center gap-1.5 text-xs font-bold text-[#E2603F] hover:text-[#d55333] cursor-pointer"
            >
              <RotateCcw size={14} />
              <span>Xem lại tất cả tour nổi bật</span>
            </button>
          </div>
        )}

        {displayedTours?.map((tour) => (
          <TourCard key={tour.tourId} tour={tour} />
        ))}
      </div>

      {/* Bottom Centered View-All CTA */}
      <div className="mt-8 flex justify-center">
        <Link
          href="/tours"
          className="inline-flex items-center gap-2 rounded-full border-2 border-[#0D2B2B] bg-white hover:bg-[#0D2B2B] text-[#0D2B2B] hover:text-white font-display font-bold text-sm px-7 py-3 transition-all shadow-xs"
        >
          <span>Xem tất cả tour</span>
          <ArrowRight size={16} />
        </Link>
      </div>
    </section>
  );
}
