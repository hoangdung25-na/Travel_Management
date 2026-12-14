"use client";

import { use, useEffect, useState, useMemo } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  MapPin,
  Users,
  CalendarDays,
  ArrowLeft,
  Star,
  CheckCircle2,
  XCircle,
  Clock,
  ShieldCheck,
  Plus,
  Minus,
  Sparkles,
  Ticket,
  ChevronLeft,
  ChevronRight,
  ChevronDown,
  X,
  Image as ImageIcon,
  Maximize2,
  Utensils,
  Building2,
  Bus,
  Plane,
  Ship,
  Compass,
} from "lucide-react";
import { tourService } from "@/lib/services/tour-service";
import { useAuth } from "@/lib/auth-context";
import { TourDetailVm, TourScheduleVm } from "@/lib/types";
import {
  formatCompactCurrency,
  formatCurrency,
  formatDateTime,
  formatDayMonth,
} from "@/lib/format";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { TourLocationMap } from "@/components/tours/TourLocationMap";

function formatDayTitle(rawTitle: string): { title: string; meals?: string } {
  let clean = (rawTitle || "").trim();
  let meals: string | undefined;
  const mealMatch = clean.match(/\(([^)]*(?:ăn|bữa|sáng|trưa|tối)[^)]*)\)\s*$/i);
  if (mealMatch) {
    meals = mealMatch[1].trim();
    clean = clean.slice(0, mealMatch.index).trim();
  }
  // Convert screaming ALL CAPS Vietnamese titles into readable Title Case
  const letters = clean.replace(/[^A-Za-zÀ-ỹ]/g, "");
  const upperLetters = clean.replace(/[^A-ZÀÁÂÃÈÉÊÌÍÒÓÔÕÙÚĂĐĨŨƠƯẠ-Ỹ]/g, "");
  if (letters.length > 8 && upperLetters.length / letters.length > 0.75) {
    clean = clean
      .toLowerCase()
      .replace(/(^|[\s\-–•/,])([a-zàáâãèéêìíòóôõùúăđĩũơưạ-ỹ])/g, (_, sep, ch) => sep + ch.toUpperCase());
  }
  return { title: clean, meals };
}

function parseDescriptionBlocks(raw: string): { intro?: string; bullets: { lead?: string; body: string }[] } {
  const cleaned = (raw || "")
    .replace(/^\s*[:\-–•]+\s*/, "")
    .trim();
  if (!cleaned) return { bullets: [] };

  const lines = cleaned
    .split(/\n+/)
    .map((l) => l.replace(/^\s*[:\-–•]+\s*/, "").trim())
    .filter(Boolean);

  if (lines.length === 1 && lines[0].includes("•")) {
    const parts = lines[0].split("•").map((p) => p.trim()).filter(Boolean);
    const [first, ...rest] = parts;
    return {
      intro: first,
      bullets: rest.map((body) => ({ body })),
    };
  }

  const bullets: { lead?: string; body: string }[] = [];
  let intro: string | undefined;

  lines.forEach((line, idx) => {
    const colonIdx = line.indexOf(":");
    if (colonIdx > 2 && colonIdx <= 80) {
      const lead = line.slice(0, colonIdx).trim();
      const body = line.slice(colonIdx + 1).trim();
      if (body) {
        bullets.push({ lead, body });
        return;
      }
    }
    if (idx === 0 && lines.length > 1 && line.length <= 260) {
      intro = line;
    } else {
      bullets.push({ body: line });
    }
  });

  return { intro, bullets };
}

function parseItineraryLines(content: string): { tag?: string; lead?: string; text: string }[] {
  if (!content) return [];
  const rawLines = content
    .split(/\n+/)
    .map((l) => l.trim())
    .filter(Boolean);

  return rawLines.map((line) => {
    const timeMatch = line.match(
      /^((?:\d{1,2}h\d{0,2}(?:\s*[-–]\s*\d{1,2}h\d{0,2})?)|Sáng|Buổi sáng|Trưa|Buổi trưa|Chiều|Buổi chiều|Tối|Buổi tối|Đêm)\s*[:\-–]\s*(.+)$/i
    );
    if (timeMatch) {
      return {
        tag: timeMatch[1].trim(),
        text: timeMatch[2].trim(),
      };
    }

    const leadMatch = line.match(/^([^:]{3,55}):\s+(.+)$/);
    if (leadMatch && !leadMatch[1].includes(".")) {
      return {
        lead: leadMatch[1].trim(),
        text: leadMatch[2].trim(),
      };
    }

    return { text: line };
  });
}

export default function TourDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const { isAuthenticated } = useAuth();

  const [tour, setTour] = useState<TourDetailVm | null | "error">(null);
  const [selectedSchedule, setSelectedSchedule] = useState<TourScheduleVm | null>(null);
  const [activeLightboxIndex, setActiveLightboxIndex] = useState<number | null>(null);
  const [collapsedDays, setCollapsedDays] = useState<Record<number, boolean>>({});

  // Quick passenger counts for sidebar calculator -> passed cleanly to /tours/[id]/book
  const [adultCount, setAdultCount] = useState(1);
  const [childCount, setChildCount] = useState(0);
  const [infantCount, setInfantCount] = useState(0);

  useEffect(() => {
    tourService
      .getById(id)
      .then((data) => {
        if (data && data.tourId) {
          setTour(data);
          const validSch = data.schedules?.find((s) => s.availableSeats > 0) ?? data.schedules?.[0] ?? null;
          setSelectedSchedule(validSch);
        } else {
          setTour("error");
        }
      })
      .catch(() => {
        setTour("error");
      });
  }, [id]);

  // Resolve all images for this tour (Hook called unconditionally)
  const tourImages = useMemo(() => {
    if (!tour || tour === "error") return [];

    // 1. From database tour_images table (tour.images)
    if (tour.images && tour.images.length > 0) {
      const sorted = [...tour.images].sort((a, b) => {
        if (a.isPrimary) return -1;
        if (b.isPrimary) return 1;
        return (a.displayOrder ?? 0) - (b.displayOrder ?? 0);
      });
      return sorted
        .filter((img) => img.imageUrl && img.imageUrl.trim().length > 0)
        .map((img) => ({
          url: img.imageUrl,
          caption: img.caption || tour.title,
        }));
    }

    // 2. From tour.galleryUrls if exists
    if (tour.galleryUrls && tour.galleryUrls.length > 0) {
      return tour.galleryUrls.map((url, i) => ({
        url,
        caption: `${tour.title} (Ảnh ${i + 1})`,
      }));
    }

    // 3. From tour.imageUrl and destinations images (smart contextual fallback)
    const list: { url: string; caption?: string }[] = [];
    if (tour.imageUrl) {
      list.push({ url: tour.imageUrl, caption: tour.title });
    }
    if (tour.destinations && tour.destinations.length > 0) {
      tour.destinations.forEach((d) => {
        if (d.imageUrl && !list.some((item) => item.url === d.imageUrl)) {
          list.push({ url: d.imageUrl, caption: `${d.name}, ${d.city}` });
        }
      });
    }

    if (list.length === 0) {
      list.push({
        url: "https://images.unsplash.com/photo-1559592413-7cec4d0cae2b?auto=format&fit=crop&w=1200&q=80",
        caption: tour.title,
      });
    }
    return list;
  }, [tour]);

  // Keyboard navigation for lightbox (Hook called unconditionally)
  useEffect(() => {
    function handleKeyDown(e: KeyboardEvent) {
      if (activeLightboxIndex === null) return;
      if (e.key === "Escape") setActiveLightboxIndex(null);
      if (e.key === "ArrowLeft") {
        setActiveLightboxIndex((prev) => (prev !== null && prev > 0 ? prev - 1 : tourImages.length - 1));
      }
      if (e.key === "ArrowRight") {
        setActiveLightboxIndex((prev) => (prev !== null && prev < tourImages.length - 1 ? prev + 1 : 0));
      }
    }
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [activeLightboxIndex, tourImages.length]);

  function handleSelectSchedule(nextSchedule: TourScheduleVm) {
    setSelectedSchedule(nextSchedule);
    const totalOccupied = adultCount + childCount;
    if (nextSchedule.availableSeats > 0 && totalOccupied > nextSchedule.availableSeats) {
      const cappedAdults = Math.min(adultCount, Math.max(1, nextSchedule.availableSeats));
      const remAfterAdults = Math.max(0, nextSchedule.availableSeats - cappedAdults);
      const cappedChildren = Math.min(childCount, remAfterAdults);
      setAdultCount(cappedAdults);
      setChildCount(cappedChildren);
      setInfantCount(Math.min(infantCount, cappedAdults * 2));
    }
  }

  function adjustCounts(nextAdults: number, nextChildren: number, nextInfants: number) {
    if (nextAdults < 1 || nextChildren < 0 || nextInfants < 0) return;
    if (nextInfants > nextAdults * 2) return;
    if (selectedSchedule && selectedSchedule.availableSeats > 0) {
      if (nextAdults + nextChildren > selectedSchedule.availableSeats) {
        return;
      }
    }
    setAdultCount(nextAdults);
    setChildCount(nextChildren);
    setInfantCount(nextInfants);
  }

  function handleProceedToBooking() {
    if (!selectedSchedule || !tour || tour === "error") return;
    const bookUrl = `/tours/${tour.tourId}/book?scheduleId=${encodeURIComponent(
      selectedSchedule.id
    )}&adults=${adultCount}&children=${childCount}&infants=${infantCount}`;

    if (!isAuthenticated) {
      router.push(`/login?redirect=${encodeURIComponent(bookUrl)}`);
      return;
    }
    router.push(bookUrl);
  }

  if (tour === "error") {
    return (
      <div className="mx-auto max-w-3xl px-4 py-24 text-center space-y-4">
        <p className="text-slate-500 font-medium">Không tìm thấy thông tin tour yêu cầu.</p>
        <Link href="/tours" className="inline-flex items-center gap-1.5 text-sm text-teal-600 hover:text-teal-700 font-semibold underline">
          <ArrowLeft size={16} /> Quay lại danh sách Tour
        </Link>
      </div>
    );
  }

  if (!tour) {
    return (
      <div className="mx-auto max-w-7xl px-4 sm:px-6 py-16 animate-pulse space-y-8">
        <div className="h-6 w-32 bg-slate-200 rounded" />
        <div className="h-10 w-2/3 bg-slate-200 rounded" />
        <div className="h-96 bg-slate-200 rounded-3xl" />
      </div>
    );
  }

  const totalPrice = selectedSchedule
    ? adultCount * selectedSchedule.priceAdult + childCount * selectedSchedule.priceChild
    : 0;

  return (
    <div className="mx-auto max-w-7xl px-4 sm:px-6 py-10 space-y-8">
      {/* Back Link */}
      <Link href="/tours" className="inline-flex items-center gap-2 text-sm font-semibold text-stone-500 hover:text-[#E2603F] transition-colors">
        <ArrowLeft size={16} /> Danh mục Tour
      </Link>

      {/* Header Info */}
      <div className="space-y-4">
        <div className="flex flex-wrap items-center gap-3">
          <StatusBadge status={tour.status} />
          {typeof tour.rating === "number" && typeof tour.reviewCount === "number" && tour.reviewCount > 0 && (
            <div className="flex items-center gap-1 text-xs text-[#D4A24C] font-bold bg-[#D4A24C]/15 px-2.5 py-1 rounded-md border border-[#D4A24C]/30">
              <Star size={14} className="fill-[#D4A24C] text-[#D4A24C]" />
              <span>{tour.rating.toFixed(1)}</span>
              <span className="text-stone-500 font-normal">({tour.reviewCount} đánh giá)</span>
            </div>
          )}
        </div>

        <h1 className="text-3xl sm:text-5xl font-extrabold text-stone-900 tracking-tight leading-tight">
          {tour.title}
        </h1>

        <div className="flex flex-wrap gap-4 text-xs font-medium text-stone-600">
          <span className="flex items-center gap-1.5 bg-[#FBF8F2] border border-[#e7e0d3] px-3 py-1.5 rounded-lg">
            <Clock size={14} className="text-[#D4A24C]" /> Thời gian: {tour.duration ?? "3 Ngày 2 Đêm"}
          </span>
          {tour.destinations.map((d) => (
            <span key={d.id} className="flex items-center gap-1.5 bg-[#FBF8F2] border border-[#e7e0d3] px-3 py-1.5 rounded-lg">
              <MapPin size={14} className="text-[#E2603F]" /> Điểm đến: {d.name}, {d.city}
            </span>
          ))}
        </div>
      </div>

      {/* Dynamic Image Gallery */}
      <div className="relative">
        {tourImages.length === 1 && (
          <div
            onClick={() => setActiveLightboxIndex(0)}
            className="h-96 w-full rounded-3xl overflow-hidden shadow-lg relative group cursor-pointer border border-[#e7e0d3]"
          >
            <img
              src={tourImages[0].url}
              alt={tourImages[0].caption || tour.title}
              className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-700"
            />
            <div className="absolute inset-0 bg-gradient-to-t from-black/60 via-transparent to-transparent opacity-80 group-hover:opacity-90 transition-opacity" />
            <div className="absolute bottom-4 left-6 right-6 flex items-center justify-between text-white">
              <span className="text-sm font-semibold line-clamp-1">{tourImages[0].caption}</span>
              <span className="text-xs font-bold bg-white/20 backdrop-blur-md px-3 py-1.5 rounded-xl flex items-center gap-1.5">
                <Maximize2 size={13} /> Phóng to ảnh
              </span>
            </div>
          </div>
        )}

        {tourImages.length === 2 && (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4 rounded-3xl overflow-hidden shadow-lg h-96 border border-[#e7e0d3]">
            {tourImages.map((img, i) => (
              <div
                key={i}
                onClick={() => setActiveLightboxIndex(i)}
                className="relative h-full group cursor-pointer overflow-hidden"
              >
                <img
                  src={img.url}
                  alt={img.caption || `Ảnh ${i + 1}`}
                  className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-700"
                />
                <div className="absolute inset-0 bg-gradient-to-t from-black/60 via-transparent to-transparent opacity-0 group-hover:opacity-90 transition-opacity" />
                <div className="absolute bottom-3 left-4 right-4 text-white opacity-0 group-hover:opacity-100 transition-opacity">
                  <span className="text-xs font-semibold">{img.caption}</span>
                </div>
              </div>
            ))}
          </div>
        )}

        {tourImages.length >= 3 && (
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4 rounded-3xl overflow-hidden shadow-lg h-96 border border-[#e7e0d3]">
            {/* Main large image on left */}
            <div
              onClick={() => setActiveLightboxIndex(0)}
              className="md:col-span-2 relative h-full group cursor-pointer overflow-hidden"
            >
              <img
                src={tourImages[0].url}
                alt={tourImages[0].caption || tour.title}
                className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-700"
              />
              <div className="absolute inset-0 bg-gradient-to-t from-black/60 via-transparent to-transparent opacity-80 group-hover:opacity-90 transition-opacity" />
              <div className="absolute bottom-4 left-6 right-6 text-white">
                <span className="text-xs uppercase tracking-wider text-[#D4A24C] font-bold block mb-0.5">Ảnh Đại Diện Tour</span>
                <span className="text-sm font-semibold line-clamp-1">{tourImages[0].caption}</span>
              </div>
            </div>

            {/* 2 stacked images on right */}
            <div className="hidden md:flex flex-col gap-4 h-full">
              <div
                onClick={() => setActiveLightboxIndex(1)}
                className="relative h-1/2 rounded-tr-2xl group cursor-pointer overflow-hidden"
              >
                <img
                  src={tourImages[1].url}
                  alt={tourImages[1].caption || "Ảnh 2"}
                  className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-700 rounded-tr-2xl"
                />
                <div className="absolute inset-0 bg-gradient-to-t from-black/50 via-transparent to-transparent opacity-0 group-hover:opacity-100 transition-opacity" />
                {tourImages[1].caption && (
                  <div className="absolute bottom-2 left-3 right-3 text-white text-[11px] font-medium opacity-0 group-hover:opacity-100 transition-opacity line-clamp-1">
                    {tourImages[1].caption}
                  </div>
                )}
              </div>

              <div
                onClick={() => setActiveLightboxIndex(2)}
                className="relative h-1/2 rounded-br-2xl group cursor-pointer overflow-hidden"
              >
                <img
                  src={tourImages[2].url}
                  alt={tourImages[2].caption || "Ảnh 3"}
                  className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-700 rounded-br-2xl"
                />
                <div className="absolute inset-0 bg-gradient-to-t from-black/50 via-transparent to-transparent opacity-0 group-hover:opacity-100 transition-opacity" />
                {tourImages.length > 3 && (
                  <div className="absolute inset-0 bg-black/40 backdrop-blur-[2px] flex items-center justify-center text-white font-bold text-sm gap-1.5 transition-colors hover:bg-black/50">
                    <ImageIcon size={16} />
                    <span>+{tourImages.length - 3} ảnh khác</span>
                  </div>
                )}
                {tourImages.length === 3 && tourImages[2].caption && (
                  <div className="absolute bottom-2 left-3 right-3 text-white text-[11px] font-medium opacity-0 group-hover:opacity-100 transition-opacity line-clamp-1">
                    {tourImages[2].caption}
                  </div>
                )}
              </div>
            </div>
          </div>
        )}

        {/* View all photos pill button */}
        <button
          onClick={() => setActiveLightboxIndex(0)}
          className="absolute bottom-4 right-4 bg-white/90 hover:bg-white text-stone-900 text-xs font-bold px-3.5 py-2 rounded-xl shadow-lg backdrop-blur-md border border-stone-200 flex items-center gap-1.5 transition-all hover:scale-105"
        >
          <ImageIcon size={14} className="text-[#E2603F]" /> Xem toàn bộ ảnh ({tourImages.length})
        </button>
      </div>

      {/* Grid Content: Details & Booking Sidebar */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-10">
        {/* Left Column: Route Bar, Description, Itinerary, Services */}
        <div className="lg:col-span-2 space-y-8">
          {/* Saigontourist-Inspired 2x2 Route, Destinations & Transportation Bar */}
          {(() => {
            const origin = tour.departureLocation?.trim() || "Hà Nội";
            const transport = tour.transportation?.trim() || "Xe du lịch đời mới";
            const lowerTrans = transport.toLowerCase();
            const isFlight =
              lowerTrans.includes("airlines") ||
              lowerTrans.includes("air") ||
              lowerTrans.includes("hàng không") ||
              lowerTrans.includes("máy bay");
            const isShip = lowerTrans.includes("du thuyền") || lowerTrans.includes("tàu thủy");
            const destCities =
              tour.destinations && tour.destinations.length > 0
                ? Array.from(new Set(tour.destinations.map((d) => d.city || d.name))).join(", ")
                : "Theo chương trình";
            const sightNames =
              tour.destinations && tour.destinations.length > 0
                ? tour.destinations.map((d) => d.name).join(", ")
                : destCities;

            return (
              <div className="rounded-3xl border border-[#e7e0d3] bg-white p-5 sm:p-6 shadow-sm grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs sm:text-sm">
                <div className="flex items-start gap-2.5">
                  <MapPin size={17} className="text-[#E2603F] shrink-0 mt-0.5" />
                  <div>
                    <span className="font-bold text-stone-900">Hành trình: </span>
                    <span className="text-stone-700 font-medium">
                      {origin} → {destCities}
                    </span>
                  </div>
                </div>

                <div className="flex items-start sm:justify-end gap-2">
                  <Clock size={17} className="text-[#D4A24C] shrink-0 mt-0.5" />
                  <span className="font-extrabold text-stone-900">
                    {tour.duration ?? "3 Ngày 2 Đêm"}
                  </span>
                </div>

                <div className="flex items-start gap-2.5">
                  <Compass size={17} className="text-[#0D2B2B] shrink-0 mt-0.5" />
                  <div>
                    <span className="font-bold text-stone-900">Điểm tham quan: </span>
                    <span className="text-stone-700">{sightNames}</span>
                  </div>
                </div>

                <div className="flex items-start sm:justify-end gap-2">
                  {isFlight ? (
                    <Plane size={17} className="text-[#E2603F] shrink-0 mt-0.5" />
                  ) : isShip ? (
                    <Ship size={17} className="text-teal-700 shrink-0 mt-0.5" />
                  ) : (
                    <Bus size={17} className="text-teal-700 shrink-0 mt-0.5" />
                  )}
                  <div>
                    <span className="font-bold text-stone-900">Phương tiện: </span>
                    <span className="font-bold text-[#0D2B2B]">{transport}</span>
                  </div>
                </div>
              </div>
            );
          })()}

          {/* Description */}
          {(() => {
            const { intro, bullets } = parseDescriptionBlocks(tour.description || "");
            return (
              <div className="bg-white p-6 sm:p-8 rounded-3xl border border-[#e7e0d3] shadow-sm space-y-5">
                <div className="flex items-center justify-between border-b border-[#f5f0e6] pb-3.5">
                  <h2 className="text-xl font-bold text-stone-900 flex items-center gap-2">
                    <Sparkles size={19} className="text-[#E2603F]" />
                    Mô Tả Tổng Quan Tour
                  </h2>
                  <span className="text-xs font-semibold text-stone-500 bg-[#FBF8F2] border border-[#e7e0d3] px-2.5 py-1 rounded-full">
                    Điểm nổi bật
                  </span>
                </div>

                {intro && (
                  <p className="text-stone-700 text-[15px] leading-7 font-medium bg-[#FBF8F2] border-l-4 border-[#E2603F] px-4 py-3 rounded-r-xl">
                    {intro}
                  </p>
                )}

                {bullets.length > 0 && (
                  <ul className="space-y-3.5">
                    {bullets.map((item, idx) => (
                      <li key={idx} className="flex items-start gap-3 text-[15px] leading-7 text-stone-700">
                        <CheckCircle2 size={17} className="text-[#E2603F] shrink-0 mt-1.5" />
                        <div className="space-y-0.5 text-left">
                          {item.lead ? (
                            <>
                              <span className="font-semibold text-stone-900">{item.lead}: </span>
                              <span>{item.body}</span>
                            </>
                          ) : (
                            <span>{item.body}</span>
                          )}
                        </div>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            );
          })()}

          {/* Detailed Itinerary */}
          {tour.itineraries.length > 0 && (() => {
            const sortedItineraries = [...tour.itineraries].sort((a, b) => a.dayNumber - b.dayNumber);
            const allCollapsed = sortedItineraries.every((it) => collapsedDays[it.dayNumber]);
            return (
              <div className="bg-white p-6 sm:p-8 rounded-3xl border border-[#e7e0d3] shadow-sm space-y-6">
                <div className="flex flex-wrap items-center justify-between gap-3 border-b border-[#f5f0e6] pb-3.5">
                  <div className="flex items-center gap-2.5">
                    <h2 className="text-xl font-bold text-stone-900">
                      Lịch Trình Chi Tiết Theo Ngày
                    </h2>
                    <span className="text-xs font-bold text-[#0D2B2B] bg-[#FBF8F2] border border-[#e7e0d3] px-2.5 py-1 rounded-full">
                      {sortedItineraries.length} ngày
                    </span>
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      const next: Record<number, boolean> = {};
                      sortedItineraries.forEach((it) => {
                        next[it.dayNumber] = !allCollapsed;
                      });
                      setCollapsedDays(next);
                    }}
                    className="text-xs font-semibold text-[#E2603F] hover:text-[#c94f30] transition-colors"
                  >
                    {allCollapsed ? "Mở rộng tất cả" : "Thu gọn tất cả"}
                  </button>
                </div>

                <div className="space-y-5">
                  {sortedItineraries.map((it, idx) => {
                    const { title: dayTitle, meals } = formatDayTitle(it.title);
                    const lines = parseItineraryLines(it.content);
                    const isCollapsed = !!collapsedDays[it.dayNumber];
                    const dayPhoto = tourImages.length > 1 && idx < tourImages.length ? tourImages[idx] : null;

                    return (
                      <div
                        key={it.id}
                        className="relative pl-9 pb-5 border-l-2 border-[#E2603F]/30 last:border-l-0 last:pb-0"
                      >
                        <div className="absolute -left-[17px] top-1 w-8 h-8 rounded-full bg-[#0D2B2B] text-[#D4A24C] font-bold text-xs flex items-center justify-center shadow-md border border-[#D4A24C]/40">
                          N{it.dayNumber}
                        </div>

                        <div className="rounded-2xl border border-[#ede6d9] bg-[#FDFBF7] overflow-hidden transition-all">
                          <button
                            type="button"
                            onClick={() =>
                              setCollapsedDays((prev) => ({
                                ...prev,
                                [it.dayNumber]: !prev[it.dayNumber],
                              }))
                            }
                            className="w-full text-left px-5 py-4 flex items-start justify-between gap-3 hover:bg-[#FBF8F2] transition-colors"
                          >
                            <div className="space-y-1.5">
                              <div className="flex flex-wrap items-center gap-2">
                                <span className="text-[11px] font-bold uppercase tracking-wider text-[#E2603F]">
                                  Ngày {it.dayNumber}
                                </span>
                                {meals && (
                                  <span className="inline-flex items-center gap-1 text-[11px] font-medium text-stone-600 bg-white border border-[#e7e0d3] px-2 py-0.5 rounded-full">
                                    <Utensils size={11} className="text-[#D4A24C]" />
                                    {meals}
                                  </span>
                                )}
                              </div>
                              <h4 className="font-bold text-stone-900 text-base leading-snug">
                                {dayTitle}
                              </h4>
                            </div>
                            <ChevronDown
                              size={18}
                              className={`text-stone-400 shrink-0 mt-1 transition-transform duration-200 ${isCollapsed ? "-rotate-90" : "rotate-0"
                                }`}
                            />
                          </button>

                          {!isCollapsed && (
                            <div className="px-5 pb-5 pt-2 border-t border-[#f1ebe0] bg-white space-y-4">
                              <div className="space-y-3 text-left">
                                {lines.map((item, lineIdx) => (
                                  <div
                                    key={lineIdx}
                                    className="text-[14.5px] leading-7 text-stone-700"
                                  >
                                    {item.tag && (
                                      <span className="inline-block font-semibold text-xs text-[#0D2B2B] bg-[#FBF8F2] border border-[#e7e0d3] px-2.5 py-0.5 rounded-md mr-2 align-baseline">
                                        {item.tag}
                                      </span>
                                    )}
                                    {item.lead && (
                                      <span className="font-semibold text-stone-900">
                                        {item.lead}:{" "}
                                      </span>
                                    )}
                                    <span>{item.text}</span>
                                  </div>
                                ))}
                              </div>

                              {dayPhoto && (
                                <div
                                  onClick={() => setActiveLightboxIndex(idx)}
                                  className="relative h-52 sm:h-60 w-full rounded-2xl overflow-hidden border border-[#e7e0d3] group cursor-pointer"
                                >
                                  <img
                                    src={dayPhoto.url}
                                    alt={dayPhoto.caption || dayTitle}
                                    className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-500"
                                  />
                                  <div className="absolute inset-0 bg-gradient-to-t from-black/55 via-transparent to-transparent" />
                                  <div className="absolute bottom-3 left-4 right-4 flex items-center justify-between text-white">
                                    <span className="text-xs font-medium line-clamp-1">
                                      {dayPhoto.caption || dayTitle}
                                    </span>
                                    <span className="text-[11px] font-semibold bg-white/20 backdrop-blur-sm px-2.5 py-1 rounded-lg flex items-center gap-1 shrink-0">
                                      <Maximize2 size={11} /> Xem ảnh
                                    </span>
                                  </div>
                                </div>
                              )}
                            </div>
                          )}
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>
            );
          })()}

          {/* Included / Excluded Services */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-6">
            <div className="bg-[#FBF8F2] border border-[#e7e0d3] p-6 rounded-3xl space-y-3">
              <h3 className="font-bold text-stone-900 text-sm flex items-center gap-2">
                <CheckCircle2 size={18} className="text-[#E2603F]" /> Dịch Vụ Bao Gồm
              </h3>
              <ul className="space-y-2 text-xs text-stone-700">
                {(tour.includedServices && tour.includedServices.length > 0
                  ? tour.includedServices
                  : [
                      `Phương tiện vận chuyển: ${tour.transportation || "Theo chương trình"}`,
                      `Khách sạn tiêu chuẩn ${tour.hotelStarRating ?? 4} sao (ăn sáng buffet)`,
                      "Các bữa ăn chính & vé tham quan theo lịch trình",
                      "Hướng dẫn viên chuyên nghiệp & Bảo hiểm du lịch",
                    ]
                ).map((inc, i) => (
                  <li key={i} className="flex items-start gap-2">
                    <span className="w-1.5 h-1.5 rounded-full bg-[#E2603F] shrink-0 mt-1.5" />
                    <span>{inc}</span>
                  </li>
                ))}
              </ul>
            </div>

            <div className="bg-[#FBF8F2] border border-[#e7e0d3] p-6 rounded-3xl space-y-3">
              <h3 className="font-bold text-stone-900 text-sm flex items-center gap-2">
                <XCircle size={18} className="text-stone-400" /> Chưa Bao Gồm
              </h3>
              <ul className="space-y-2 text-xs text-stone-600">
                {(tour.excludedServices && tour.excludedServices.length > 0
                  ? tour.excludedServices
                  : [
                      "Phụ thu phòng đơn (nếu ngủ riêng 1 người/phòng)",
                      "Chi phí cá nhân & đồ uống tự gọi ngoài chương trình",
                      "Thuế GTGT (VAT) theo quy định hiện hành",
                    ]
                ).map((exc, i) => (
                  <li key={i} className="flex items-start gap-2">
                    <span className="w-1.5 h-1.5 rounded-full bg-stone-400 shrink-0 mt-1.5" />
                    <span>{exc}</span>
                  </li>
                ))}
              </ul>
            </div>
          </div>

          {/* Hotel & Pickup / Dropoff Information Card */}
          <div className="bg-white p-6 sm:p-8 rounded-3xl border border-[#e7e0d3] shadow-sm space-y-5">
            <div className="flex items-center justify-between border-b border-[#f5f0e6] pb-3.5">
              <h2 className="text-xl font-bold text-stone-900 flex items-center gap-2">
                <Building2 size={19} className="text-[#E2603F]" />
                Thông Tin Khách Sạn & Điểm Đón / Trả Khách
              </h2>
              <span className="text-xs font-semibold text-[#0D2B2B] bg-[#FBF8F2] border border-[#e7e0d3] px-2.5 py-1 rounded-full">
                Dịch vụ tiêu chuẩn
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
              <div className="p-4 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3] space-y-2">
                <div className="flex items-center justify-between">
                  <span className="text-[11px] font-bold uppercase tracking-wider text-[#E2603F] flex items-center gap-1.5">
                    <Building2 size={14} /> Khách Sạn Lưu Trú
                  </span>
                  <div className="flex items-center gap-0.5 text-[#D4A24C]">
                    {Array.from({ length: tour.hotelStarRating ?? 4 }).map((_, i) => (
                      <Star key={i} size={11} className="fill-[#D4A24C]" />
                    ))}
                  </div>
                </div>
                <p className="text-sm font-bold text-stone-900">
                  {tour.hotelName || "Khách sạn & Resort Tiêu Chuẩn 4 Sao Trung Tâm"}
                </p>
                <p className="text-xs text-stone-500">
                  Tiêu chuẩn {tour.hotelStarRating ?? 4} sao tiện nghi, bao gồm buffet sáng mỗi ngày.
                </p>
              </div>

              <div className="p-4 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3] space-y-2">
                <span className="text-[11px] font-bold uppercase tracking-wider text-teal-700 flex items-center gap-1.5">
                  <Bus size={14} /> Điểm Đón Khách
                </span>
                <p className="text-sm font-bold text-stone-900">
                  {tour.pickupLocation || "Sân bay / Nhà ga trung tâm hoặc Điểm hẹn Văn phòng Lữ hành (07:30)"}
                </p>
                <p className="text-xs text-stone-500">
                  Phương tiện chính: <strong>{tour.transportation || "Theo chương trình"}</strong> · Hướng dẫn viên đón đoàn đúng giờ hẹn.
                </p>
              </div>

              <div className="p-4 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3] space-y-2">
                <span className="text-[11px] font-bold uppercase tracking-wider text-stone-600 flex items-center gap-1.5">
                  <MapPin size={14} className="text-[#E2603F]" /> Điểm Trả Khách
                </span>
                <p className="text-sm font-bold text-stone-900">
                  {tour.dropoffLocation || "Sân bay / Nhà ga trung tâm hoặc Điểm đón ban đầu theo yêu cầu"}
                </p>
                <p className="text-xs text-stone-500">
                  Tiễn đoàn an toàn về lại điểm hẹn hoặc sân bay khi kết thúc hành trình.
                </p>
              </div>
            </div>
          </div>

          {/* Interactive Location Map */}
          <TourLocationMap
            title={tour.title}
            destinationQuery={
              tour.mapLocation ||
              (tour.destinations && tour.destinations.length > 0
                ? `${tour.destinations[0].name}, ${tour.destinations[0].city}, Việt Nam`
                : tour.title)
            }
            hotelName={tour.hotelName}
            pickupLocation={tour.pickupLocation}
            dropoffLocation={tour.dropoffLocation}
          />
        </div>

        {/* Right Sidebar: Compact Booking Calculator Widget */}
        <div className="lg:col-span-1">
          <div className="lg:sticky lg:top-20 lg:max-h-[calc(100vh-6rem)] flex flex-col rounded-3xl border border-[#e7e0d3] bg-white shadow-xl overflow-hidden">
            {/* Top Tour Code Strip */}
            <div className="shrink-0 bg-[#0D2B2B] px-5 py-3 flex items-center justify-between text-xs text-white border-b border-[#123A3A]">
              <span className="text-stone-300 font-medium">Mã tour:</span>
              <span className="font-mono font-extrabold tracking-wide text-[#D4A24C] text-sm">
                {tour.code}
              </span>
            </div>

            {/* Scrollable Body: Departure Dates & Passenger Steppers */}
            <div className="flex-1 min-h-0 overflow-y-auto p-4 sm:p-5 space-y-4">
              {/* Departure Dates Grid */}
              <div className="space-y-2.5">
                <div className="flex items-center justify-between">
                  <p className="text-[11px] font-extrabold uppercase tracking-wider text-stone-500">
                    Ngày khởi hành
                  </p>
                  {selectedSchedule && (
                    <span className="text-[11px] font-bold text-[#0D2B2B] flex items-center gap-1">
                      <Users size={12} className="text-[#E2603F]" />
                      {selectedSchedule.availableSeats > 0
                        ? `Còn ${selectedSchedule.availableSeats} chỗ`
                        : "Hết chỗ"}
                    </span>
                  )}
                </div>

                {tour.schedules.length === 0 ? (
                  <p className="text-xs text-stone-400 py-4 text-center bg-[#FBF8F2] rounded-2xl border border-[#e7e0d3]">
                    Chưa có lịch khởi hành mở bán.
                  </p>
                ) : (
                  <div className="grid grid-cols-3 gap-2">
                    {tour.schedules.map((s) => {
                      const active = selectedSchedule?.id === s.id;
                      const soldOut = s.availableSeats <= 0;
                      return (
                        <button
                          key={s.id}
                          type="button"
                          disabled={soldOut}
                          onClick={() => handleSelectSchedule(s)}
                          className={`rounded-2xl border px-2 py-2 text-center transition-all disabled:opacity-40 disabled:cursor-not-allowed ${active
                              ? "bg-[#E2603F] border-[#E2603F] text-white shadow-md shadow-[#E2603F]/25"
                              : "bg-[#FBF8F2] border-[#e7e0d3] text-stone-800 hover:border-[#E2603F]/60 hover:bg-white"
                            }`}
                        >
                          <span className="block text-xs sm:text-sm font-extrabold tracking-tight">
                            {formatDayMonth(s.departureTime)}
                          </span>
                          <span
                            className={`block my-1 border-t border-dashed ${active ? "border-white/40" : "border-[#e7e0d3]"
                              }`}
                          />
                          <span
                            className={`block text-[11px] font-bold ${active ? "text-white" : "text-[#E2603F]"
                              }`}
                          >
                            {soldOut ? "Hết chỗ" : formatCompactCurrency(s.priceAdult)}
                          </span>
                        </button>
                      );
                    })}
                  </div>
                )}

                {selectedSchedule && (
                  <p className="text-[11px] text-stone-500 flex items-center gap-1.5 pt-0.5">
                    <CalendarDays size={13} className="text-[#E2603F] shrink-0" />
                    <span>
                      Khởi hành lúc{" "}
                      <strong className="text-stone-800">
                        {formatDateTime(selectedSchedule.departureTime)}
                      </strong>
                    </span>
                  </p>
                )}
              </div>

              {/* Passenger Steppers */}
              {selectedSchedule && (
                <div className="space-y-2.5 pt-3.5 border-t border-[#f5f0e6]">
                  <p className="text-[11px] font-extrabold uppercase tracking-wider text-stone-500">
                    Số người
                  </p>

                  {/* Adult */}
                  <div className="flex items-center justify-between gap-3">
                    <div>
                      <p className="text-xs sm:text-sm font-bold text-stone-900">Người lớn</p>
                      <p className="text-xs font-extrabold text-[#E2603F]">
                        {formatCurrency(selectedSchedule.priceAdult)}
                      </p>
                    </div>
                    <div className="flex items-center gap-2.5">
                      <button
                        type="button"
                        disabled={adultCount <= 1}
                        onClick={() => adjustCounts(adultCount - 1, childCount, infantCount)}
                        className="w-8 h-8 rounded-full border border-[#e7e0d3] bg-[#FBF8F2] hover:bg-white hover:border-[#E2603F] flex items-center justify-center text-stone-700 transition-colors disabled:opacity-40"
                        aria-label="Giảm người lớn"
                      >
                        <Minus size={13} />
                      </button>
                      <span className="w-6 text-center text-sm font-extrabold text-stone-900">
                        {adultCount}
                      </span>
                      <button
                        type="button"
                        disabled={
                          selectedSchedule.availableSeats > 0 &&
                          adultCount + childCount >= selectedSchedule.availableSeats
                        }
                        onClick={() => adjustCounts(adultCount + 1, childCount, infantCount)}
                        className="w-8 h-8 rounded-full border border-[#e7e0d3] bg-[#FBF8F2] hover:bg-white hover:border-[#E2603F] flex items-center justify-center text-stone-700 transition-colors disabled:opacity-40"
                        aria-label="Tăng người lớn"
                      >
                        <Plus size={13} />
                      </button>
                    </div>
                  </div>

                  {/* Child */}
                  <div className="flex items-center justify-between gap-3">
                    <div>
                      <p className="text-xs sm:text-sm font-bold text-stone-900">Trẻ em</p>
                      <p className="text-xs font-extrabold text-[#E2603F]">
                        {formatCurrency(selectedSchedule.priceChild)}
                      </p>
                    </div>
                    <div className="flex items-center gap-2.5">
                      <button
                        type="button"
                        disabled={childCount <= 0}
                        onClick={() => adjustCounts(adultCount, childCount - 1, infantCount)}
                        className="w-8 h-8 rounded-full border border-[#e7e0d3] bg-[#FBF8F2] hover:bg-white hover:border-[#E2603F] flex items-center justify-center text-stone-700 transition-colors disabled:opacity-40"
                        aria-label="Giảm trẻ em"
                      >
                        <Minus size={13} />
                      </button>
                      <span className="w-6 text-center text-sm font-extrabold text-stone-900">
                        {childCount}
                      </span>
                      <button
                        type="button"
                        disabled={
                          selectedSchedule.availableSeats > 0 &&
                          adultCount + childCount >= selectedSchedule.availableSeats
                        }
                        onClick={() => adjustCounts(adultCount, childCount + 1, infantCount)}
                        className="w-8 h-8 rounded-full border border-[#e7e0d3] bg-[#FBF8F2] hover:bg-white hover:border-[#E2603F] flex items-center justify-center text-stone-700 transition-colors disabled:opacity-40"
                        aria-label="Tăng trẻ em"
                      >
                        <Plus size={13} />
                      </button>
                    </div>
                  </div>

                  {/* Infant */}
                  <div className="flex items-center justify-between gap-3">
                    <div>
                      <p className="text-xs sm:text-sm font-bold text-stone-900">Em bé</p>
                      <p className="text-xs font-extrabold text-emerald-700">0 ₫</p>
                    </div>
                    <div className="flex items-center gap-2.5">
                      <button
                        type="button"
                        disabled={infantCount <= 0}
                        onClick={() => adjustCounts(adultCount, childCount, infantCount - 1)}
                        className="w-8 h-8 rounded-full border border-[#e7e0d3] bg-[#FBF8F2] hover:bg-white hover:border-[#E2603F] flex items-center justify-center text-stone-700 transition-colors disabled:opacity-40"
                        aria-label="Giảm em bé"
                      >
                        <Minus size={13} />
                      </button>
                      <span className="w-6 text-center text-sm font-extrabold text-stone-900">
                        {infantCount}
                      </span>
                      <button
                        type="button"
                        disabled={infantCount >= adultCount * 2}
                        onClick={() => adjustCounts(adultCount, childCount, infantCount + 1)}
                        className="w-8 h-8 rounded-full border border-[#e7e0d3] bg-[#FBF8F2] hover:bg-white hover:border-[#E2603F] flex items-center justify-center text-stone-700 transition-colors disabled:opacity-40"
                        aria-label="Tăng em bé"
                      >
                        <Plus size={13} />
                      </button>
                    </div>
                  </div>
                </div>
              )}
            </div>

            {/* Pinned Footer: Price Summary & CTA Button */}
            <div className="shrink-0 border-t border-[#f0e9dc] bg-white p-4 sm:p-5 space-y-3">
              {/* Price Summary Box */}
              <div className="rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3] px-3.5 py-3 space-y-2 text-xs">
                {selectedSchedule && (
                  <div className="space-y-1 border-b border-[#e7e0d3] pb-2">
                    <div className="flex items-center justify-between text-stone-600">
                      <span>Người lớn × {adultCount}</span>
                      <span className="font-bold text-stone-900">
                        {formatCurrency(adultCount * selectedSchedule.priceAdult)}
                      </span>
                    </div>
                    {childCount > 0 && (
                      <div className="flex items-center justify-between text-stone-600">
                        <span>Trẻ em × {childCount}</span>
                        <span className="font-bold text-stone-900">
                          {formatCurrency(childCount * selectedSchedule.priceChild)}
                        </span>
                      </div>
                    )}
                    {infantCount > 0 && (
                      <div className="flex items-center justify-between text-stone-600">
                        <span>Em bé × {infantCount}</span>
                        <span className="font-bold text-emerald-700">0 ₫</span>
                      </div>
                    )}
                  </div>
                )}

                <div className="flex items-baseline justify-between">
                  <span className="text-sm font-extrabold text-stone-900">Tổng cộng</span>
                  <span className="font-display text-lg sm:text-xl font-extrabold text-[#E2603F]">
                    {formatCurrency(totalPrice)}
                  </span>
                </div>
              </div>

              {/* CTA Button */}
              <div className="space-y-2">
                <button
                  type="button"
                  disabled={!selectedSchedule || selectedSchedule.availableSeats <= 0}
                  onClick={handleProceedToBooking}
                  className="w-full cursor-pointer bg-[#E2603F] hover:bg-[#d55333] text-white font-extrabold text-sm py-3.5 rounded-2xl shadow-lg shadow-[#E2603F]/30 transition-all flex items-center justify-center gap-2 disabled:opacity-50 disabled:cursor-not-allowed"
                >
                  <Ticket size={18} />
                  <span>Đặt tour ngay</span>
                </button>
                <p className="text-[11px] text-stone-400 text-center flex items-center justify-center gap-1">
                  <ShieldCheck size={13} className="text-[#0D2B2B]" />
                  Giữ chỗ miễn phí 15 phút · Không thu phí ẩn
                </p>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Interactive Lightbox Modal */}
      {activeLightboxIndex !== null && (
        <div className="fixed inset-0 bg-black/95 z-50 flex flex-col justify-between p-4 sm:p-6 backdrop-blur-md animate-in fade-in">
          {/* Top Bar */}
          <div className="flex items-center justify-between text-white border-b border-white/10 pb-3">
            <div>
              <h3 className="font-bold text-sm sm:text-base line-clamp-1">{tour.title}</h3>
              <p className="text-xs text-stone-400">
                Ảnh {activeLightboxIndex + 1} trên {tourImages.length}
              </p>
            </div>
            <button
              onClick={() => setActiveLightboxIndex(null)}
              className="w-9 h-9 rounded-full bg-white/10 hover:bg-white/20 text-white flex items-center justify-center transition-colors"
            >
              <X size={18} />
            </button>
          </div>

          {/* Center: Image & Controls */}
          <div className="relative flex-1 flex items-center justify-center my-4">
            {tourImages.length > 1 && (
              <button
                onClick={(e) => {
                  e.stopPropagation();
                  setActiveLightboxIndex((prev) => (prev !== null && prev > 0 ? prev - 1 : tourImages.length - 1));
                }}
                className="absolute left-2 sm:left-4 z-10 w-11 h-11 rounded-full bg-white/15 hover:bg-white/30 text-white flex items-center justify-center backdrop-blur-md transition-all hover:scale-110"
              >
                <ChevronLeft size={22} />
              </button>
            )}

            <div className="max-h-[70vh] flex flex-col items-center justify-center max-w-4xl px-2">
              <img
                src={tourImages[activeLightboxIndex].url}
                alt={tourImages[activeLightboxIndex].caption || "Tour Photo"}
                className="max-h-[65vh] max-w-full object-contain rounded-2xl shadow-2xl"
              />
              {tourImages[activeLightboxIndex].caption && (
                <p className="mt-3 text-center text-xs sm:text-sm text-stone-300 font-medium bg-black/40 px-4 py-1.5 rounded-full border border-white/10">
                  {tourImages[activeLightboxIndex].caption}
                </p>
              )}
            </div>

            {tourImages.length > 1 && (
              <button
                onClick={(e) => {
                  e.stopPropagation();
                  setActiveLightboxIndex((prev) => (prev !== null && prev < tourImages.length - 1 ? prev + 1 : 0));
                }}
                className="absolute right-2 sm:right-4 z-10 w-11 h-11 rounded-full bg-white/15 hover:bg-white/30 text-white flex items-center justify-center backdrop-blur-md transition-all hover:scale-110"
              >
                <ChevronRight size={22} />
              </button>
            )}
          </div>

          {/* Bottom Thumbnails Strip */}
          {tourImages.length > 1 && (
            <div className="flex items-center justify-center gap-2 overflow-x-auto py-2 border-t border-white/10 max-w-2xl mx-auto w-full">
              {tourImages.map((img, idx) => (
                <button
                  key={idx}
                  onClick={() => setActiveLightboxIndex(idx)}
                  className={`w-14 h-14 rounded-xl overflow-hidden shrink-0 border-2 transition-all ${idx === activeLightboxIndex
                    ? "border-[#D4A24C] scale-105 opacity-100"
                    : "border-transparent opacity-50 hover:opacity-80"
                    }`}
                >
                  <img src={img.url} alt={`thumb ${idx}`} className="w-full h-full object-cover" />
                </button>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
