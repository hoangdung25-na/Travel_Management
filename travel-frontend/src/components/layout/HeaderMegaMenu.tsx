"use client";

import Link from "next/link";
import { useEffect, useRef } from "react";
import { MapPin, Star, ArrowRight } from "lucide-react";
import { MEGA_MENUS, MegaMenuKey } from "./header-menu-data";

interface HeaderMegaMenuProps {
  activeMenu: MegaMenuKey | null;
  onClose: () => void;
  onMouseEnter: () => void;
  onMouseLeave: () => void;
}

/**
 * Mega Menu 4 cột cho Tour trong nước (Miền Bắc / Miền Trung / Miền Nam & Tây Nguyên / Theo chủ đề)
 * và Tour nước ngoài (Châu Á / Châu Âu / Châu Mỹ - Úc - Phi / Khám phá nhanh),
 * sử dụng bảng màu gốc của hệ thống (#0D2B2B, #E2603F, #D4A24C, #FBF8F2, #e7e0d3).
 */
export function HeaderMegaMenu({
  activeMenu,
  onClose,
  onMouseEnter,
  onMouseLeave,
}: HeaderMegaMenuProps) {
  const panelRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!activeMenu) return;

    function handleKeyDown(e: KeyboardEvent) {
      if (e.key === "Escape") onClose();
    }

    function handleClickOutside(e: MouseEvent) {
      const target = e.target as HTMLElement | null;
      if (target?.closest("[data-mega-trigger]")) return;
      if (panelRef.current && !panelRef.current.contains(target)) {
        onClose();
      }
    }

    document.addEventListener("keydown", handleKeyDown);
    document.addEventListener("mousedown", handleClickOutside);
    return () => {
      document.removeEventListener("keydown", handleKeyDown);
      document.removeEventListener("mousedown", handleClickOutside);
    };
  }, [activeMenu, onClose]);

  if (!activeMenu) return null;

  const config = MEGA_MENUS[activeMenu];

  return (
    <div
      ref={panelRef}
      role="menu"
      aria-label={config.label}
      onMouseEnter={onMouseEnter}
      onMouseLeave={onMouseLeave}
      className="absolute left-0 right-0 top-full pt-2 z-50"
    >
      <div className="mx-auto max-w-5xl rounded-2xl bg-white text-[#1c1917] border border-[#e7e0d3] shadow-[0_24px_48px_-12px_rgba(13,43,43,0.24)] overflow-hidden">
        <div className="grid grid-cols-1 md:grid-cols-4">
          {/* 3 cột vùng miền / châu lục */}
          <div className="md:col-span-3 p-6 grid grid-cols-1 sm:grid-cols-3 gap-6">
            {config.columns.map((col) => (
              <div key={col.title} className="space-y-3">
                <div className="flex items-start gap-1.5 pb-2.5 border-b border-[#f5f0e6]">
                  <MapPin size={15} className="text-[#E2603F] shrink-0 mt-0.5" />
                  <span className="text-xs font-bold uppercase tracking-wide text-[#0D2B2B] leading-snug">
                    {col.title}
                  </span>
                </div>

                <ul className="space-y-1">
                  {col.items.map((item) => (
                    <li key={item.label}>
                      <Link
                        href={item.href}
                        onClick={onClose}
                        className="block rounded-lg px-2.5 py-1.5 text-sm text-[#1c1917] hover:bg-[#FBF8F2] hover:text-[#E2603F] font-medium transition-colors"
                      >
                        {item.label}
                      </Link>
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </div>

          {/* Cột phải nổi bật: Theo chủ đề / Khám phá nhanh */}
          <div className="bg-[#FBF8F2] border-t md:border-t-0 md:border-l border-[#e7e0d3] p-6 flex flex-col justify-between gap-5">
            <div className="space-y-3">
              <div className="flex items-center gap-1.5 pb-2.5 border-b border-[#e7e0d3]">
                <Star size={15} className="text-[#D4A24C] shrink-0" />
                <span className="text-xs font-bold uppercase tracking-wide text-[#E2603F]">
                  {config.highlight.title}
                </span>
              </div>

              <ul className="space-y-1.5">
                {config.highlight.items.map((item) => (
                  <li key={item.label}>
                    <Link
                      href={item.href}
                      onClick={onClose}
                      className="flex items-center justify-between gap-2 rounded-lg px-2.5 py-2 text-sm font-medium text-[#0D2B2B] hover:bg-white hover:text-[#E2603F] transition-colors"
                    >
                      <span>{item.label}</span>
                      {item.badge && (
                        <span className="text-[10px] font-bold px-2 py-0.5 rounded-md bg-[#E2603F]/10 text-[#E2603F] shrink-0">
                          {item.badge}
                        </span>
                      )}
                    </Link>
                  </li>
                ))}
              </ul>
            </div>

            <div className="rounded-xl bg-[#0D2B2B] text-white p-4 space-y-2">
              <p className="text-xs font-bold text-[#D4A24C]">
                {config.highlight.footerTitle}
              </p>
              <p className="text-[11px] text-stone-300 leading-relaxed">
                {config.highlight.footerDesc}
              </p>
              <Link
                href="/tours"
                onClick={onClose}
                className="inline-flex items-center gap-1 text-xs font-semibold text-[#E2603F] hover:text-[#D4A24C] transition-colors pt-0.5"
              >
                <span>Xem tất cả tour</span>
                <ArrowRight size={13} />
              </Link>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
