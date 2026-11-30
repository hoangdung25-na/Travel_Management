import Link from "next/link";
import { Compass, ShieldCheck, CreditCard, Sparkles, PhoneCall, Mail } from "lucide-react";

export function Footer() {
  return (
    <footer className="mt-auto bg-[#071919] text-stone-400 border-t border-[#123A3A]">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 py-12 grid grid-cols-1 md:grid-cols-5 gap-8 text-sm">
        <div className="md:col-span-2">
          <div className="flex items-center gap-2.5 font-bold text-xl text-white mb-3">
            <div className="w-8 h-8 rounded-lg bg-[#E2603F] flex items-center justify-center shadow-md">
              <Compass size={20} className="text-white" />
            </div>
            <span>Travel Platform</span>
          </div>
          <p className="text-stone-400 text-xs leading-relaxed max-w-sm mb-4">
            Đặt tour du lịch trọn gói, lịch trình rõ ràng, thanh toán tiện lợi và hỗ trợ tận tâm.
          </p>
        </div>

        <div>
          <p className="text-stone-200 font-semibold mb-3">Khám phá</p>
          <ul className="space-y-2 text-xs">
            <li><Link href="/tours" className="hover:text-[#E2603F] transition-colors">Tất cả Tour du lịch</Link></li>
            <li><Link href="/ai-assistant" className="hover:text-[#E2603F] transition-colors">Tư vấn chọn Tour</Link></li>
            <li><Link href="/account/bookings" className="hover:text-[#E2603F] transition-colors">Đơn đặt tour của tôi</Link></li>
            <li><Link href="/guide" className="hover:text-[#E2603F] transition-colors">Dành cho Hướng dẫn viên</Link></li>
          </ul>
        </div>

        <div>
          <p className="text-stone-200 font-semibold mb-3">Thanh toán hỗ trợ</p>
          <ul className="space-y-2 text-xs">
            <li className="flex items-center gap-2 text-stone-300">
              <CreditCard size={14} className="text-[#E2603F]" /> VNPAY QR & ATM
            </li>
            <li className="flex items-center gap-2 text-stone-300">
              <CreditCard size={14} className="text-[#D4A24C]" /> Ví điện tử MoMo
            </li>
            <li className="flex items-center gap-2 text-stone-300">
              <CreditCard size={14} className="text-[#E2603F]" /> Thẻ Visa / Mastercard
            </li>
          </ul>
        </div>

        <div>
          <p className="text-stone-200 font-semibold mb-3">Liên hệ hỗ trợ</p>
          <ul className="space-y-2 text-xs">
            <li className="flex items-center gap-2">
              <PhoneCall size={14} className="text-[#E2603F]" /> 1900 6868 (Hotline)
            </li>
            <li className="flex items-center gap-2">
              <Mail size={14} className="text-[#D4A24C]" /> support@travelplatform.vn
            </li>
            <li className="text-[11px] text-stone-500 pt-1">
              Hỗ trợ tư vấn trực tuyến từ 07:30 - 22:00 hàng ngày.
            </li>
          </ul>
        </div>
      </div>

      <div className="border-t border-[#041111] py-4 text-center text-xs text-stone-500">
        © {new Date().getFullYear()} TravelPlatform — Du lịch Việt Nam.
      </div>
    </footer>
  );
}
