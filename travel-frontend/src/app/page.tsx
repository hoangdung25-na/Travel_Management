"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import {
  Sparkles,
  ArrowRight,
  ShieldCheck,
  Zap,
  CreditCard,
  Compass,
} from "lucide-react";
import { tourService } from "@/lib/services/tour-service";
import { DestinationVm } from "@/lib/types";
import { HeroCarousel } from "@/components/home/HeroCarousel";
import { QuickCategoryStrip } from "@/components/home/QuickCategoryStrip";
import { FeaturedToursSection } from "@/components/home/FeaturedToursSection";
import { TrendingDestinationsBento } from "@/components/home/TrendingDestinationsBento";

export default function HomePage() {
  const [destinations, setDestinations] = useState<DestinationVm[]>([]);

  useEffect(() => {
    tourService
      .listDestinations()
      .then((res) => setDestinations(res ?? []))
      .catch(() => setDestinations([]));
  }, []);

  return (
    <div className="pb-16 space-y-12 sm:space-y-16">
      {/* 1. Full-Bleed Hero Carousel + Integrated Floating Search Box */}
      <div>
        <HeroCarousel destinations={destinations} />
        {/* 2. Quick-Category Discovery Strip */}
        <QuickCategoryStrip />
      </div>

      {/* 3. Featured Tours (4-Column Grid + Scope Tabs + Destination Pills) */}
      <FeaturedToursSection destinations={destinations} />

      {/* 4. Trending Destinations Bento Grid */}
      <TrendingDestinationsBento destinations={destinations} />

      {/* 5. Why Choose Us Strip */}
      <section className="mx-auto max-w-7xl px-4 sm:px-6">
        <div className="rounded-3xl bg-white border border-[#e7e0d3] p-6 sm:p-10 shadow-sm">
          <div className="mb-8 text-center max-w-2xl mx-auto">
            <span className="text-xs uppercase tracking-widest text-[#E2603F] font-bold block mb-1">
              Trải Nghiệm Tin Cậy
            </span>
            <h2 className="font-display text-2xl sm:text-3xl font-extrabold text-[#0D2B2B] tracking-tight">
              Vì Sao Chọn TravelPlatform?
            </h2>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
            <div className="space-y-2.5 p-5 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3]/80 hover:border-[#E2603F]/40 transition-colors">
              <div className="w-11 h-11 rounded-xl bg-[#0D2B2B] text-[#D4A24C] flex items-center justify-center">
                <Compass size={22} />
              </div>
              <h3 className="font-display font-bold text-[#0D2B2B] text-base">
                Lịch trình rõ ràng
              </h3>
              <p className="text-xs sm:text-sm text-stone-600 leading-relaxed">
                Thông tin chi tiết từng ngày, giá vé người lớn/trẻ em và số chỗ còn trống minh bạch.
              </p>
            </div>

            <div className="space-y-2.5 p-5 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3]/80 hover:border-[#E2603F]/40 transition-colors">
              <div className="w-11 h-11 rounded-xl bg-[#E2603F]/10 text-[#E2603F] flex items-center justify-center">
                <Zap size={22} />
              </div>
              <h3 className="font-display font-bold text-[#0D2B2B] text-base">
                Đặt chỗ tức thì
              </h3>
              <p className="text-xs sm:text-sm text-stone-600 leading-relaxed">
                Chọn ngày khởi hành, giữ chỗ nhanh chóng và theo dõi trạng thái đơn đặt tour trực tuyến.
              </p>
            </div>

            <div className="space-y-2.5 p-5 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3]/80 hover:border-[#E2603F]/40 transition-colors">
              <div className="w-11 h-11 rounded-xl bg-[#D4A24C]/15 text-[#D4A24C] flex items-center justify-center">
                <CreditCard size={22} />
              </div>
              <h3 className="font-display font-bold text-[#0D2B2B] text-base">
                Thanh toán an toàn
              </h3>
              <p className="text-xs sm:text-sm text-stone-600 leading-relaxed">
                Tích hợp thanh toán trực tuyến qua VNPAY và ví điện tử MoMo nhanh gọn, bảo mật.
              </p>
            </div>

            <div className="space-y-2.5 p-5 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3]/80 hover:border-[#E2603F]/40 transition-colors">
              <div className="w-11 h-11 rounded-xl bg-[#0D2B2B] text-white flex items-center justify-center">
                <ShieldCheck size={22} />
              </div>
              <h3 className="font-display font-bold text-[#0D2B2B] text-base">
                Hướng dẫn viên đồng hành
              </h3>
              <p className="text-xs sm:text-sm text-stone-600 leading-relaxed">
                Đội ngũ hướng dẫn viên chuyên nghiệp cùng trợ lý AI gợi ý lịch trình 24/7.
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* 6. AI Assistant Callout Banner */}
      <section className="mx-auto max-w-7xl px-4 sm:px-6">
        <div className="relative rounded-3xl bg-gradient-to-r from-[#0D2B2B] via-[#123A3A] to-[#0D2B2B] text-white p-7 sm:p-12 overflow-hidden shadow-2xl border border-[#1f5252]">
          <div className="absolute right-0 top-0 w-96 h-96 bg-[#E2603F]/15 rounded-full blur-3xl pointer-events-none" />

          <div className="relative max-w-2xl space-y-4">
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-[#D4A24C]/20 border border-[#D4A24C]/35 text-[#D4A24C] text-xs font-bold">
              <Sparkles size={14} className="text-[#D4A24C]" />
              <span>Tư vấn lịch trình AI 24/7</span>
            </div>

            <h2 className="font-display text-2xl sm:text-4xl font-extrabold tracking-tight leading-tight">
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
                className="inline-flex items-center gap-2 bg-[#E2603F] hover:bg-[#d55333] text-white font-display font-bold text-sm px-6 py-3.5 rounded-xl shadow-lg shadow-[#E2603F]/30 transition-all"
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
