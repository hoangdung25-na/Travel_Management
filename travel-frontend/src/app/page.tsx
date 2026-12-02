"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import Link from "next/link";
import {
  Search,
  MapPin,
  Sparkles,
  ArrowRight,
  ShieldCheck,
  Zap,
  CreditCard,
  Compass,
} from "lucide-react";
import { tourService } from "@/lib/services/tour-service";
import { TourVm, DestinationVm } from "@/lib/types";
import { TourCard } from "@/components/tours/TourCard";
import { TourCardSkeleton } from "@/components/tours/TourCardSkeleton";

export default function HomePage() {
  const router = useRouter();
  const [keyword, setKeyword] = useState("");
  const [destination, setDestination] = useState("");
  const [activeDestFilter, setActiveDestFilter] = useState<string>("");
  const [featured, setFeatured] = useState<TourVm[] | null>(null);
  const [destinations, setDestinations] = useState<DestinationVm[]>([]);

  useEffect(() => {
    tourService
      .listDestinations()
      .then((res) => {
        setDestinations(res ?? []);
      })
      .catch(() => setDestinations([]));
  }, []);

  useEffect(() => {
    let active = true;

    tourService
      .search({
        destination: activeDestFilter || undefined,
        page: 0,
        size: 6,
      })
      .then((res) => {
        if (active) setFeatured(res?.content ?? []);
      })
      .catch(() => {
        if (active) setFeatured([]);
      });

    return () => {
      active = false;
    };
  }, [activeDestFilter]);

  function handleSelectDestFilter(city: string) {
    if (city === activeDestFilter) return;
    setFeatured(null);
    setActiveDestFilter(city);
  }

  function handleSearch(e: React.FormEvent) {
    e.preventDefault();
    const params = new URLSearchParams();
    if (keyword.trim()) params.set("keyword", keyword.trim());
    if (destination.trim()) params.set("destination", destination.trim());
    router.push(`/tours?${params.toString()}`);
  }

  return (
    <div className="space-y-16 pb-16">
      {/* Hero Section + Quick Search */}
      <section className="relative overflow-hidden hero-gradient text-white pt-14 pb-20 md:pt-20 md:pb-28">
        <div className="absolute inset-0 opacity-10 [background-image:radial-gradient(circle_at_1px_1px,#fff_1px,transparent_0)] [background-size:24px_24px]" />
        <div className="relative mx-auto max-w-7xl px-4 sm:px-6">
          <div className="max-w-3xl space-y-6">
            <div className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-[#D4A24C]/20 border border-[#D4A24C]/40 text-[#D4A24C] text-xs font-semibold backdrop-blur-md">
              <Sparkles size={14} className="text-[#D4A24C]" />
              <span>Du lịch Việt Nam</span>
            </div>

            <h1 className="text-4xl sm:text-5xl lg:text-6xl font-extrabold tracking-tight leading-tight">
              Khám Phá Việt Nam.
              <br />
              <span className="text-[#D4A24C]">
                Hành Trình Trọn Vẹn Niềm Vui.
              </span>
            </h1>

            <p className="text-stone-300 text-base sm:text-lg leading-relaxed max-w-2xl">
              Tìm kiếm điểm đến yêu thích, đặt tour nhanh chóng và thanh toán trực tuyến tiện lợi cho kỳ nghỉ của bạn.
            </p>

            {/* Quick Search Form */}
            <form
              onSubmit={handleSearch}
              className="pt-2 flex flex-col sm:flex-row gap-2.5 bg-white/95 p-2.5 rounded-2xl shadow-2xl shadow-black/30 backdrop-blur-md border border-[#e7e0d3] text-stone-800"
            >
              <div className="flex items-center gap-3 flex-1 px-3 py-2.5 border-b sm:border-b-0 sm:border-r border-stone-200">
                <Search size={20} className="text-[#E2603F] shrink-0" />
                <input
                  value={keyword}
                  onChange={(e) => setKeyword(e.target.value)}
                  placeholder="Tên tour hoặc từ khóa (Đà Nẵng, Phú Quốc...)"
                  className="w-full bg-transparent text-stone-800 text-sm font-medium placeholder:text-stone-400 focus:outline-none"
                />
              </div>

              <div className="flex items-center gap-3 sm:w-56 px-3 py-2.5">
                <MapPin size={20} className="text-[#D4A24C] shrink-0" />
                <input
                  list="home-destinations-list"
                  value={destination}
                  onChange={(e) => setDestination(e.target.value)}
                  placeholder="Điểm đến mong muốn"
                  className="w-full bg-transparent text-stone-800 text-sm font-medium placeholder:text-stone-400 focus:outline-none"
                />
                <datalist id="home-destinations-list">
                  {destinations.map((dest) => (
                    <option key={dest.id} value={dest.city} />
                  ))}
                </datalist>
              </div>

              <button
                type="submit"
                className="bg-[#E2603F] hover:bg-[#d55333] text-white font-semibold text-sm px-7 py-3.5 rounded-xl shadow-lg shadow-[#E2603F]/30 transition-all shrink-0 flex items-center justify-center gap-2 cursor-pointer"
              >
                <span>Tìm kiếm</span>
                <ArrowRight size={16} />
              </button>
            </form>
          </div>

          {/* Quick Highlights */}
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 pt-10 text-xs font-medium text-stone-200 max-w-2xl">
            <div className="flex items-center gap-2.5 bg-[#123A3A]/80 border border-[#1f5252] p-3 rounded-xl backdrop-blur-md">
              <Zap size={18} className="text-[#D4A24C] shrink-0" />
              <span>Đặt chỗ nhanh chóng</span>
            </div>
            <div className="flex items-center gap-2.5 bg-[#123A3A]/80 border border-[#1f5252] p-3 rounded-xl backdrop-blur-md">
              <CreditCard size={18} className="text-[#E2603F] shrink-0" />
              <span>Thanh toán VNPAY & MoMo</span>
            </div>
            <div className="flex items-center gap-2.5 bg-[#123A3A]/80 border border-[#1f5252] p-3 rounded-xl backdrop-blur-md">
              <Sparkles size={18} className="text-[#D4A24C] shrink-0" />
              <span>Tư vấn lịch trình 24/7</span>
            </div>
          </div>
        </div>
      </section>

      {/* Popular Destinations */}
      <section className="mx-auto max-w-7xl px-4 sm:px-6">
        <div className="flex items-end justify-between mb-8">
          <div>
            <span className="text-xs uppercase tracking-widest text-[#E2603F] font-bold block mb-1">
              Điểm Đến Nổi Bật
            </span>
            <h2 className="text-2xl sm:text-3xl font-extrabold text-stone-900 tracking-tight">
              Điểm Đến Được Yêu Thích
            </h2>
          </div>
          <Link
            href="/tours"
            className="hidden sm:flex items-center gap-1.5 text-sm font-semibold text-[#E2603F] hover:text-[#d55333] transition-colors"
          >
            Xem tất cả điểm đến <ArrowRight size={16} />
          </Link>
        </div>

        {destinations.length > 0 ? (
          <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-4">
            {destinations.slice(0, 6).map((dest) => (
              <Link
                key={dest.id}
                href={`/tours?destination=${encodeURIComponent(dest.city)}`}
                className="group relative h-44 rounded-2xl overflow-hidden shadow-sm hover:shadow-xl transition-all duration-300 block border border-[#e7e0d3]"
              >
                <img
                  src={
                    dest.imageUrl ||
                    "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?auto=format&fit=crop&w=800&q=80"
                  }
                  alt={dest.name}
                  onError={(e) => {
                    e.currentTarget.src =
                      "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?auto=format&fit=crop&w=800&q=80";
                  }}
                  className="h-full w-full object-cover group-hover:scale-110 transition-transform duration-500"
                />
                <div className="absolute inset-0 bg-gradient-to-t from-[#0D2B2B]/90 via-[#0D2B2B]/30 to-transparent" />
                <div className="absolute bottom-3 left-3 right-3 text-white">
                  <p className="font-bold text-sm leading-tight group-hover:text-[#D4A24C] transition-colors">
                    {dest.city}
                  </p>
                  <p className="text-[11px] text-stone-300 mt-0.5">
                    {dest.tourCount ?? 10}+ tour
                  </p>
                </div>
              </Link>
            ))}
          </div>
        ) : (
          <div className="rounded-2xl border border-[#e7e0d3] bg-white p-8 text-center text-sm text-stone-500">
            Đang cập nhật danh sách điểm đến nổi bật.{" "}
            <Link href="/tours" className="text-[#E2603F] font-semibold hover:underline">
              Khám phá tất cả tour
            </Link>
          </div>
        )}
      </section>

      {/* Featured Tours Catalog Grid + Quick Destination Tabs */}
      <section className="mx-auto max-w-7xl px-4 sm:px-6">
        <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4 mb-6">
          <div>
            <span className="text-xs uppercase tracking-widest text-[#D4A24C] font-bold block mb-1">
              Gợi Ý Dành Cho Bạn
            </span>
            <h2 className="text-2xl sm:text-3xl font-extrabold text-stone-900 tracking-tight">
              Tour Nổi Bật
            </h2>
          </div>
          <Link
            href="/tours"
            className="flex items-center gap-1.5 text-sm font-semibold text-[#E2603F] hover:text-[#d55333] transition-colors"
          >
            Xem toàn bộ Tour <ArrowRight size={16} />
          </Link>
        </div>

        {/* Quick Destination Filter Pills */}
        {destinations.length > 0 && (
          <div className="flex items-center gap-2 overflow-x-auto pb-4 mb-4">
            <button
              type="button"
              onClick={() => handleSelectDestFilter("")}
              className={`px-4 py-2 rounded-full text-xs font-semibold transition-all whitespace-nowrap cursor-pointer ${
                activeDestFilter === ""
                  ? "bg-[#0D2B2B] text-white shadow-sm"
                  : "bg-white border border-[#e7e0d3] text-stone-600 hover:border-[#E2603F] hover:text-[#E2603F]"
              }`}
            >
              Tất cả điểm đến
            </button>
            {destinations.slice(0, 5).map((dest) => {
              const isSelected = activeDestFilter === dest.city;
              return (
                <button
                  key={dest.id}
                  type="button"
                  onClick={() => handleSelectDestFilter(dest.city)}
                  className={`px-4 py-2 rounded-full text-xs font-semibold transition-all whitespace-nowrap cursor-pointer ${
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

        <div className="grid sm:grid-cols-2 lg:grid-cols-3 gap-6">
          {featured === null &&
            Array.from({ length: 6 }).map((_, i) => <TourCardSkeleton key={i} />)}
          {featured?.length === 0 && (
            <div className="col-span-full rounded-2xl border border-[#e7e0d3] bg-white p-8 text-center text-stone-500 text-sm">
              Chưa có tour nào phù hợp để hiển thị.
            </div>
          )}
          {featured?.map((tour) => (
            <TourCard key={tour.tourId} tour={tour} />
          ))}
        </div>
      </section>

      {/* Why Choose Us Strip (Consistent with System Capabilities) */}
      <section className="mx-auto max-w-7xl px-4 sm:px-6">
        <div className="rounded-3xl bg-white border border-[#e7e0d3] p-6 sm:p-10 shadow-sm">
          <div className="mb-8">
            <span className="text-xs uppercase tracking-widest text-[#E2603F] font-bold block mb-1">
              Trải Nghiệm Tin Cậy
            </span>
            <h2 className="text-2xl font-extrabold text-stone-900 tracking-tight">
              Vì Sao Chọn TravelPlatform?
            </h2>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6">
            <div className="space-y-2.5 p-4 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3]/80">
              <div className="w-10 h-10 rounded-xl bg-[#0D2B2B] text-[#D4A24C] flex items-center justify-center">
                <Compass size={20} />
              </div>
              <h3 className="font-bold text-stone-900 text-sm">Lịch trình rõ ràng</h3>
              <p className="text-xs text-stone-600 leading-relaxed">
                Thông tin chi tiết từng ngày, giá vé người lớn/trẻ em và số chỗ còn trống minh bạch.
              </p>
            </div>

            <div className="space-y-2.5 p-4 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3]/80">
              <div className="w-10 h-10 rounded-xl bg-[#E2603F]/10 text-[#E2603F] flex items-center justify-center">
                <Zap size={20} />
              </div>
              <h3 className="font-bold text-stone-900 text-sm">Đặt chỗ tức thì</h3>
              <p className="text-xs text-stone-600 leading-relaxed">
                Chọn ngày khởi hành, giữ chỗ nhanh chóng và theo dõi trạng thái đơn đặt tour trực tuyến.
              </p>
            </div>

            <div className="space-y-2.5 p-4 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3]/80">
              <div className="w-10 h-10 rounded-xl bg-[#D4A24C]/15 text-[#D4A24C] flex items-center justify-center">
                <CreditCard size={20} />
              </div>
              <h3 className="font-bold text-stone-900 text-sm">Thanh toán an toàn</h3>
              <p className="text-xs text-stone-600 leading-relaxed">
                Tích hợp thanh toán trực tuyến qua VNPAY và ví điện tử MoMo nhanh gọn, bảo mật.
              </p>
            </div>

            <div className="space-y-2.5 p-4 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3]/80">
              <div className="w-10 h-10 rounded-xl bg-[#0D2B2B] text-white flex items-center justify-center">
                <ShieldCheck size={20} />
              </div>
              <h3 className="font-bold text-stone-900 text-sm">Hướng dẫn viên đồng hành</h3>
              <p className="text-xs text-stone-600 leading-relaxed">
                Đội ngũ hướng dẫn viên chuyên nghiệp cùng trợ lý AI gợi ý lịch trình 24/7.
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* AI Assistant Callout Banner */}
      <section className="mx-auto max-w-7xl px-4 sm:px-6">
        <div className="relative rounded-3xl bg-gradient-to-r from-[#0D2B2B] via-[#123A3A] to-[#0D2B2B] text-white p-8 sm:p-12 overflow-hidden shadow-2xl border border-[#1f5252]">
          <div className="absolute right-0 top-0 w-96 h-96 bg-[#E2603F]/10 rounded-full blur-3xl" />

          <div className="relative max-w-2xl space-y-4">
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-md bg-[#D4A24C]/20 border border-[#D4A24C]/30 text-[#D4A24C] text-xs font-semibold">
              <Sparkles size={14} className="text-[#D4A24C]" />
              <span>Tư vấn lịch trình</span>
            </div>

            <h2 className="text-3xl sm:text-4xl font-extrabold tracking-tight">
              Chưa Biết Chọn Tour Nào?
              <br />
              <span className="text-[#D4A24C]">Nhờ Trợ Lý Du Lịch Gợi Ý Ngay</span>
            </h2>

            <p className="text-stone-300 text-sm sm:text-base leading-relaxed">
              Chỉ cần cho biết điểm đến, số ngày hoặc ngân sách dự kiến (ví dụ: &ldquo;Đi Đà Nẵng 3 ngày 2 đêm cho gia đình 4 người&rdquo;), hệ thống sẽ gợi ý các tour phù hợp nhất cho bạn.
            </p>

            <div className="pt-2">
              <Link
                href="/ai-assistant"
                className="inline-flex items-center gap-2 bg-[#E2603F] hover:bg-[#d55333] text-white font-semibold text-sm px-6 py-3.5 rounded-xl shadow-lg transition-all"
              >
                <span>Tư Vấn Chọn Tour</span>
                <ArrowRight size={16} />
              </Link>
            </div>
          </div>
        </div>
      </section>
    </div>
  );
}
