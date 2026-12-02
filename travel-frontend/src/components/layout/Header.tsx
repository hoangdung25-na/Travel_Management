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

    bookingService
      .getMyBookings(undefined, 0, 1)
      .then((res) => {
        if (active) setBookingCount(res?.totalElements ?? 0);
      })
      .catch(() => {
        if (active) setBookingCount(0);
      });

    return () => {
      active = false;
    };
  }, [isAuthenticated, pathname]);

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
    <header className="sticky top-0 z-50 bg-[#0D2B2B]/95 backdrop-blur-md text-stone-100 border-b border-[#123A3A] shadow-xl">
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
              <span className="leading-none text-lg bg-gradient-to-r from-white via-amber-100 to-[#D4A24C] bg-clip-text text-transparent font-extrabold">
                TravelPlatform
              </span>
              <span className="text-[10px] text-[#D4A24C] font-medium tracking-wider uppercase mt-0.5">
                Du Lịch Việt Nam
              </span>
            </div>
          </Link>

          {/* Center Navigation Links (Desktop) */}
          <nav className="hidden lg:flex items-center gap-6 text-sm font-medium">
            <Link
              href="/"
              onClick={() => setActiveMenu(null)}
              className={`transition-colors py-2 ${
                isHomeActive
                  ? "text-[#D4A24C] font-semibold"
                  : "text-stone-200 hover:text-[#D4A24C]"
              }`}
            >
              Trang chủ
            </Link>

            {/* Mega Menu Trigger: Tour trong nước */}
            <div
              onMouseEnter={() => openMenu("domestic")}
              onMouseLeave={closeMenuWithDelay}
              className="py-2"
            >
              <button
                type="button"
                data-mega-trigger
                aria-expanded={activeMenu === "domestic"}
                onClick={() => toggleMenu("domestic")}
                className={`flex items-center gap-1 transition-colors cursor-pointer ${
                  activeMenu === "domestic" || isToursActive
                    ? "text-[#D4A24C] font-semibold"
                    : "text-stone-200 hover:text-[#D4A24C]"
                }`}
              >
                <span>Tour trong nước</span>
                <ChevronDown
                  size={15}
                  className={`transition-transform duration-200 ${
                    activeMenu === "domestic" ? "rotate-180" : ""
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
                className={`flex items-center gap-1 transition-colors cursor-pointer ${
                  activeMenu === "international"
                    ? "text-[#D4A24C] font-semibold"
                    : "text-stone-200 hover:text-[#D4A24C]"
                }`}
              >
                <span>Tour nước ngoài</span>
                <ChevronDown
                  size={15}
                  className={`transition-transform duration-200 ${
                    activeMenu === "international" ? "rotate-180" : ""
                  }`}
                />
              </button>
            </div>

            <Link
              href="/ai-assistant"
              onClick={() => setActiveMenu(null)}
              className={`transition-colors flex items-center gap-1.5 py-2 ${
                isAiActive
                  ? "text-[#E2603F] font-semibold"
                  : "text-[#D4A24C] hover:text-[#E2603F] font-semibold"
              }`}
            >
              <Sparkles size={15} className="text-[#D4A24C]" />
              <span>Tư vấn lịch trình</span>
            </Link>

            {isAdmin && (
              <Link
                href="/admin"
                onClick={() => setActiveMenu(null)}
                className={`transition-colors flex items-center gap-1.5 py-2 ${
                  pathname?.startsWith("/admin")
                    ? "text-[#E2603F] font-semibold"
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
                onClick={() => setActiveMenu(null)}
                className={`transition-colors flex items-center gap-1.5 py-2 ${
                  pathname?.startsWith("/guide")
                    ? "text-[#E2603F] font-semibold"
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
                {/* Giỏ hàng (thay cho nút Đơn Đặt Tour) */}
                <Link
                  href="/account/bookings"
                  onClick={() => setActiveMenu(null)}
                  aria-label="Giỏ hàng - Đơn đặt tour"
                  title="Giỏ hàng / Đơn đặt tour"
                  className={`relative p-2 rounded-lg border transition-colors ${
                    isBookingsActive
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
                  onClick={() => setActiveMenu(null)}
                  className="flex items-center gap-1.5 text-xs text-stone-200 hover:text-white font-medium transition-colors"
                >
                  <User size={14} className="text-[#D4A24C]" />{" "}
                  {user?.fullName?.split(" ")[0] ?? "Tài khoản"}
                </Link>

                <button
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
                  className="text-xs font-semibold text-stone-100 hover:text-[#D4A24C] border border-[#1f5252] hover:border-[#D4A24C]/60 px-3.5 py-2 rounded-lg transition-colors"
                >
                  Đăng nhập
                </Link>
                <Link
                  href="/register"
                  className="text-xs font-semibold bg-[#E2603F] hover:bg-[#d55333] text-white px-4 py-2 rounded-lg shadow-md transition-all"
                >
                  Đăng ký
                </Link>
              </div>
            )}
          </div>

          {/* Mobile Actions: Cart (if logged in) + Menu Button */}
          <div className="flex lg:hidden items-center gap-2">
            {!isLoading && isAuthenticated && (
              <Link
                href="/account/bookings"
                aria-label="Giỏ hàng - Đơn đặt tour"
                className="relative p-2 text-stone-200 hover:text-[#E2603F] transition-colors"
              >
                <ShoppingCart size={20} className="text-[#E2603F]" />
                {displayedBookingCount > 0 && (
                  <span className="absolute top-0.5 right-0.5 min-w-[16px] h-[16px] px-1 rounded-full bg-[#E2603F] text-white text-[10px] font-bold flex items-center justify-center">
                    {displayedBookingCount > 99 ? "99+" : displayedBookingCount}
                  </span>
                )}
              </Link>
            )}

            <button
              className="p-2 text-stone-300 hover:text-white"
              onClick={() => setMobileOpen((prev) => !prev)}
              aria-label="Menu"
            >
              {mobileOpen ? <X size={24} /> : <Menu size={24} />}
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

      {/* Mobile Drawer */}
      {mobileOpen && (
        <div className="lg:hidden border-t border-[#123A3A] px-4 pb-6 pt-4 flex flex-col gap-3 text-sm bg-[#0D2B2B] max-h-[80vh] overflow-y-auto">
          <Link
            href="/"
            onClick={() => setMobileOpen(false)}
            className="text-stone-200 hover:text-[#D4A24C] py-1 font-medium"
          >
            Trang chủ
          </Link>

          {/* Mobile Accordion: Tour trong nước & Tour nước ngoài */}
          {(["domestic", "international"] as MegaMenuKey[]).map((key) => {
            const menu = MEGA_MENUS[key];
            const isOpen = mobileExpanded === key;
            return (
              <div key={key}>
                <button
                  type="button"
                  onClick={() => setMobileExpanded(isOpen ? null : key)}
                  className="w-full flex items-center justify-between text-stone-200 hover:text-[#D4A24C] py-1 font-medium"
                >
                  <span>{menu.label}</span>
                  <ChevronDown
                    size={16}
                    className={`transition-transform ${isOpen ? "rotate-180" : ""}`}
                  />
                </button>

                {isOpen && (
                  <div className="mt-2 ml-3 pl-3 border-l border-[#1f5252] space-y-3 py-1">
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
                              className="text-xs px-2.5 py-1 rounded-lg bg-[#123A3A] text-stone-200 hover:bg-[#E2603F] hover:text-white transition-colors"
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
            className="flex items-center gap-2 text-[#D4A24C] py-1 font-medium"
          >
            <Sparkles size={16} /> Tư vấn lịch trình
          </Link>

          {isAdmin && (
            <Link
              href="/admin"
              onClick={() => setMobileOpen(false)}
              className="flex items-center gap-2 text-[#D4A24C] py-1"
            >
              <LayoutDashboard size={16} /> Quản trị
            </Link>
          )}

          {isGuide && (
            <Link
              href="/guide"
              onClick={() => setMobileOpen(false)}
              className="flex items-center gap-2 text-[#D4A24C] py-1"
            >
              <ShieldCheck size={16} /> Lịch dẫn đoàn
            </Link>
          )}

          <div className="pt-3 border-t border-[#123A3A] flex items-center justify-between">
            {isAuthenticated ? (
              <>
                <Link
                  href="/account/bookings"
                  onClick={() => setMobileOpen(false)}
                  className="flex items-center gap-1.5 text-[#E2603F] font-medium"
                >
                  <ShoppingCart size={15} />
                  <span>
                    Giỏ hàng{displayedBookingCount > 0 ? ` (${displayedBookingCount})` : ""}
                  </span>
                </Link>
                <button onClick={logout} className="text-[#E2603F] font-medium">
                  Đăng xuất
                </button>
              </>
            ) : (
              <>
                <Link
                  href="/login"
                  onClick={() => setMobileOpen(false)}
                  className="text-stone-300"
                >
                  Đăng nhập
                </Link>
                <Link
                  href="/register"
                  onClick={() => setMobileOpen(false)}
                  className="text-[#E2603F] font-semibold"
                >
                  Đăng ký ngay
                </Link>
              </>
            )}
          </div>
        </div>
      )}
    </header>
  );
}
