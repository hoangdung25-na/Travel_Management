"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import Link from "next/link";
import { ChevronLeft, ChevronRight, Star } from "lucide-react";
import { DestinationVm } from "@/lib/types";
import { HeroSearchBox } from "./HeroSearchBox";

interface HeroSlide {
  id: string;
  eyebrow: string;
  title: string;
  subtitle: string;
  imageUrl: string;
  ctaHref: string;
  ctaLabel: string;
  matchCity: string;
}

const DEFAULT_SLIDES: HeroSlide[] = [
  {
    id: "halong",
    eyebrow: "Di sản thiên nhiên thế giới",
    title: "Vịnh Hạ Long",
    subtitle: "Du thuyền giữa hàng nghìn đảo đá vôi trên vịnh biển nổi tiếng nhất Việt Nam",
    imageUrl:
      "https://images.unsplash.com/photo-1528127269322-539801943592?auto=format&fit=crop&w=1920&q=85",
    ctaHref: "/tours?destination=H%E1%BA%A1%20Long",
    ctaLabel: "Xem Tour Ngay",
    matchCity: "Hạ Long",
  },
  {
    id: "danang",
    eyebrow: "Thành phố đáng sống nhất Việt Nam",
    title: "Đà Nẵng – Hội An",
    subtitle: "Hành trình biển xanh Mỹ Khê, Cầu Vàng Bà Nà Hills và phố cổ đèn lồng rực rỡ",
    imageUrl:
      "https://images.unsplash.com/photo-1559592413-7cec4d0cae2b?auto=format&fit=crop&w=1920&q=85",
    ctaHref: "/tours?destination=%C4%90%C3%A0%20N%E1%BA%B5ng",
    ctaLabel: "Xem Tour Ngay",
    matchCity: "Đà Nẵng",
  },
  {
    id: "phuquoc",
    eyebrow: "Thiên đường nghỉ dưỡng đảo ngọc",
    title: "Đảo Ngọc Phú Quốc",
    subtitle: "Tận hưởng hoàng hôn bãi biển cát trắng, cáp treo Hòn Thơm và ẩm thực hải sản tươi ngon",
    imageUrl:
      "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?auto=format&fit=crop&w=1920&q=85",
    ctaHref: "/tours?destination=Ph%C3%BA%20Qu%E1%BB%91c",
    ctaLabel: "Xem Tour Ngay",
    matchCity: "Phú Quốc",
  },
  {
    id: "japan",
    eyebrow: "Hành trình quốc tế đặc sắc",
    title: "Khám Phá Châu Á",
    subtitle: "Bay thẳng cùng các hãng hàng không hàng đầu, lịch trình trọn gói chuẩn mực",
    imageUrl:
      "https://images.unsplash.com/photo-1493976040374-85c8e12f0c0e?auto=format&fit=crop&w=1920&q=85",
    ctaHref: "/tours",
    ctaLabel: "Khám Phá Ngay",
    matchCity: "Tokyo",
  },
];

interface HeroCarouselProps {
  destinations: DestinationVm[];
}

export function HeroCarousel({ destinations }: HeroCarouselProps) {
  const [currentIndex, setCurrentIndex] = useState(0);
  const [isPaused, setIsPaused] = useState(false);
  const touchStartXRef = useRef<number | null>(null);

  const slides = useMemo(() => {
    return DEFAULT_SLIDES.map((slide) => {
      const matched = destinations.find(
        (d) => d.city.toLowerCase() === slide.matchCity.toLowerCase()
      );
      const count = matched?.tourCount;
      return {
        ...slide,
        eyebrowText:
          count && count > 0
            ? `${slide.eyebrow} · ${count} tour đang mở bán`
            : slide.eyebrow,
      };
    });
  }, [destinations]);

  useEffect(() => {
    if (isPaused) return;
    const timer = setInterval(() => {
      setCurrentIndex((prev) => (prev + 1) % slides.length);
    }, 6000);
    return () => clearInterval(timer);
  }, [isPaused, slides.length]);

  function handlePrev() {
    setCurrentIndex((prev) => (prev - 1 + slides.length) % slides.length);
  }

  function handleNext() {
    setCurrentIndex((prev) => (prev + 1) % slides.length);
  }

  function handleTouchStart(e: React.TouchEvent) {
    touchStartXRef.current = e.touches[0]?.clientX ?? null;
  }

  function handleTouchEnd(e: React.TouchEvent) {
    if (touchStartXRef.current === null) return;
    const endX = e.changedTouches[0]?.clientX ?? touchStartXRef.current;
    const delta = endX - touchStartXRef.current;
    touchStartXRef.current = null;
    if (Math.abs(delta) > 48) {
      if (delta < 0) handleNext();
      else handlePrev();
    }
  }

  const activeSlide = slides[currentIndex];

  return (
    <section
      onMouseEnter={() => setIsPaused(true)}
      onMouseLeave={() => setIsPaused(false)}
      onTouchStart={handleTouchStart}
      onTouchEnd={handleTouchEnd}
      className="relative w-full overflow-hidden bg-[#0D2B2B] text-white"
    >
      {/* Background Images with Smooth Crossfade */}
      {slides.map((slide, idx) => (
        <div
          key={slide.id}
          aria-hidden={idx !== currentIndex}
          className={`absolute inset-0 transition-opacity duration-700 ease-in-out ${
            idx === currentIndex ? "opacity-100" : "opacity-0 pointer-events-none"
          }`}
        >
          <img
            src={slide.imageUrl}
            alt={slide.title}
            className="h-full w-full object-cover object-center scale-[1.01]"
          />
          <div className="absolute inset-0 bg-gradient-to-b from-[#0D2B2B]/55 via-[#0D2B2B]/40 to-[#0D2B2B]/80" />
        </div>
      ))}

      {/* Left / Right Carousel Arrows (Tablet & Desktop) */}
      <button
        type="button"
        onClick={handlePrev}
        aria-label="Slide trước"
        className="hidden md:flex absolute left-4 lg:left-7 top-[42%] -translate-y-1/2 z-20 w-11 h-11 rounded-full bg-black/35 hover:bg-black/55 border border-white/25 backdrop-blur-md text-white items-center justify-center transition-all cursor-pointer"
      >
        <ChevronLeft size={22} />
      </button>

      <button
        type="button"
        onClick={handleNext}
        aria-label="Slide tiếp theo"
        className="hidden md:flex absolute right-4 lg:right-7 top-[42%] -translate-y-1/2 z-20 w-11 h-11 rounded-full bg-black/35 hover:bg-black/55 border border-white/25 backdrop-blur-md text-white items-center justify-center transition-all cursor-pointer"
      >
        <ChevronRight size={22} />
      </button>

      {/* Main Centered Content + Integrated Floating Search Widget */}
      <div className="relative z-10 mx-auto max-w-7xl px-4 sm:px-6 pt-12 pb-8 sm:pt-16 sm:pb-10 lg:pt-20 lg:pb-12 flex flex-col items-center text-center min-h-[540px] sm:min-h-[600px] lg:min-h-[640px] justify-between gap-8">
        {/* Hero Copy */}
        <div className="max-w-3xl mx-auto flex flex-col items-center space-y-4 sm:space-y-5 mt-2 sm:mt-4">
          <div className="inline-flex items-center gap-2 px-4 py-1.5 rounded-full bg-black/35 border border-white/25 backdrop-blur-md text-xs sm:text-sm font-semibold text-white shadow-sm">
            <Star size={14} className="fill-[#FACC15] text-[#FACC15] shrink-0" />
            <span>{activeSlide.eyebrowText}</span>
          </div>

          <h1 className="font-display text-3xl sm:text-5xl lg:text-6xl font-extrabold tracking-tight leading-[1.12] text-white drop-shadow-[0_4px_16px_rgba(0,0,0,0.45)]">
            {activeSlide.title}
          </h1>

          <p className="text-sm sm:text-base lg:text-lg text-white/90 max-w-2xl leading-relaxed drop-shadow-[0_2px_8px_rgba(0,0,0,0.4)]">
            {activeSlide.subtitle}
          </p>

          <div className="pt-1">
            <Link
              href={activeSlide.ctaHref}
              className="inline-flex items-center gap-2 rounded-full bg-[#FACC15] hover:bg-[#EAB308] text-[#0D2B2B] font-display font-bold text-sm sm:text-base px-7 py-3.5 shadow-[0_12px_28px_-6px_rgba(250,204,21,0.55)] hover:-translate-y-0.5 transition-all"
            >
              <span>{activeSlide.ctaLabel}</span>
              <ChevronRight size={18} />
            </Link>
          </div>
        </div>

        {/* Floating Search Widget + Pagination Dots */}
        <div className="w-full space-y-5">
          <HeroSearchBox destinations={destinations} />

          {/* Pagination Dots */}
          <div className="flex items-center justify-center gap-2" role="tablist" aria-label="Chọn slide banner">
            {slides.map((slide, idx) => {
              const isActive = idx === currentIndex;
              return (
                <button
                  key={slide.id}
                  type="button"
                  role="tab"
                  aria-selected={isActive}
                  aria-label={`Chuyển đến slide ${slide.title}`}
                  onClick={() => setCurrentIndex(idx)}
                  className={`h-2 rounded-full transition-all duration-300 cursor-pointer ${
                    isActive ? "w-7 bg-white shadow" : "w-2 bg-white/50 hover:bg-white/80"
                  }`}
                />
              );
            })}
          </div>
        </div>
      </div>
    </section>
  );
}
