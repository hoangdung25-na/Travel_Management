"use client";

import { useCallback, useEffect, useState } from "react";
import { Search, RefreshCcw, XCircle, Phone, Mail, Users, ChevronLeft, ChevronRight, Loader2 } from "lucide-react";
import { bookingService } from "@/lib/services/booking-service";
import { paymentService } from "@/lib/services/payment-service";
import { BookingDetailVm } from "@/lib/types";
import { formatCurrency } from "@/lib/format";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { useToast } from "@/lib/toast-context";
import { BookingStatusTimeline } from "@/components/booking/BookingStatusTimeline";

const PAGE_SIZE = 10;

export default function AdminBookingsPage() {
  const { notify } = useToast();
  const [bookings, setBookings] = useState<BookingDetailVm[]>([]);
  const [loading, setLoading] = useState(true);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [searchKw, setSearchKw] = useState("");
  const [debouncedKw, setDebouncedKw] = useState("");
  const [selectedBooking, setSelectedBooking] = useState<BookingDetailVm | null>(null);
  const [refundReason, setRefundReason] = useState("");
  const [isRefunding, setIsRefunding] = useState(false);

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedKw(searchKw);
      setPage(0);
    }, 300);
    return () => clearTimeout(timer);
  }, [searchKw]);

  const fetchBookings = useCallback(async (targetPage: number, keyword: string) => {
    setLoading(true);
    try {
      const res = await bookingService.getAllBookings({
        page: targetPage,
        size: PAGE_SIZE,
        keyword,
      });
      setBookings(res?.content ?? []);
      setTotalPages(res?.totalPages ?? 0);
      setTotalElements(res?.totalElements ?? 0);
      return res?.content ?? [];
    } catch {
      setBookings([]);
      setTotalPages(0);
      setTotalElements(0);
      return [];
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void fetchBookings(page, debouncedKw);
  }, [page, debouncedKw, fetchBookings]);

  async function refreshListAndSelection(bookingIdToSync?: string) {
    const safeList = await fetchBookings(page, debouncedKw);
    if (bookingIdToSync) {
      const found = safeList.find((b) => b.bookingId === bookingIdToSync) ?? null;
      setSelectedBooking(found);
    }
  }

  async function handleRefundSimulation() {
    if (!selectedBooking || !refundReason.trim()) return;
    setIsRefunding(true);
    try {
      const payment = await paymentService.getByBookingId(selectedBooking.bookingId);
      if (!payment?.id) {
        notify("error", "Không tìm thấy bản ghi giao dịch thanh toán cho đơn hàng này.");
        return;
      }
      await paymentService.refund(payment.id, { reason: refundReason.trim() });
      notify("success", "Đã xử lý hoàn tiền thành công! Hệ thống Saga đang đồng bộ hủy đơn và hoàn chỗ.");
      setRefundReason("");
      await new Promise((r) => setTimeout(r, 2000));
      await refreshListAndSelection(selectedBooking.bookingId);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Lỗi xử lý hoàn tiền";
      notify("error", msg);
    } finally {
      setIsRefunding(false);
    }
  }

  return (
    <div className="space-y-8">
      {/* Top Bar */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <span className="text-xs uppercase tracking-widest text-teal-600 font-bold block mb-1">
            Quản Lý Đơn Hàng &amp; Giao Dịch
          </span>
          <h1 className="text-2xl font-extrabold text-slate-900 tracking-tight">
            Tất Cả Đơn Đặt Tour Trên Hệ Thống
          </h1>
        </div>

        <div className="relative">
          <Search size={16} className="absolute left-3 top-3 text-slate-400" />
          <input
            value={searchKw}
            onChange={(e) => setSearchKw(e.target.value)}
            placeholder="Tìm mã đơn, tên liên hệ, SĐT..."
            className="pl-9 pr-3 py-2 text-xs bg-white border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 w-64 shadow-sm"
          />
        </div>
      </div>

      {/* Bookings Table */}
      <div className="bg-white rounded-3xl border border-slate-200 shadow-sm overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="bg-slate-50 text-slate-500 font-bold border-b border-slate-100 uppercase tracking-wider">
              <tr>
                <th className="py-3.5 px-4">Mã Đơn</th>
                <th className="py-3.5 px-4">Người Liên Hệ</th>
                <th className="py-3.5 px-4">Tour</th>
                <th className="py-3.5 px-4">Số Tiền</th>
                <th className="py-3.5 px-4">Trạng Thái</th>
                <th className="py-3.5 px-4 text-right">Thao Tác</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 font-medium text-slate-800">
              {loading && (
                <tr>
                  <td colSpan={6} className="py-12 text-center text-slate-400">
                    <Loader2 size={20} className="animate-spin mx-auto mb-2 text-teal-600" />
                    Đang tải danh sách đơn hàng...
                  </td>
                </tr>
              )}
              {!loading && bookings.length === 0 && (
                <tr>
                  <td colSpan={6} className="py-12 text-center text-slate-400">
                    Không tìm thấy đơn hàng nào.
                  </td>
                </tr>
              )}
              {!loading &&
                bookings.map((b) => (
                <tr key={b.bookingId} className="hover:bg-slate-50/80 transition-colors">
                  <td className="py-4 px-4 font-mono font-bold text-teal-600">{b.bookingCode}</td>
                  <td className="py-4 px-4">
                    <div className="font-semibold text-slate-800">
                      {b.contactName || b.userEmail || b.userId}
                    </div>
                    {b.contactPhone && (
                      <div className="text-[11px] text-slate-500">{b.contactPhone}</div>
                    )}
                  </td>
                  <td className="py-4 px-4 font-bold text-slate-900 max-w-xs truncate">
                    {b.tourTitle}
                  </td>
                  <td className="py-4 px-4 font-extrabold text-rose-600">
                    {formatCurrency(b.totalAmount)}
                  </td>
                  <td className="py-4 px-4">
                    <StatusBadge status={b.status} />
                  </td>
                  <td className="py-4 px-4 text-right">
                    <button
                      type="button"
                      onClick={() => setSelectedBooking(b)}
                      className="bg-slate-100 hover:bg-slate-200 text-slate-700 font-bold px-3 py-1.5 rounded-lg border border-slate-200 transition-colors"
                    >
                      Chi Tiết &amp; Kiểm Toán
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        {/* Pagination Bar */}
        <div className="flex flex-col sm:flex-row items-center justify-between gap-3 px-4 py-3 border-t border-slate-100 bg-slate-50/50 text-xs text-slate-600">
          <span>
            Hiển thị <strong>{bookings.length}</strong> / <strong>{totalElements}</strong> đơn hàng
            {totalPages > 0 ? ` · Trang ${page + 1} / ${totalPages}` : ""}
          </span>
          <div className="inline-flex items-center gap-2">
            <button
              type="button"
              disabled={loading || page <= 0}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
              className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg border border-slate-200 bg-white hover:bg-slate-100 font-semibold disabled:opacity-40"
            >
              <ChevronLeft size={14} /> Trước
            </button>
            <button
              type="button"
              disabled={loading || page + 1 >= totalPages}
              onClick={() => setPage((p) => p + 1)}
              className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg border border-slate-200 bg-white hover:bg-slate-100 font-semibold disabled:opacity-40"
            >
              Sau <ChevronRight size={14} />
            </button>
          </div>
        </div>
      </div>

      {/* Booking Detail Modal & Refund Dialog */}
      {selectedBooking && (
        <div className="fixed inset-0 bg-slate-900/80 backdrop-blur-sm z-50 flex items-center justify-center p-4">
          <div className="bg-white rounded-3xl max-w-2xl w-full max-h-[88vh] overflow-y-auto p-6 space-y-5 shadow-2xl animate-in fade-in">
            <div className="flex items-center justify-between border-b border-slate-100 pb-3">
              <div className="flex items-center gap-3">
                <h3 className="font-bold text-slate-900 text-base">
                  Đơn Hàng {selectedBooking.bookingCode}
                </h3>
                <StatusBadge status={selectedBooking.status} />
              </div>
              <button
                type="button"
                onClick={() => setSelectedBooking(null)}
                className="text-slate-400 hover:text-slate-600"
              >
                <XCircle size={18} />
              </button>
            </div>

            <div className="space-y-4 text-xs">
              <div className="p-4 bg-slate-50 rounded-2xl space-y-1.5">
                <p>
                  <strong className="text-slate-700">Tour:</strong> {selectedBooking.tourTitle}
                </p>
                <p>
                  <strong className="text-slate-700">Người liên hệ:</strong>{" "}
                  {selectedBooking.contactName || selectedBooking.userEmail || selectedBooking.userId}
                </p>
                {(selectedBooking.contactPhone || selectedBooking.contactEmail) && (
                  <p className="flex flex-wrap gap-4 text-slate-600">
                    {selectedBooking.contactPhone && (
                      <span className="inline-flex items-center gap-1">
                        <Phone size={12} /> {selectedBooking.contactPhone}
                      </span>
                    )}
                    {selectedBooking.contactEmail && (
                      <span className="inline-flex items-center gap-1">
                        <Mail size={12} /> {selectedBooking.contactEmail}
                      </span>
                    )}
                  </p>
                )}
                {selectedBooking.pickupLocation && (
                  <p>
                    <strong className="text-slate-700">Điểm đón:</strong>{" "}
                    {selectedBooking.pickupLocation}
                  </p>
                )}
                {selectedBooking.note && (
                  <p>
                    <strong className="text-slate-700">Ghi chú:</strong> {selectedBooking.note}
                  </p>
                )}
                <p>
                  <strong className="text-slate-700">Tổng Số Tiền:</strong>{" "}
                  <span className="font-bold text-rose-600">
                    {formatCurrency(selectedBooking.totalAmount)}
                  </span>
                </p>
              </div>

              {selectedBooking.passengers && selectedBooking.passengers.length > 0 && (
                <div className="p-4 bg-slate-50 rounded-2xl space-y-2">
                  <p className="font-bold text-slate-800 flex items-center gap-1.5">
                    <Users size={14} /> Danh sách đoàn ({selectedBooking.passengers.length})
                  </p>
                  <div className="divide-y divide-slate-200/70">
                    {selectedBooking.passengers.map((p, idx) => (
                      <div key={p.id || idx} className="py-1.5 flex items-center justify-between">
                        <span>
                          <strong>{p.fullName}</strong> ({p.passengerType}
                          {p.nationality ? ` · ${p.nationality}` : ""})
                        </span>
                        <span className="font-semibold text-slate-700">
                          {formatCurrency(p.price)}
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              <BookingStatusTimeline history={selectedBooking.statusHistory} />

              {selectedBooking.status === "CONFIRMED" && (
                <div className="p-4 bg-rose-50 border border-rose-200 rounded-2xl space-y-3">
                  <h4 className="font-bold text-rose-900 flex items-center gap-1.5">
                    <RefreshCcw size={14} /> Hoàn Tiền &amp; Hủy Đơn Đặt Tour
                  </h4>
                  <input
                    value={refundReason}
                    onChange={(e) => setRefundReason(e.target.value)}
                    placeholder="Nhập lý do hoàn tiền..."
                    className="w-full p-2.5 bg-white border border-rose-200 rounded-xl focus:outline-none focus:border-rose-500"
                  />
                  <button
                    type="button"
                    disabled={isRefunding || !refundReason.trim()}
                    onClick={handleRefundSimulation}
                    className="w-full py-2.5 bg-rose-600 hover:bg-rose-700 text-white font-bold rounded-xl shadow-md disabled:opacity-50"
                  >
                    {isRefunding ? "Đang xử lý hoàn tiền..." : "Xác Nhận Hoàn Tiền"}
                  </button>
                </div>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
