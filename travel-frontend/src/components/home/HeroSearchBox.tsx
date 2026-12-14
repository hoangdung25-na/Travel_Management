"use client";

import { useMemo, useState } from "react";
import { useRouter } from "next/navigation";
import { MapPin, Plane, Sparkles, Search, ChevronDown, ArrowRight } from "lucide-react";
import { DestinationVm } from "@/lib/types";

type SearchTab = "domestic" | "international" | "ai";

interface HeroSearchBoxProps {
  destinations: DestinationVm[];
}

export function isDomesticCountry(country?: string | null): boolean {
  if (!country) return true;
  const norm = country
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .trim();
  return norm.includes("viet nam") || norm.includes("vietnam") || norm === "vn";
}

export function HeroSearchBox({ destinations }: HeroSearchBoxProps) {
  const router = useRouter();
  const [activeTab, setActiveTab] = useState<SearchTab>("domestic");
  const [keyword, setKeyword] = useState("");
  const [selectedDestination, setSelectedDestination] = useState("");
  const [aiPrompt, setAiPrompt] = useState("");

  const filteredDestinations = useMemo(() => {
    const list = destinations.filter((d) =>
      activeTab === "domestic"
        ? isDomesticCountry(d.country)
        : !isDomesticCountry(d.country)
    );
    return list.length > 0 ? list : destinations;
  }, [destinations, activeTab]);

  function handleTabChange(next: SearchTab) {
    setActiveTab(next);
    setSelectedDestination("");
  }

  function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (activeTab === "ai") {
      const q = aiPrompt.trim();
      router.push(q ? `/ai-assistant?prompt=${encodeURIComponent(q)}` : "/ai-assistant");
      return;
    }

    const params = new URLSearchParams();
    if (keyword.trim()) params.set("keyword", keyword.trim());
    if (selectedDestination.trim()) params.set("destination", selectedDestination.trim());
    const qs = params.toString();
    router.push(qs ? `/tours?${qs}` : "/tours");
  }

  return (
    <div className="w-full max-w-4xl mx-auto rounded-2xl bg-white/98 backdrop-blur-md shadow-[0_24px_60px_-15px_rgba(13,43,43,0.45)] border border-white/80 text-stone-800 overflow-hidden">
      {/* Tabs Row */}
      <div className="flex items-center justify-between sm:justify-start gap-0.5 sm:gap-2 px-2.5 sm:px-6 pt-2.5 sm:pt-3 border-b border-stone-200/80 overflow-x-auto no-scrollbar">
        <button
          type="button"
          onClick={() => handleTabChange("domestic")}
          className={`flex items-center justify-center gap-1 sm:gap-2 px-2 sm:px-3 py-2.5 text-[11px] sm:text-sm font-bold whitespace-nowrap border-b-2 transition-colors cursor-pointer shrink-0 ${
            activeTab === "domestic"
              ? "border-[#E2603F] text-[#E2603F]"
              : "border-transparent text-stone-600 hover:text-[#0D2B2B]"
          }`}
        >
          <MapPin size={14} className={`sm:w-4 sm:h-4 ${activeTab === "domestic" ? "text-[#E2603F]" : "text-stone-400"}`} />
          <span>Tour trong nước</span>
        </button>

        <button
          type="button"
          onClick={() => handleTabChange("international")}
          className={`flex items-center justify-center gap-1 sm:gap-2 px-2 sm:px-3 py-2.5 text-[11px] sm:text-sm font-bold whitespace-nowrap border-b-2 transition-colors cursor-pointer shrink-0 ${
            activeTab === "international"
              ? "border-[#E2603F] text-[#E2603F]"
              : "border-transparent text-stone-600 hover:text-[#0D2B2B]"
          }`}
        >
          <Plane
            size={14}
            className={`sm:w-4 sm:h-4 ${activeTab === "international" ? "text-[#E2603F]" : "text-stone-400"}`}
          />
          <span>Tour nước ngoài</span>
        </button>

        <button
          type="button"
          onClick={() => handleTabChange("ai")}
          className={`flex items-center justify-center gap-1 sm:gap-2 px-2 sm:px-3 py-2.5 text-[11px] sm:text-sm font-bold whitespace-nowrap border-b-2 transition-colors cursor-pointer shrink-0 ${
            activeTab === "ai"
              ? "border-[#E2603F] text-[#E2603F]"
              : "border-transparent text-stone-600 hover:text-[#0D2B2B]"
          }`}
        >
          <Sparkles size={14} className={`sm:w-4 sm:h-4 ${activeTab === "ai" ? "text-[#E2603F]" : "text-[#D4A24C]"}`} />
          <span className="sm:hidden">Nhờ AI</span>
          <span className="hidden sm:inline">Nhờ AI chọn tour</span>
        </button>
      </div>

      {/* Form Row */}
      <form onSubmit={handleSubmit} className="p-4 sm:p-5">
        {activeTab === "ai" ? (
          <div className="flex flex-col sm:flex-row items-stretch sm:items-end gap-3">
            <div className="flex-1 text-left">
              <label className="block text-[11px] font-bold uppercase tracking-wider text-stone-500 mb-1.5">
                Nhu cầu chuyến đi của bạn
              </label>
              <input
                type="text"
                value={aiPrompt}
                onChange={(e) => setAiPrompt(e.target.value)}
                placeholder="VD: Gia đình 4 người đi Đà Nẵng 3 ngày 2 đêm ngân sách 15 triệu..."
                className="w-full h-11 rounded-xl border border-[#e7e0d3] bg-[#FBF8F2]/60 px-3.5 text-sm text-stone-800 placeholder:text-stone-400 focus:outline-none focus:border-[#E2603F] focus:bg-white transition-colors"
              />
            </div>

            <button
              type="submit"
              className="h-11 px-6 rounded-xl bg-[#E2603F] hover:bg-[#d55333] text-white font-display font-bold text-sm shadow-lg shadow-[#E2603F]/25 transition-all flex items-center justify-center gap-2 cursor-pointer shrink-0"
            >
              <Sparkles size={16} />
              <span>Hỏi Trợ Lý AI</span>
              <ArrowRight size={15} />
            </button>
          </div>
        ) : (
          <div className="grid grid-cols-1 sm:grid-cols-12 gap-3 items-end">
            {/* Keyword Input */}
            <div className="sm:col-span-5 text-left">
              <label className="block text-[11px] font-bold uppercase tracking-wider text-stone-500 mb-1.5">
                Từ khóa
              </label>
              <input
                type="text"
                value={keyword}
                onChange={(e) => setKeyword(e.target.value)}
                placeholder={
                  activeTab === "domestic"
                    ? "Đà Nẵng, Hạ Long, Phú Quốc..."
                    : "Tokyo, Seoul, Bangkok, Paris..."
                }
                className="w-full h-11 rounded-xl border border-[#e7e0d3] bg-white px-3.5 text-sm text-stone-800 placeholder:text-stone-400 focus:outline-none focus:border-[#E2603F] transition-colors"
              />
            </div>

            {/* Destination Dropdown */}
            <div className="sm:col-span-4 text-left">
              <label className="block text-[11px] font-bold uppercase tracking-wider text-stone-500 mb-1.5">
                Điểm đến
              </label>
              <div className="relative">
                <select
                  value={selectedDestination}
                  onChange={(e) => setSelectedDestination(e.target.value)}
                  className="w-full h-11 appearance-none rounded-xl border border-[#e7e0d3] bg-white pl-3.5 pr-9 text-sm font-medium text-stone-800 focus:outline-none focus:border-[#E2603F] transition-colors cursor-pointer"
                >
                  <option value="">
                    {activeTab === "domestic"
                      ? "Tất cả điểm trong nước"
                      : "Tất cả điểm nước ngoài"}
                  </option>
                  {filteredDestinations.map((dest) => (
                    <option key={dest.id} value={dest.city}>
                      {dest.city}
                      {dest.tourCount ? ` (${dest.tourCount} tour)` : ""}
                    </option>
                  ))}
                </select>
                <ChevronDown
                  size={16}
                  className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-stone-400"
                />
              </div>
            </div>

            {/* Submit Button */}
            <div className="sm:col-span-3">
              <button
                type="submit"
                className="w-full h-11 px-5 rounded-xl bg-[#E2603F] hover:bg-[#d55333] text-white font-display font-bold text-sm shadow-lg shadow-[#E2603F]/25 transition-all flex items-center justify-center gap-2 cursor-pointer"
              >
                <Search size={16} />
                <span>Tìm kiếm</span>
              </button>
            </div>
          </div>
        )}
      </form>
    </div>
  );
}
