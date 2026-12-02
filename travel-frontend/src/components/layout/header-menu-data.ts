export type MegaMenuKey = "domestic" | "international";

export interface MegaMenuLinkItem {
  label: string;
  href: string;
  badge?: string;
}

export interface MegaMenuColumn {
  title: string;
  items: MegaMenuLinkItem[];
}

export interface MegaMenuConfig {
  key: MegaMenuKey;
  label: string;
  columns: MegaMenuColumn[];
  highlight: {
    title: string;
    items: MegaMenuLinkItem[];
    footerTitle: string;
    footerDesc: string;
  };
}

function destLink(label: string, query?: string): MegaMenuLinkItem {
  return {
    label,
    href: `/tours?destination=${encodeURIComponent(query ?? label)}`,
  };
}

export const MEGA_MENUS: Record<MegaMenuKey, MegaMenuConfig> = {
  domestic: {
    key: "domestic",
    label: "Tour trong nước",
    columns: [
      {
        title: "MIỀN BẮC",
        items: [
          destLink("Hà Nội"),
          destLink("Hạ Long"),
          destLink("Sa Pa", "Lào Cai"),
          destLink("Hà Giang"),
          destLink("Mộc Châu"),
          destLink("Điện Biên"),
          destLink("Ninh Bình"),
          destLink("Hải Phòng"),
        ],
      },
      {
        title: "MIỀN TRUNG",
        items: [
          destLink("Đà Nẵng"),
          destLink("Huế"),
          destLink("Hội An"),
          destLink("Nha Trang"),
          destLink("Phan Thiết"),
          destLink("Quy Nhơn"),
        ],
      },
      {
        title: "MIỀN NAM & TÂY NGUYÊN",
        items: [
          destLink("Phú Quốc"),
          destLink("Đà Lạt"),
          destLink("Hồ Chí Minh", "Sài Gòn"),
          destLink("Cần Thơ"),
          destLink("Côn Đảo"),
          destLink("Bạc Liêu"),
          destLink("Cà Mau"),
        ],
      },
    ],
    highlight: {
      title: "THEO CHỦ ĐỀ",
      items: [
        { label: "Tất cả Tour trong nước", href: "/tours", badge: "Hot" },
        { label: "Tour Biển Đảo", href: "/tours?keyword=Bi%E1%BB%83n" },
        { label: "Tour Khám Phá Thiên Nhiên", href: "/tours?keyword=Kh%C3%A1m%20ph%C3%A1" },
        { label: "Tư vấn lịch trình AI", href: "/ai-assistant", badge: "24/7" },
      ],
      footerTitle: "Đặt tour nhanh chóng",
      footerDesc: "Lịch trình minh bạch, thanh toán trực tuyến VNPAY & MoMo an toàn.",
    },
  },
  international: {
    key: "international",
    label: "Tour nước ngoài",
    columns: [
      {
        title: "CHÂU Á",
        items: [
          destLink("Thái Lan"),
          destLink("Singapore"),
          destLink("Nhật Bản", "Tokyo"),
          destLink("Hàn Quốc"),
          destLink("Trung Quốc", "Thượng Hải"),
          destLink("Đài Loan"),
          destLink("Bali"),
        ],
      },
      {
        title: "CHÂU ÂU",
        items: [
          destLink("Pháp"),
          destLink("Ý"),
          destLink("Thụy Sĩ"),
          destLink("Đức"),
          destLink("Anh"),
          destLink("Hà Lan"),
        ],
      },
      {
        title: "CHÂU MỸ - ÚC - PHI",
        items: [
          destLink("Mỹ"),
          destLink("Úc"),
          destLink("Canada"),
          destLink("Dubai"),
        ],
      },
    ],
    highlight: {
      title: "KHÁM PHÁ NHANH",
      items: [
        { label: "Tất cả Tour du lịch", href: "/tours" },
        { label: "Tour Khám Phá Quốc Tế", href: "/tours?keyword=Tour" },
        { label: "Tư vấn lịch trình AI", href: "/ai-assistant", badge: "24/7" },
      ],
      footerTitle: "Hỗ trợ chọn lịch trình",
      footerDesc: "Cho biết ngân sách & số ngày đi, trợ lý AI sẽ gợi ý tour phù hợp nhất.",
    },
  },
};
