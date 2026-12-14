import Link from "next/link";

const QUICK_CATEGORIES = [
  {
    title: "Tour Trong Nước",
    subtitle: "Khám phá 3 miền Việt Nam",
    href: "/tours",
    imageUrl:
      "https://images.unsplash.com/photo-1528127269322-539801943592?auto=format&fit=crop&w=200&q=80",
  },
  {
    title: "Tour Nước Ngoài",
    subtitle: "Châu Á, Châu Âu & Quốc tế",
    href: "/tours?keyword=Tour",
    imageUrl:
      "https://images.unsplash.com/photo-1493976040374-85c8e12f0c0e?auto=format&fit=crop&w=200&q=80",
  },
  {
    title: "Tour Biển Đảo",
    subtitle: "Nghỉ dưỡng cát trắng nắng vàng",
    href: "/tours?keyword=Bi%E1%BB%83n",
    imageUrl:
      "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?auto=format&fit=crop&w=200&q=80",
  },
  {
    title: "Tư Vấn AI 24/7",
    subtitle: "Gợi ý lịch trình theo ngân sách",
    href: "/ai-assistant",
    imageUrl:
      "https://images.unsplash.com/photo-1488646953014-85cb44e25828?auto=format&fit=crop&w=200&q=80",
  },
];

export function QuickCategoryStrip() {
  return (
    <section className="bg-[#f5f0e6]/75 border-b border-[#e7e0d3]">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 py-5">
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
          {QUICK_CATEGORIES.map((cat) => (
            <Link
              key={cat.title}
              href={cat.href}
              className="group flex items-center gap-3 rounded-2xl bg-white border border-[#e7e0d3] p-2.5 sm:p-3 shadow-xs hover:shadow-md hover:border-[#E2603F]/50 hover:-translate-y-0.5 transition-all"
            >
              <img
                src={cat.imageUrl}
                alt={cat.title}
                loading="lazy"
                className="w-11 h-11 sm:w-12 sm:h-12 rounded-full object-cover shrink-0 border-2 border-[#f5f0e6] group-hover:border-[#E2603F]/40 transition-colors"
              />
              <div className="min-w-0">
                <p className="font-display font-bold text-xs sm:text-sm text-[#0D2B2B] group-hover:text-[#E2603F] transition-colors truncate">
                  {cat.title}
                </p>
                <p className="text-[11px] text-stone-500 truncate mt-0.5">{cat.subtitle}</p>
              </div>
            </Link>
          ))}
        </div>
      </div>
    </section>
  );
}
