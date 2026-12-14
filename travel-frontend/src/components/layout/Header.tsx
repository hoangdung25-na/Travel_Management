"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import {
  Compass,
  Menu,
  X,
  User,
  LogOut,
  LayoutDashboard,
  ShoppingCart,
  Sparkles,
  ShieldCheck,
  ChevronDown,
  PhoneCall,
  CreditCard,
} from "lucide-react";
import { useAuth } from "@/lib/auth-context";
import { bookingService } from "@/lib/services/booking-service";
import { HeaderMegaMenu } from "./HeaderMegaMenu";
import { MEGA_MENUS, MegaMenuKey } from "./header-menu-data";

export function Header() {
  const pathname = usePathname();
  const { isAuthenticated, user, roles, logout, isLoading } = useAuth();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [mobileExpanded, setMobileExpanded] = useState<MegaMenuKey | null>(null);
  const [activeMenu, setActiveMenu] = useState<MegaMenuKey | null>(null);
  const [bookingCount, setBookingCount] = useState<number>(0);
  const hoverTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const isAdmin = isAuthenticated && roles.includes("ROLE_ADMIN");
  const isGuide = isAuthenticated && roles.includes("ROLE_GUIDE");

  useEffect(() => {
    if (!isAuthenticated) return;
    let active = true;

    const fetchBookingCount = () => {
      bookingService
        .getMyBookings(0, 1)
        .then((res) => {
          if (active) setBookingCount(res?.totalElements ?? 0);
        })
        .catch(() => {
          if (active) setBookingCount(0);
        });
    };

    fetchBookingCount();
    window.addEventListener("tm:bookings-changed", fetchBookingCount);

    return () => {
      active = false;
      window.removeEventListener("tm:bookings-changed", fetchBookingCount);
    };
  }, [isAuthenticated]);

  // Lock body scroll and listen for Escape when mobile drawer is open
  useEffect(() => {
    if (!mobileOpen) return;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";

    function onKeyDown(e: KeyboardEvent) {
      if (e.key === "Escape") setMobileOpen(false);
    }

    document.addEventListener("keydown", onKeyDown);
    return () => {
      document.body.style.overflow = prevOverflow;
      document.removeEventListener("keydown", onKeyDown);
    };
  }, [mobileOpen]);

  const displayedBookingCount = isAuthenticated ? bookingCount : 0;

  function openMenu(key: MegaMenuKey) {
    if (hoverTimerRef.current) clearTimeout(hoverTimerRef.current);
    setActiveMenu(key);
  }

  function keepMenuOpen() {
    if (hoverTimerRef.current) clearTimeout(hoverTimerRef.current);
  }

  function closeMenuWithDelay() {
    if (hoverTimerRef.current) clearTimeout(hoverTimerRef.current);
    hoverTimerRef.current = setTimeout(() => {
      setActiveMenu(null);
    }, 150);
  }

  function toggleMenu(key: MegaMenuKey) {
    if (hoverTimerRef.current) clearTimeout(hoverTimerRef.current);
    setActiveMenu((prev) => (prev === key ? null : key));
  }

  const isHomeActive = pathname === "/";
  const isToursActive = pathname?.startsWith("/tours");
  const isAiActive = pathname?.startsWith("/ai-assistant");
  const isBookingsActive = pathname?.startsWith("/account/bookings");

  return (
    <>
      {/* Top Utility Bar (Non-sticky, scrolls away smoothly) */}
      <div className="bg-[#071919] text-stone-300 border-b border-[#123A3A] text-[11px] sm:text-xs">
        <div className="mx-auto max-w-7xl px-4 sm:px-6 h-8 flex items-center justify-between gap-4">
          <div className="flex items-center gap-2 truncate">
            <PhoneCall size={12} className="text-[#E2603F] shrink-0" />
            <span className="truncate">
              Hotline hỗ trợ 24/7:{" "}
              <strong className="text-white font-semibold">1900 6868</strong>
              <span className="hidden sm:inline text-stone-400">
                {" "}
                · Đặt tour trực tuyến nhanh chóng, lịch trình minh bạch
              </span>
            </span>
          </div>

          <div className="hidden md:flex items-center gap-4 shrink-0 text-stone-300">
            <span className="inline-flex items-center gap-1.5">
              <CreditCard size={12} className="text-[#D4A24C]" />
              <span>VNPAY &amp; MoMo</span>
            </span>
            <Link
              href="/ai-assistant"
              className="inline-flex items-center gap-1 text-[#D4A24C] hover:text-white transition-colors font-semibold"
            >
              <Sparkles size={12} />
              <span>Trợ lý AI 24/7</span>
            </Link>
          </div>
        </div>
      </div>

      {/* Main Sticky Navigation Bar */}
      <header className="sticky top-0 z-40 bg-[#0D2B2B]/95 backdrop-blur-md text-stone-100 border-b border-[#123A3A] shadow-xl">
        <div className="relative mx-auto max-w-7xl px-4 sm:px-6">
          <div className="flex h-16 items-center justify-between gap-4">
            {/* Brand Logo */}
            <Link
              href="/"
              onClick={() => setActiveMenu(null)}
              className="flex items-center gap-2.5 font-bold text-xl tracking-tight text-white group shrink-0"
            >
              <div className="w-10 h-10 rounded-xl bg-gradient-to-tr from-[#E2603F] to-[#D4A24C] flex items-center justify-center shadow-lg shadow-[#E2603F]/20 group-hover:scale-105 transition-transform">
                <Compass size={24} className="text-white" />
              </div>
              <div className="flex flex-col">
                <span className="font-display leading-none text-lg bg-gradient-to-r from-white via-amber-100 to-[#D4A24C] bg-clip-text text-transparent font-extrabold">
                  TravelPlatform
                </span>
                <span className="text-[10px] text-[#D4A24C] font-semibold tracking-wider uppercase mt-0.5">
                  Du Lịch Việt Nam
                </span>
              </div>
            </Link>

            {/* Center Navigation Links (Desktop) */}
            < nav className="hidden lg:flex items-center gap-6 text-sm font-semibold">
              <Link
                href="/"
                onClick={() => setActiveMenu(null)}
                className={`transition-colors py-2 ${isHomeActive
                  ? "text-[#D4A24C]"
                  : "text-stone-200 hover:text-[#D4A24C]"
                  }`}
              >
                Trang chủ
              </Link>

              {/* Mega Menu Trigger: Tour trong nước */}
              < div
                onMouseEnter={() => openMenu("domestic")}
                onMouseLeave={closeMenuWithDelay}
                className="py-2"
              >
                <button
                  type="button"
                  data-mega-trigger
                  aria-expanded={activeMenu === "domestic"}
                  onClick={() => toggleMenu("domestic")}
                  className={`flex items-center gap-1 transition-colors cursor-pointer ${activeMenu === "domestic" || isToursActive
                    ? "text-[#D4A24C]"
                    : "text-stone-200 hover:text-[#D4A24C]"
                    }`}
                >
                  <span>Tour trong nước</span>
                  <ChevronDown
                    size={15}
                    className={`transition-transform duration-200 ${activeMenu === "domestic" ? "rotate-180" : ""
                      }`}
                  />
                </button>
              </div>

              {/* Mega Menu Trigger: Tour nước ngoài */}
              <div
                onMouseEnter={() => openMenu("international")}
                onMouseLeave={closeMenuWithDelay}
                className="py-2"
              >
                <button
                  type="button"
                  data-mega-trigger
                  aria-expanded={activeMenu === "international"}
                  onClick={() => toggleMenu("international")}
                  className={`flex items-center gap-1 transition-colors cursor-pointer ${activeMenu === "international"
                    ? "text-[#D4A24C]"
                    : "text-stone-200 hover:text-[#D4A24C]"
                    }`}
                >
                  <span>Tour nước ngoài</span>
                  <ChevronDown
                    size={15}
                    className={`transition-transform duration-200 ${activeMenu === "international" ? "rotate-180" : ""
                      }`}
                  />
                </button>
              </div>

              <Link
                href="/ai-assistant"
                onClick={() => setActiveMenu(null)}
                className={`transition-colors flex items-center gap-1.5 py-2 ${isAiActive
                    ? "text-[#E2603F]"
                    : "text-[#D4A24C] hover:text-[#E2603F]"
                  }`}
              >
                <Sparkles size={15} className="text-[#D4A24C]" />
                <span>Tư vấn lịch trình</span>
              </Link>

              {isAdmin && (
                <Link
                  href="/admin"
                  prefetch={false}
                  onClick={() => setActiveMenu(null)}
                  className={`transition-colors flex items-center gap-1.5 py-2 ${pathname?.startsWith("/admin")
                    ? "text-[#E2603F]"
                    : "text-[#D4A24C] hover:text-[#E2603F]"
                    }`}
                >
                  <LayoutDashboard size={15} />
                  <span>Quản trị</span>
                </Link>
              )}

              {isGuide && (
                <Link
                  href="/guide"
                  prefetch={false}
                  onClick={() => setActiveMenu(null)}
                  className={`transition-colors flex items-center gap-1.5 py-2 ${pathname?.startsWith("/guide")
                    ? "text-[#E2603F]"
                    : "text-[#D4A24C] hover:text-[#E2603F]"
                    }`}
                >
                  <ShieldCheck size={15} />
                  <span>Lịch dẫn đoàn</span>
                </Link>
              )}
            </nav>

            {/* Right Actions: Cart + Auth */}
            <div className="hidden lg:flex items-center gap-3 shrink-0">
              {isLoading ? null : isAuthenticated ? (
                <div className="flex items-center gap-3">
                  {/* Giỏ hàng / Đơn đặt tour */}
                  <Link
                    href="/account/bookings"
                    prefetch={false}
                    onClick={() => setActiveMenu(null)}
                    aria-label="Giỏ hàng - Đơn đặt tour"
                    title="Giỏ hàng / Đơn đặt tour"
                    className={`relative p-2 rounded-lg border transition-colors ${isBookingsActive
                      ? "bg-[#123A3A] border-[#E2603F] text-[#E2603F]"
                      : "bg-[#123A3A] hover:bg-[#1a4e4e] text-stone-200 hover:text-white border-[#1f5252]"
                      }`}
                  >
                    <ShoppingCart size={18} className="text-[#E2603F]" />
                    {displayedBookingCount > 0 && (
                      <span className="absolute -top-1.5 -right-1.5 min-w-[18px] h-[18px] px-1 rounded-full bg-[#E2603F] text-white text-[10px] font-bold flex items-center justify-center shadow">
                        {displayedBookingCount > 99 ? "99+" : displayedBookingCount}
                      </span>
                    )}
                  </Link>

                  <Link
                    href="/account/profile"
                    prefetch={false}
                    onClick={() => setActiveMenu(null)}
                    className="flex items-center gap-1.5 text-xs text-stone-200 hover:text-white font-semibold transition-colors"
                  >
                    <User size={14} className="text-[#D4A24C]" />{" "}
                    {user?.fullName?.split(" ")[0] ?? "Tài khoản"}
                  </Link>

                  <button
                    type="button"
                    onClick={logout}
                    className="text-stone-400 hover:text-[#E2603F] transition-colors p-1.5 cursor-pointer"
                    title="Đăng xuất"
                    aria-label="Đăng xuất"
                  >
                    <LogOut size={16} />
                  </button>
                </div>
              ) : (
                <div className="flex items-center gap-2">
                  <Link
                    href="/login"
                    className="text-xs font-bold text-stone-100 hover:text-[#D4A24C] border border-[#1f5252] hover:border-[#D4A24C]/60 px-3.5 py-2 rounded-lg transition-colors"
                  >
                    Đăng nhập
                  </Link>
                  <Link
                    href="/register"
                    className="text-xs font-bold bg-[#E2603F] hover:bg-[#d55333] text-white px-4 py-2 rounded-lg shadow-md transition-all"
                  >
                    Đăng ký
                  </Link>
                </div>
              )}
            </div>

            {/* Mobile Actions: Cart (if logged in) + Hamburger Button */}
            <div className="flex lg:hidden items-center gap-1.5">
              {!isLoading && isAuthenticated && (
                <Link
                  href="/account/bookings"
                  prefetch={false}
                  aria-label="Giỏ hàng - Đơn đặt tour"
                  className="relative p-2.5 text-stone-200 hover:text-[#E2603F] transition-colors"
                >
                  <ShoppingCart size={20} className="text-[#E2603F]" />
                  {displayedBookingCount > 0 && (
                    <span className="absolute top-1 right-1 min-w-[16px] h-[16px] px-1 rounded-full bg-[#E2603F] text-white text-[10px] font-bold flex items-center justify-center">
                      {displayedBookingCount > 99 ? "99+" : displayedBookingCount}
                    </span>
                  )}
                </Link>
              )}

              <button
                type="button"
                className="p-2.5 rounded-lg text-stone-200 hover:text-white hover:bg-[#123A3A] transition-colors cursor-pointer"
                onClick={() => setMobileOpen(true)}
                aria-label="Mở menu điều hướng"
                aria-expanded={mobileOpen}
              >
                <Menu size={24} />
              </button>
            </div>
          </div>

          {/* Shared Desktop Mega Menu Panel */}
          <div className="hidden lg:block">
            <HeaderMegaMenu
              activeMenu={activeMenu}
              onClose={() => setActiveMenu(null)}
              onMouseEnter={keepMenuOpen}
              onMouseLeave={closeMenuWithDelay}
            />
          </div>
        </div>
      </header >

      {/* Mobile Slide-Over Drawer (Left 82% width, blurred backdrop, pinned bottom CTAs) */}
      {
        mobileOpen && (
          <div
            className="fixed inset-0 z-50 lg:hidden flex"
            role="dialog"
            aria-modal="true"
            aria-label="Menu điều hướng di động"
          >
            {/* Blurred Backdrop */}
            <div
              onClick={() => setMobileOpen(false)}
              className="fixed inset-0 bg-black/55 backdrop-blur-xs"
            />

            {/* Slide-over Panel */}
            <div className="relative z-10 w-[82vw] max-w-xs h-full bg-[#0D2B2B] text-stone-100 shadow-2xl border-r border-[#1f5252] flex flex-col">
              {/* Drawer Header */}
              <div className="flex items-center justify-between px-4 h-16 border-b border-[#123A3A] shrink-0">
                <Link
                  href="/"
                  onClick={() => setMobileOpen(false)}
                  className="flex items-center gap-2 font-bold text-white"
                >
                  <div className="w-8 h-8 rounded-lg bg-gradient-to-tr from-[#E2603F] to-[#D4A24C] flex items-center justify-center">
                    <Compass size={18} className="text-white" />
                  </div>
                  <span className="font-display text-base font-extrabold text-white">
                    TravelPlatform
                  </span>
                </Link>

                <button
                  type="button"
                  onClick={() => setMobileOpen(false)}
                  aria-label="Đóng menu"
                  className="w-9 h-9 rounded-full bg-[#123A3A] text-stone-200 hover:text-white flex items-center justify-center cursor-pointer"
                >
                  <X size={18} />
                </button>
              </div>

              {/* Scrollable Links */}
              < div className="flex-1 overflow-y-auto px-4 py-4 space-y-1.5 text-sm" >
                <Link
                  href="/"
                  onClick={() => setMobileOpen(false)}
                  className={`flex items-center min-h-[44px] px-3 rounded-xl font-semibold transition-colors ${isHomeActive
                    ? "bg-[#123A3A] text-[#D4A24C]"
                    : "text-stone-200 hover:bg-[#123A3A]/70 hover:text-white"
                    }`}
                >
                  Trang chủ
                </Link>

                {/* Accordions: Tour trong nước & Tour nước ngoài */}
                {(["domestic", "international"] as MegaMenuKey[]).map((key) => {
                  const menu = MEGA_MENUS[key];
                  const isOpen = mobileExpanded === key;
                  return (
                    <div key={key} className="rounded-xl overflow-hidden">
                      <button
                        type="button"
                        onClick={() => setMobileExpanded(isOpen ? null : key)}
                        className="w-full min-h-[44px] px-3 flex items-center justify-between text-stone-200 hover:bg-[#123A3A]/70 hover:text-white font-semibold rounded-xl cursor-pointer"
                      >
                        <span>{menu.label}</span>
                        <ChevronDown
                          size={16}
                          className={`transition-transform duration-200 ${isOpen ? "rotate-180 text-[#D4A24C]" : ""
                            }`}
                        />
                      </button>

                      {isOpen && (
                        <div className="mt-1 ml-3 pl-3 border-l border-[#1f5252] space-y-3 py-2">
                          {menu.columns.map((col) => (
                            <div key={col.title} className="space-y-1.5">
                              <p className="text-[11px] font-bold uppercase tracking-wider text-[#D4A24C]">
                                {col.title}
                              </p>
                              <div className="flex flex-wrap gap-1.5">
                                {col.items.map((item) => (
                                  <Link
                                    key={item.label}
                                    href={item.href}
                                    onClick={() => setMobileOpen(false)}
                                    className="text-xs px-2.5 py-1.5 rounded-lg bg-[#123A3A] text-stone-200 hover:bg-[#E2603F] hover:text-white transition-colors"
                                  >
                                    {item.label}
                                  </Link>
                                ))}
                              </div>
                            </div>
                          ))}
                        </div>
                      )}
                    </div>
                  );
                })}

                <Link
                  href="/ai-assistant"
                  onClick={() => setMobileOpen(false)}
                  className="flex items-center gap-2 min-h-[44px] px-3 rounded-xl text-[#D4A24C] hover:bg-[#123A3A]/70 font-semibold"
                >
                  <Sparkles size={16} />
                  <span>Tư vấn lịch trình AI</span>
                </Link>

                {isAdmin && (
                  <Link
                    href="/admin"
                    prefetch={false}
                    onClick={() => setMobileOpen(false)}
                    className="flex items-center gap-2 min-h-[44px] px-3 rounded-xl text-[#D4A24C] hover:bg-[#123A3A]/70 font-semibold"
                  >
                    <LayoutDashboard size={16} />
                    <span>Quản trị hệ thống</span>
                  </Link>
                )}

                {isGuide && (
                  <Link
                    href="/guide"
                    prefetch={false}
                    onClick={() => setMobileOpen(false)}
                    className="flex items-center gap-2 min-h-[44px] px-3 rounded-xl text-[#D4A24C] hover:bg-[#123A3A]/70 font-semibold"
                  >
                    <ShieldCheck size={16} />
                    <span>Lịch dẫn đoàn</span>
                  </Link>
                )}
              </div>

              {/* Pinned Bottom Auth / Account CTAs */}
              <div className="p-4 border-t border-[#123A3A] bg-[#071919]/60 space-y-2.5 shrink-0">
                {isAuthenticated ? (
                  <>
                    <Link
                      href="/account/bookings"
                      prefetch={false}
                      onClick={() => setMobileOpen(false)}
                      className="w-full min-h-[44px] rounded-xl bg-[#E2603F] hover:bg-[#d55333] text-white font-display font-bold text-sm flex items-center justify-center gap-2 shadow-md"
                    >
                      <ShoppingCart size={16} />
                      <span>
                        Giỏ hàng{displayedBookingCount > 0 ? ` (${displayedBookingCount})` : ""}
                      </span>
                    </Link>
                    <div className="grid grid-cols-2 gap-2">
                      <Link
                        href="/account/profile"
                        prefetch={false}
                        onClick={() => setMobileOpen(false)}
                        className="min-h-[42px] rounded-xl border border-[#1f5252] text-stone-200 hover:text-white text-xs font-semibold flex items-center justify-center gap-1.5"
                      >
                        <User size={14} className="text-[#D4A24C]" />
                        <span>Tài khoản</span>
                      </Link>
                      <button
                        type="button"
                        onClick={() => {
                          setMobileOpen(false);
                          logout();
                        }}
                        className="min-h-[42px] rounded-xl border border-rose-500/40 text-rose-300 hover:text-white hover:bg-rose-600/20 text-xs font-semibold flex items-center justify-center gap-1.5 cursor-pointer"
                      >
                        <LogOut size={14} />
                        <span>Đăng xuất</span>
                      </button>
                    </div>
                  </>
                ) : (
                  <>
                    <Link
                      href="/register"
                      onClick={() => setMobileOpen(false)}
                      className="w-full min-h-[44px] rounded-xl bg-[#E2603F] hover:bg-[#d55333] text-white font-display font-bold text-sm flex items-center justify-center shadow-md"
                    >
                      Đăng ký tài khoản
                    </Link>
                    <Link
                      href="/login"
                      onClick={() => setMobileOpen(false)}
                      className="w-full min-h-[44px] rounded-xl border border-[#1f5252] hover:border-[#D4A24C]/60 text-stone-100 font-display font-bold text-sm flex items-center justify-center"
                    >
                      Đăng nhập
                    </Link>
                  </>
                )}
              </div>
            </div>
          </div>
        )
      }
    </>
  );
}
