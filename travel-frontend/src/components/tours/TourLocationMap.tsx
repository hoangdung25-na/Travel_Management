"use client";

import { useState } from "react";
import { MapPin, Building2, Bus, ExternalLink, Navigation } from "lucide-react";

interface TourLocationMapProps {
  title: string;
  destinationQuery?: string;
  hotelName?: string;
  pickupLocation?: string;
  dropoffLocation?: string;
  defaultTab?: "destination" | "hotel" | "pickup";
}

export function TourLocationMap({
  title,
  destinationQuery,
  hotelName,
  pickupLocation,
  dropoffLocation,
  defaultTab = "destination",
}: TourLocationMapProps) {
  const [activeTab, setActiveTab] = useState<"destination" | "hotel" | "pickup">(defaultTab);

  // Clean location string for Google Maps search query
  function buildCleanMapQuery(raw?: string, fallback?: string): string {
    const base = (raw || fallback || title || "Việt Nam")
      .replace(/\(\d{1,2}:\d{2}\)/g, "")
      .replace(/hoặc.*$/i, "")
      .replace(/\/.*$/, "")
      .trim();
    return base.length > 2 ? base : title || "Việt Nam";
  }

  const destMapQuery = buildCleanMapQuery(destinationQuery, title);
  const hotelMapQuery = buildCleanMapQuery(hotelName, destMapQuery);
  const pickupMapQuery = buildCleanMapQuery(pickupLocation, destMapQuery);

  const currentQuery =
    activeTab === "hotel"
      ? hotelMapQuery
      : activeTab === "pickup"
      ? pickupMapQuery
      : destMapQuery;

  const embedUrl = `https://maps.google.com/maps?q=${encodeURIComponent(
    currentQuery
  )}&t=&z=14&ie=UTF8&iwloc=&output=embed`;

  const directionsUrl = `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(
    currentQuery
  )}`;

  return (
    <div className="bg-white rounded-3xl border border-[#e7e0d3] shadow-sm overflow-hidden">
      {/* Header & Interactive Tabs */}
      <div className="p-5 sm:p-6 border-b border-[#f5f0e6] flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="space-y-1">
          <div className="flex items-center gap-2">
            <Navigation size={18} className="text-[#E2603F]" />
            <h3 className="text-lg font-bold text-stone-900">
              Bản Đồ Vị Trí & Điểm Đón / Khách Sạn
            </h3>
          </div>
          <p className="text-xs text-stone-500">
            Bấm chọn từng mục bên dưới để xem vị trí trực tiếp trên bản đồ
          </p>
        </div>

        <a
          href={directionsUrl}
          target="_blank"
          rel="noopener noreferrer"
          className="inline-flex items-center gap-1.5 text-xs font-bold text-[#0D2B2B] bg-[#FBF8F2] hover:bg-[#f2eadb] border border-[#e7e0d3] px-3.5 py-2 rounded-xl transition-colors shrink-0"
        >
          <span>Mở chỉ đường Google Maps</span>
          <ExternalLink size={13} className="text-[#E2603F]" />
        </a>
      </div>

      {/* Tab Selector */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5 p-4 bg-[#FBF8F2] border-b border-[#e7e0d3]">
        <button
          type="button"
          onClick={() => setActiveTab("destination")}
          className={`text-left p-3 rounded-2xl border transition-all flex items-start gap-2.5 ${
            activeTab === "destination"
              ? "bg-white border-[#E2603F] shadow-sm"
              : "bg-white/60 border-[#e7e0d3] hover:bg-white"
          }`}
        >
          <MapPin
            size={16}
            className={`shrink-0 mt-0.5 ${
              activeTab === "destination" ? "text-[#E2603F]" : "text-stone-400"
            }`}
          />
          <div className="min-w-0">
            <p className="text-[11px] font-bold uppercase tracking-wider text-stone-500">
              Điểm đến chính
            </p>
            <p className="text-xs font-semibold text-stone-800 truncate">
              {destinationQuery || title}
            </p>
          </div>
        </button>

        <button
          type="button"
          onClick={() => setActiveTab("hotel")}
          className={`text-left p-3 rounded-2xl border transition-all flex items-start gap-2.5 ${
            activeTab === "hotel"
              ? "bg-white border-[#E2603F] shadow-sm"
              : "bg-white/60 border-[#e7e0d3] hover:bg-white"
          }`}
        >
          <Building2
            size={16}
            className={`shrink-0 mt-0.5 ${
              activeTab === "hotel" ? "text-[#E2603F]" : "text-stone-400"
            }`}
          />
          <div className="min-w-0">
            <p className="text-[11px] font-bold uppercase tracking-wider text-stone-500">
              Khách sạn lưu trú
            </p>
            <p className="text-xs font-semibold text-stone-800 truncate">
              {hotelName || "Khách sạn 4 Sao Trung Tâm"}
            </p>
          </div>
        </button>

        <button
          type="button"
          onClick={() => setActiveTab("pickup")}
          className={`text-left p-3 rounded-2xl border transition-all flex items-start gap-2.5 ${
            activeTab === "pickup"
              ? "bg-white border-[#E2603F] shadow-sm"
              : "bg-white/60 border-[#e7e0d3] hover:bg-white"
          }`}
        >
          <Bus
            size={16}
            className={`shrink-0 mt-0.5 ${
              activeTab === "pickup" ? "text-[#E2603F]" : "text-stone-400"
            }`}
          />
          <div className="min-w-0">
            <p className="text-[11px] font-bold uppercase tracking-wider text-stone-500">
              Điểm đón & trả khách
            </p>
            <p className="text-xs font-semibold text-stone-800 truncate">
              {pickupLocation || "Sân bay / Trung tâm Thành phố"}
            </p>
          </div>
        </button>
      </div>

      {/* Embedded Map Iframe */}
      <div className="relative w-full h-80 sm:h-96 bg-stone-100">
        <iframe
          key={currentQuery}
          title={`Bản đồ ${currentQuery}`}
          src={embedUrl}
          className="w-full h-full border-0"
          loading="lazy"
          referrerPolicy="no-referrer-when-downgrade"
          allowFullScreen
        />
      </div>

      {/* Footer Address Bar */}
      <div className="px-5 py-3 bg-[#0D2B2B] text-white text-xs flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <span className="inline-block w-2 h-2 rounded-full bg-[#D4A24C] animate-pulse" />
          <span className="text-stone-300">Đang hiển thị trên bản đồ:</span>
          <strong className="text-[#D4A24C]">{currentQuery}</strong>
        </div>
        {dropoffLocation && (
          <span className="text-stone-300 text-[11px]">
            Điểm trả khách: <strong className="text-white">{dropoffLocation}</strong>
          </span>
        )}
      </div>
    </div>
  );
}
