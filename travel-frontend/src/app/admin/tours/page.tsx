"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import {
  AlertCircle,
  ChevronLeft,
  ChevronRight,
  Clock,
  Edit,
  ExternalLink,
  Filter,
  Image as ImageIcon,
  Loader2,
  MapPin,
  Plus,
  RefreshCw,
  Search,
  Trash2,
  X,
} from "lucide-react";
import { aiService } from "@/lib/services/ai-service";
import { tourService } from "@/lib/services/tour-service";
import { PageResponse, TourStatus, TourVm } from "@/lib/types";
import { formatCurrency } from "@/lib/format";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { useToast } from "@/lib/toast-context";
import { ApiError } from "@/lib/api-client";

const PAGE_SIZE = 10;
const SEARCH_DEBOUNCE_MS = 300;

type StatusFilterValue = "ALL" | TourStatus;

interface TourStats {
  total: number;
  published: number;
  drafts: number;
  archived: number;
}

interface ScheduleFormState {
  departureTime: string;
  arrivalTime: string;
  priceAdult: string;
  priceChild: string;
  totalSeats: string;
}

const INITIAL_SCHEDULE_FORM: ScheduleFormState = {
  departureTime: "",
  arrivalTime: "",
  priceAdult: "",
  priceChild: "",
  totalSeats: "",
};

function buildPaginationItems(currentPage: number, totalPages: number): (number | "ellipsis")[] {
  if (totalPages <= 7) {
    return Array.from({ length: totalPages }, (_, i) => i);
  }

  const pages: (number | "ellipsis")[] = [0];
  const start = Math.max(1, currentPage - 1);
  const end = Math.min(totalPages - 2, currentPage + 1);

  if (start > 1) {
    pages.push("ellipsis");
  }
  for (let i = start; i <= end; i++) {
    pages.push(i);
  }
  if (end < totalPages - 2) {
    pages.push("ellipsis");
  }

  pages.push(totalPages - 1);
  return pages;
}

export default function AdminToursPage() {
  const { notify } = useToast();

  const [pageData, setPageData] = useState<PageResponse<TourVm> | null>(null);
  const [stats, setStats] = useState<TourStats>({
    total: 0,
    published: 0,
    drafts: 0,
    archived: 0,
  });
  const [loading, setLoading] = useState(true);
  const [isSavingSchedule, setIsSavingSchedule] = useState(false);
  const [syncingAi, setSyncingAi] = useState(false);

  async function handleSyncAiCatalog() {
    setSyncingAi(true);
    try {
      const res = await aiService.syncFromTourService();
      notify("success", res?.message || "Đã đồng bộ dữ liệu tour vào AI thành công!");
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Không thể đồng bộ dữ liệu AI lúc này.";
      notify("error", msg);
    } finally {
      setSyncingAi(false);
    }
  }

  // Search, Filter & Pagination state
  const [searchInput, setSearchInput] = useState("");
  const [debouncedKeyword, setDebouncedKeyword] = useState("");
  const [statusFilter, setStatusFilter] = useState<StatusFilterValue>("ALL");
  const [page, setPage] = useState(0);

  // Quick Add Schedule Modal state
  const [scheduleModalTour, setScheduleModalTour] = useState<TourVm | null>(null);
  const [scheduleForm, setScheduleForm] = useState<ScheduleFormState>(INITIAL_SCHEDULE_FORM);

  // Debounce keyword input & reset to first page when keyword changes
  useEffect(() => {
    const timer = setTimeout(() => {
      const trimmed = searchInput.trim();
      setDebouncedKeyword((prev) => {
        if (prev !== trimmed) {
          setPage(0);
        }
        return trimmed;
      });
    }, SEARCH_DEBOUNCE_MS);

    return () => clearTimeout(timer);
  }, [searchInput]);

  const loadStats = useCallback(async () => {
    try {
      const [allRes, publishedRes, draftRes, archivedRes] = await Promise.all([
        tourService.search({ page: 0, size: 1, allStatus: true }),
        tourService.search({ page: 0, size: 1, status: "PUBLISHED" }),
        tourService.search({ page: 0, size: 1, status: "DRAFT" }),
        tourService.search({ page: 0, size: 1, status: "ARCHIVED" }),
      ]);
      setStats({
        total: allRes?.totalElements ?? 0,
        published: publishedRes?.totalElements ?? 0,
        drafts: draftRes?.totalElements ?? 0,
        archived: archivedRes?.totalElements ?? 0,
      });
    } catch {
      // Giữ nguyên thống kê hiện tại nếu truy vấn phụ gặp lỗi tạm thời
    }
  }, []);

  const loadToursPage = useCallback(async () => {
    setLoading(true);
    try {
      const res = await tourService.search({
        page,
        size: PAGE_SIZE,
        keyword: debouncedKeyword || undefined,
        allStatus: statusFilter === "ALL" ? true : undefined,
        status: statusFilter === "ALL" ? undefined : statusFilter,
      });

      if (res && res.content.length === 0 && page > 0 && res.totalElements > 0) {
        setPage((prev) => Math.max(0, prev - 1));
        return;
      }

      setPageData(res);
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Không thể tải danh sách tour.");
    } finally {
      setLoading(false);
    }
  }, [page, debouncedKeyword, statusFilter, notify]);

  useEffect(() => {
    loadStats();
  }, [loadStats]);

  useEffect(() => {
    loadToursPage();
  }, [loadToursPage]);

  function handleStatusFilterChange(nextStatus: StatusFilterValue) {
    setStatusFilter(nextStatus);
    setPage(0);
  }

  function handleClearSearch() {
    setSearchInput("");
    setDebouncedKeyword("");
    setPage(0);
  }

  async function handleDeleteTour(tour: TourVm) {
    const confirmed = window.confirm(
      `Bạn có chắc chắn muốn xóa tour "${tour.title}" (${tour.code}) không?\nHành động này không thể hoàn tác.`
    );
    if (!confirmed) return;

    try {
      await tourService.delete(tour.tourId);
      notify("success", "Đã xóa tour thành công.");
      await Promise.all([loadStats(), loadToursPage()]);
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Xóa tour thất bại.");
    }
  }

  function openScheduleModal(tour: TourVm) {
    setScheduleModalTour(tour);
    setScheduleForm(INITIAL_SCHEDULE_FORM);
  }

  function closeScheduleModal() {
    setScheduleModalTour(null);
    setScheduleForm(INITIAL_SCHEDULE_FORM);
  }

  async function handleAddSchedule(e: React.FormEvent) {
    e.preventDefault();
    if (!scheduleModalTour) return;
    setIsSavingSchedule(true);
    try {
      await tourService.addSchedule(scheduleModalTour.tourId, {
        departureTime: new Date(scheduleForm.departureTime).toISOString(),
        arrivalTime: new Date(scheduleForm.arrivalTime).toISOString(),
        priceAdult: Number(scheduleForm.priceAdult),
        priceChild: Number(scheduleForm.priceChild),
        totalSeats: Number(scheduleForm.totalSeats),
      });
      notify("success", "Đã thêm lịch khởi hành thành công.");
      closeScheduleModal();
      await loadToursPage();
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Thêm lịch khởi hành thất bại.");
    } finally {
      setIsSavingSchedule(false);
    }
  }

  const tours = pageData?.content ?? [];
  const totalElements = pageData?.totalElements ?? 0;
  const totalPages = pageData?.totalPages ?? 0;
  const currentPage = pageData?.number ?? page;

  const rangeStart = totalElements === 0 ? 0 : currentPage * PAGE_SIZE + 1;
  const rangeEnd = totalElements === 0 ? 0 : currentPage * PAGE_SIZE + tours.length;

  const paginationItems = useMemo(
    () => buildPaginationItems(currentPage, totalPages),
    [currentPage, totalPages]
  );

  return (
    <div className="space-y-6">
      {/* Top Header */}
      <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4 bg-white p-6 rounded-3xl border border-slate-200/80 shadow-xs">
        <div>
          <div className="flex items-center gap-2 text-xs uppercase tracking-widest text-teal-600 font-bold mb-1">
            <span>Quản Lý Sản Phẩm</span>
          </div>
          <h1 className="text-2xl font-black text-slate-900 tracking-tight">
            Quản Lý Tour & Lịch Khởi Hành
          </h1>
          <p className="text-xs text-slate-500 mt-1">
            Theo dõi, chỉnh sửa giá bán, cập nhật lịch trình khởi hành và quản lý trạng thái các tour.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5 shrink-0">
          <button
            type="button"
            onClick={handleSyncAiCatalog}
            disabled={syncingAi}
            className="inline-flex items-center justify-center gap-2 bg-amber-50 hover:bg-amber-100 text-amber-800 border border-amber-200 font-bold text-xs px-4 py-3 rounded-2xl transition-all disabled:opacity-50"
            title="Đồng bộ danh sách tour thật sang cơ sở dữ liệu AI"
          >
            <RefreshCw size={15} className={syncingAi ? "animate-spin" : ""} />
            <span>{syncingAi ? "Đang đồng bộ AI..." : "Đồng Bộ Dữ Liệu AI"}</span>
          </button>

          <Link
            href="/admin/tours/new"
            className="inline-flex items-center justify-center gap-2 bg-gradient-to-r from-teal-600 to-emerald-600 hover:from-teal-500 hover:to-emerald-500 text-white font-bold text-xs px-5 py-3 rounded-2xl shadow-md shadow-teal-600/20 hover:shadow-lg transition-all shrink-0"
          >
            <Plus size={16} /> Tạo Tour Mới
          </Link>
        </div>
      </div>

      {/* Stats Cards */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
        <div className="bg-white p-4 rounded-2xl border border-slate-200/80 shadow-xs">
          <p className="text-xs font-semibold text-slate-500">Tổng Số Tour</p>
          <p className="text-2xl font-black text-slate-900 mt-1">{stats.total}</p>
        </div>
        <div className="bg-white p-4 rounded-2xl border border-slate-200/80 shadow-xs">
          <p className="text-xs font-semibold text-teal-600">Đang Mở Bán</p>
          <p className="text-2xl font-black text-teal-600 mt-1">{stats.published}</p>
        </div>
        <div className="bg-white p-4 rounded-2xl border border-slate-200/80 shadow-xs">
          <p className="text-xs font-semibold text-amber-600">Bản Nháp</p>
          <p className="text-2xl font-black text-amber-600 mt-1">{stats.drafts}</p>
        </div>
        <div className="bg-white p-4 rounded-2xl border border-slate-200/80 shadow-xs">
          <p className="text-xs font-semibold text-slate-400">Ngừng Bán</p>
          <p className="text-2xl font-black text-slate-500 mt-1">{stats.archived}</p>
        </div>
      </div>

      {/* Search & Filter Toolbar */}
      <div className="bg-white p-4 rounded-2xl border border-slate-200/80 shadow-xs flex flex-col sm:flex-row gap-3 items-center justify-between">
        <div className="relative flex-1 w-full sm:max-w-md">
          <Search size={16} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            placeholder="Tìm theo tên tour, mã tour hoặc mô tả..."
            className="w-full pl-10 pr-8 py-2.5 bg-slate-50 border border-slate-200 rounded-xl text-xs focus:outline-none focus:border-teal-500 focus:bg-white transition-colors"
          />
          {searchInput && (
            <button
              type="button"
              onClick={handleClearSearch}
              aria-label="Xóa từ khóa tìm kiếm"
              className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
            >
              <X size={14} />
            </button>
          )}
        </div>

        <div className="flex items-center gap-2 w-full sm:w-auto">
          <div className="flex items-center gap-2 bg-slate-50 border border-slate-200 px-3 py-1.5 rounded-xl text-xs">
            <Filter size={14} className="text-slate-400" />
            <span className="font-semibold text-slate-600">Trạng thái:</span>
            <select
              value={statusFilter}
              onChange={(e) => handleStatusFilterChange(e.target.value as StatusFilterValue)}
              className="bg-transparent font-bold text-slate-800 focus:outline-none cursor-pointer"
            >
              <option value="ALL">Tất cả ({stats.total})</option>
              <option value="PUBLISHED">Mở bán ({stats.published})</option>
              <option value="DRAFT">Bản nháp ({stats.drafts})</option>
              <option value="ARCHIVED">Ngừng bán ({stats.archived})</option>
            </select>
          </div>
        </div>
      </div>

      {/* Tour List Table & Pagination */}
      <div className="bg-white rounded-3xl border border-slate-200/80 shadow-xs overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs border-collapse">
            <thead>
              <tr className="bg-slate-50/80 text-slate-500 font-bold border-b border-slate-200/80 uppercase tracking-wider text-[11px]">
                <th className="py-4 px-4 w-16 text-center">Ảnh</th>
                <th className="py-4 px-4 whitespace-nowrap">Mã Tour</th>
                <th className="py-4 px-4 min-w-[260px]">Tên Tour</th>
                <th className="py-4 px-4 whitespace-nowrap">Điểm Đến</th>
                <th className="py-4 px-4 whitespace-nowrap text-right">Giá Khởi Điểm</th>
                <th className="py-4 px-4 whitespace-nowrap text-center">Chỗ Trống</th>
                <th className="py-4 px-4 whitespace-nowrap text-center">Trạng Thái</th>
                <th className="py-4 px-4 whitespace-nowrap text-right pr-6">Thao Tác</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 font-medium text-slate-800">
              {loading ? (
                <tr>
                  <td colSpan={8} className="py-16 text-center text-slate-400">
                    <Loader2 size={24} className="animate-spin mx-auto mb-2 text-teal-600" />
                    Đang tải danh sách tour...
                  </td>
                </tr>
              ) : tours.length === 0 ? (
                <tr>
                  <td colSpan={8} className="py-16 text-center text-slate-400">
                    <AlertCircle size={24} className="mx-auto mb-2 text-slate-300" />
                    Không tìm thấy tour nào phù hợp với bộ lọc.
                  </td>
                </tr>
              ) : (
                tours.map((t) => (
                  <tr key={t.tourId} className="hover:bg-slate-50/70 transition-colors">
                    {/* 1. Image */}
                    <td className="py-3 px-4 align-middle text-center">
                      <div className="w-12 h-10 rounded-lg overflow-hidden border border-slate-200 shadow-xs mx-auto bg-slate-100 flex items-center justify-center">
                        {t.imageUrl ? (
                          <img
                            src={t.imageUrl}
                            alt={t.title}
                            className="w-full h-full object-cover"
                          />
                        ) : (
                          <ImageIcon size={16} className="text-slate-400" />
                        )}
                      </div>
                    </td>

                    {/* 2. Tour Code */}
                    <td className="py-3.5 px-4 align-middle whitespace-nowrap">
                      <span className="font-mono text-xs font-bold text-teal-700 bg-teal-50 px-2.5 py-1 rounded-md border border-teal-200/60 inline-block">
                        {t.code}
                      </span>
                    </td>

                    {/* 3. Title & Duration */}
                    <td className="py-3.5 px-4 align-middle">
                      <div className="font-bold text-slate-900 line-clamp-1 max-w-md">
                        {t.title}
                      </div>
                      {t.duration && (
                        <div className="flex items-center gap-2 mt-0.5 text-[11px] text-slate-400">
                          <span className="inline-flex items-center gap-1">
                            <Clock size={11} className="text-teal-600" />
                            {t.duration}
                          </span>
                        </div>
                      )}
                    </td>

                    {/* 4. Destination */}
                    <td className="py-3.5 px-4 align-middle whitespace-nowrap text-slate-600">
                      {t.destinationCity ? (
                        <span className="inline-flex items-center gap-1 font-medium">
                          <MapPin size={12} className="text-rose-500" />
                          {t.destinationCity}
                        </span>
                      ) : (
                        <span className="text-slate-400">—</span>
                      )}
                    </td>

                    {/* 5. Price */}
                    <td className="py-3.5 px-4 align-middle whitespace-nowrap text-right">
                      <span className="font-extrabold text-rose-600 font-mono text-[13px]">
                        {formatCurrency(t.minPrice)}
                      </span>
                    </td>

                    {/* 6. Seats */}
                    <td className="py-3.5 px-4 align-middle whitespace-nowrap text-center">
                      <span className="bg-slate-100 text-slate-700 px-2.5 py-1 rounded-full font-bold text-[11px] inline-block">
                        {t.availableSeats} chỗ
                      </span>
                    </td>

                    {/* 7. Status */}
                    <td className="py-3.5 px-4 align-middle whitespace-nowrap text-center">
                      <StatusBadge status={t.status} />
                    </td>

                    {/* 8. Actions */}
                    <td className="py-3.5 px-4 align-middle whitespace-nowrap text-right pr-6">
                      <div className="inline-flex items-center gap-1.5">
                        <Link
                          href={`/admin/tours/${t.tourId}`}
                          title="Cấu hình chi tiết: lịch trình, khách sạn, điểm đón trả, bản đồ"
                          className="bg-teal-600 text-white hover:bg-teal-700 font-bold px-3 py-1.5 rounded-lg transition-colors inline-flex items-center gap-1 text-[11px] shadow-xs"
                        >
                          <Edit size={12} /> Cấu hình
                        </Link>

                        <Link
                          href={`/tours/${t.tourId}`}
                          target="_blank"
                          title="Xem trang hiển thị của khách hàng"
                          className="bg-slate-100 text-slate-700 hover:bg-slate-200 font-bold px-2.5 py-1.5 rounded-lg border border-slate-200 transition-colors inline-flex items-center gap-1 text-[11px]"
                        >
                          <ExternalLink size={12} /> Xem
                        </Link>

                        <button
                          type="button"
                          onClick={() => openScheduleModal(t)}
                          title="Thêm lịch khởi hành nhanh"
                          className="bg-teal-50 text-teal-700 hover:bg-teal-100 active:bg-teal-200 font-bold px-2.5 py-1.5 rounded-lg border border-teal-200/80 transition-colors inline-flex items-center gap-1 text-[11px]"
                        >
                          + Lịch Đi
                        </button>

                        <button
                          type="button"
                          onClick={() => handleDeleteTour(t)}
                          title="Xóa Tour"
                          className="bg-rose-50 text-rose-700 hover:bg-rose-100 active:bg-rose-200 font-bold px-2 py-1.5 rounded-lg border border-rose-200/80 transition-colors inline-flex items-center gap-1 text-[11px]"
                        >
                          <Trash2 size={12} /> Xóa
                        </button>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        {/* Pagination Footer */}
        {!loading && totalElements > 0 && (
          <div className="px-6 py-4 bg-slate-50/60 border-t border-slate-200/80 flex flex-col sm:flex-row items-center justify-between gap-3 text-xs">
            <p className="text-slate-600 font-medium">
              Hiển thị <strong className="text-slate-900">{rangeStart}</strong>–
              <strong className="text-slate-900">{rangeEnd}</strong> trong tổng số{" "}
              <strong className="text-slate-900">{totalElements}</strong> tour ({PAGE_SIZE} tour/trang)
            </p>

            {totalPages > 1 && (
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  disabled={pageData?.first ?? currentPage === 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  aria-label="Trang trước"
                  className="inline-flex items-center gap-1 px-3 py-1.5 rounded-xl border border-slate-200 bg-white text-slate-700 font-semibold hover:bg-slate-100 disabled:opacity-40 disabled:cursor-not-allowed transition-colors"
                >
                  <ChevronLeft size={14} /> Trước
                </button>

                {paginationItems.map((item, idx) =>
                  item === "ellipsis" ? (
                    <span key={`ellipsis-${idx}`} className="px-2 text-slate-400 font-bold">
                      ...
                    </span>
                  ) : (
                    <button
                      key={item}
                      type="button"
                      onClick={() => setPage(item)}
                      aria-current={item === currentPage ? "page" : undefined}
                      className={`min-w-8 h-8 px-2.5 rounded-xl font-bold transition-all ${
                        item === currentPage
                          ? "bg-teal-600 text-white shadow-xs"
                          : "bg-white border border-slate-200 text-slate-700 hover:bg-slate-100"
                      }`}
                    >
                      {item + 1}
                    </button>
                  )
                )}

                <button
                  type="button"
                  disabled={pageData?.last ?? currentPage >= totalPages - 1}
                  onClick={() => setPage((p) => Math.min(totalPages - 1, p + 1))}
                  aria-label="Trang sau"
                  className="inline-flex items-center gap-1 px-3 py-1.5 rounded-xl border border-slate-200 bg-white text-slate-700 font-semibold hover:bg-slate-100 disabled:opacity-40 disabled:cursor-not-allowed transition-colors"
                >
                  Sau <ChevronRight size={14} />
                </button>
              </div>
            )}
          </div>
        )}
      </div>

      {/* Modal: Quick Add Departure Schedule */}
      {scheduleModalTour && (
        <div className="fixed inset-0 bg-slate-900/70 backdrop-blur-sm z-50 flex items-center justify-center p-4">
          <div className="bg-white rounded-3xl max-w-md w-full p-6 space-y-4 shadow-2xl animate-in fade-in">
            <div className="flex items-center justify-between border-b border-slate-100 pb-3">
              <div className="min-w-0 pr-2">
                <h3 className="font-extrabold text-slate-900 text-base">Thêm Lịch Khởi Hành & Giá Bán</h3>
                <p className="text-xs text-slate-500 truncate mt-0.5">{scheduleModalTour.title}</p>
              </div>
              <button
                type="button"
                onClick={closeScheduleModal}
                aria-label="Đóng"
                className="w-8 h-8 rounded-full bg-slate-100 hover:bg-slate-200 flex items-center justify-center text-slate-500 transition-colors shrink-0"
              >
                <X size={16} />
              </button>
            </div>

            <form onSubmit={handleAddSchedule} className="space-y-3 text-xs">
              <div>
                <label className="font-bold text-slate-700 block mb-1">Thời Gian Khởi Hành</label>
                <input
                  type="datetime-local"
                  required
                  value={scheduleForm.departureTime}
                  onChange={(e) => setScheduleForm({ ...scheduleForm, departureTime: e.target.value })}
                  className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500"
                />
              </div>

              <div>
                <label className="font-bold text-slate-700 block mb-1">Thời Gian Kết Thúc</label>
                <input
                  type="datetime-local"
                  required
                  value={scheduleForm.arrivalTime}
                  onChange={(e) => setScheduleForm({ ...scheduleForm, arrivalTime: e.target.value })}
                  className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500"
                />
              </div>

              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="font-bold text-slate-700 block mb-1">Giá Vé Người Lớn (VNĐ)</label>
                  <input
                    type="number"
                    required
                    min={1}
                    value={scheduleForm.priceAdult}
                    onChange={(e) => setScheduleForm({ ...scheduleForm, priceAdult: e.target.value })}
                    placeholder="Nhập giá người lớn"
                    className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 font-mono font-bold"
                  />
                </div>
                <div>
                  <label className="font-bold text-slate-700 block mb-1">Giá Vé Trẻ Em (VNĐ)</label>
                  <input
                    type="number"
                    required
                    min={0}
                    value={scheduleForm.priceChild}
                    onChange={(e) => setScheduleForm({ ...scheduleForm, priceChild: e.target.value })}
                    placeholder="Nhập giá trẻ em"
                    className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 font-mono"
                  />
                </div>
              </div>

              <div>
                <label className="font-bold text-slate-700 block mb-1">Tổng Số Chỗ</label>
                <input
                  type="number"
                  required
                  min={1}
                  value={scheduleForm.totalSeats}
                  onChange={(e) => setScheduleForm({ ...scheduleForm, totalSeats: e.target.value })}
                  placeholder="Nhập tổng số chỗ mở bán"
                  className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 font-bold"
                />
              </div>

              <div className="pt-4 border-t border-slate-100 flex gap-3">
                <button
                  type="button"
                  onClick={closeScheduleModal}
                  className="flex-1 py-2.5 bg-slate-100 hover:bg-slate-200 text-slate-700 font-semibold rounded-xl transition-colors"
                >
                  Hủy
                </button>
                <button
                  type="submit"
                  disabled={isSavingSchedule}
                  className="flex-1 py-2.5 bg-teal-600 hover:bg-teal-700 text-white font-bold rounded-xl shadow-md transition-all flex items-center justify-center gap-2 disabled:opacity-50"
                >
                  {isSavingSchedule && <Loader2 size={14} className="animate-spin" />}
                  {isSavingSchedule ? "Đang lưu..." : "Lưu Lịch Đi"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
