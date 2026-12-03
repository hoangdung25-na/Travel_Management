"use client";

import { useEffect, useState } from "react";
import {
  ShieldCheck,
  CalendarDays,
  CheckCircle2,
  XCircle,
  PhoneCall,
  Search,
  AlertCircle,
  Loader2,
  Users,
} from "lucide-react";
import { guideService } from "@/lib/services/guide-service";
import { GuidePassengerVm, PassengerType, TourScheduleVm } from "@/lib/types";
import { formatDateTime } from "@/lib/format";
import { useToast } from "@/lib/toast-context";

const PASSENGER_TYPE_LABEL: Record<PassengerType, string> = {
  ADULT: "Người lớn",
  CHILD: "Trẻ em",
  INFANT: "Em bé",
};

export default function GuideDashboardPage() {
  const { notify } = useToast();
  const [schedules, setSchedules] = useState<TourScheduleVm[]>([]);
  const [loadingSchedules, setLoadingSchedules] = useState(true);
  const [scheduleError, setScheduleError] = useState<string | null>(null);

  const [selectedScheduleId, setSelectedScheduleId] = useState<string | null>(null);
  const [passengers, setPassengers] = useState<GuidePassengerVm[]>([]);
  const [loadingManifest, setLoadingManifest] = useState(false);
  const [manifestError, setManifestError] = useState<string | null>(null);
  const [togglingId, setTogglingId] = useState<string | null>(null);
  const [searchKw, setSearchKw] = useState("");

  useEffect(() => {
    let active = true;
    setLoadingSchedules(true);
    setScheduleError(null);
    guideService
      .getAssignedSchedules()
      .then((res) => {
        if (!active) return;
        const list = res ?? [];
        setSchedules(list);
        if (list.length > 0) {
          setSelectedScheduleId(list[0].id);
        }
      })
      .catch((err: unknown) => {
        if (!active) return;
        const message =
          err instanceof Error ? err.message : "Không thể tải danh sách lịch dẫn đoàn.";
        setScheduleError(message);
        notify("error", message);
      })
      .finally(() => {
        if (active) setLoadingSchedules(false);
      });
    return () => {
      active = false;
    };
  }, [notify]);

  useEffect(() => {
    if (!selectedScheduleId) {
      setPassengers([]);
      return;
    }
    let active = true;
    setLoadingManifest(true);
    setManifestError(null);
    guideService
      .getScheduleManifest(selectedScheduleId)
      .then((res) => {
        if (active) setPassengers(res ?? []);
      })
      .catch((err: unknown) => {
        if (!active) return;
        const message =
          err instanceof Error ? err.message : "Không thể tải danh sách hành khách.";
        setManifestError(message);
        setPassengers([]);
      })
      .finally(() => {
        if (active) setLoadingManifest(false);
      });
    return () => {
      active = false;
    };
  }, [selectedScheduleId]);

  const activeSchedule = schedules.find((s) => s.id === selectedScheduleId) ?? null;

  async function handleToggleCheckIn(passenger: GuidePassengerVm) {
    setTogglingId(passenger.passengerId);
    const nextState = !passenger.checkedIn;
    try {
      const updated = await guideService.checkInPassenger(passenger.passengerId, nextState);
      setPassengers((prev) =>
        prev.map((p) => (p.passengerId === updated.passengerId ? updated : p))
      );
      notify(
        "success",
        updated.checkedIn
          ? `Đã xác nhận điểm danh cho ${updated.fullName}.`
          : `Đã hủy điểm danh cho ${updated.fullName}.`
      );
    } catch (err: unknown) {
      const message =
        err instanceof Error ? err.message : "Không thể cập nhật trạng thái điểm danh.";
      notify("error", message);
    } finally {
      setTogglingId(null);
    }
  }

  const checkedInCount = passengers.filter((p) => p.checkedIn).length;
  const totalPassengers = passengers.length;
  const checkInPercent = totalPassengers > 0 ? Math.round((checkedInCount / totalPassengers) * 100) : 0;

  const filteredPassengers = passengers.filter((p) => {
    const kw = searchKw.trim().toLowerCase();
    if (!kw) return true;
    return (
      p.fullName.toLowerCase().includes(kw) ||
      p.bookingCode.toLowerCase().includes(kw) ||
      (p.contactPhone ?? "").toLowerCase().includes(kw)
    );
  });

  return (
    <div className="mx-auto max-w-7xl px-4 sm:px-6 py-10 space-y-8">
      {/* Header */}
      <div className="rounded-3xl bg-[#0D2B2B] text-white p-8 sm:p-10 relative overflow-hidden shadow-xl border border-[#123A3A]">
        <div className="absolute right-0 top-0 w-80 h-80 bg-[#E2603F]/10 rounded-full blur-3xl" />
        <div className="relative max-w-2xl space-y-3">
          <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-[#D4A24C]/20 border border-[#D4A24C]/30 text-[#D4A24C] text-xs font-semibold">
            <ShieldCheck size={14} className="text-[#D4A24C]" /> Cổng Hướng Dẫn Viên
          </div>
          <h1 className="text-3xl sm:text-4xl font-extrabold tracking-tight">
            Quản Lý Đoàn Tour Phụ Trách
          </h1>
          <p className="text-stone-300 text-sm">
            Theo dõi danh sách hành khách đã xác nhận, điểm danh lên xe / check-in và liên hệ trưởng nhóm khi cần thiết.
          </p>
        </div>
      </div>

      {/* Main Grid: Assigned Schedules Sidebar + Passenger Roster */}
      <div className="grid grid-cols-1 lg:grid-cols-4 gap-8">
        {/* Sidebar: Assigned Schedules */}
        <div className="lg:col-span-1 space-y-4">
          <h3 className="font-bold text-stone-800 text-sm uppercase tracking-wider">
            Lịch Dẫn Đoàn Của Tôi ({schedules.length})
          </h3>

          {loadingSchedules && (
            <div className="bg-white p-6 rounded-2xl border border-[#e7e0d3] text-center text-stone-500 text-xs space-y-2">
              <Loader2 size={20} className="animate-spin mx-auto text-[#E2603F]" />
              <p>Đang tải lịch dẫn đoàn...</p>
            </div>
          )}

          {!loadingSchedules && scheduleError && (
            <div className="bg-rose-50 p-4 rounded-2xl border border-rose-200 text-rose-700 text-xs flex items-start gap-2">
              <AlertCircle size={16} className="shrink-0 mt-0.5" />
              <span>{scheduleError}</span>
            </div>
          )}

          {!loadingSchedules && !scheduleError && schedules.length === 0 && (
            <div className="bg-white p-6 rounded-2xl border border-[#e7e0d3] text-center text-stone-500 text-xs">
              Hiện chưa có lịch khởi hành nào được phân công cho bạn.
            </div>
          )}

          <div className="space-y-3">
            {schedules.map((s) => (
              <button
                key={s.id}
                type="button"
                onClick={() => setSelectedScheduleId(s.id)}
                className={`w-full text-left p-4 rounded-2xl border transition-all ${
                  selectedScheduleId === s.id
                    ? "border-[#E2603F] bg-[#E2603F]/10 shadow-sm"
                    : "border-[#e7e0d3] bg-white hover:border-[#E2603F]/40"
                }`}
              >
                <span className="font-mono text-[10px] font-bold bg-[#0D2B2B] text-[#D4A24C] px-2 py-0.5 rounded border border-[#D4A24C]/30">
                  {s.tourCode || "TOUR"}
                </span>
                <h4 className="font-bold text-stone-900 text-sm line-clamp-2 mt-2 mb-2 leading-snug">
                  {s.tourTitle || "Lịch khởi hành"}
                </h4>
                <div className="flex items-center justify-between text-xs text-stone-500 pt-2 border-t border-[#f5f0e6]">
                  <span className="flex items-center gap-1">
                    <CalendarDays size={12} /> {formatDateTime(s.departureTime).split(",")[0]}
                  </span>
                  <span className="font-bold text-[#0D2B2B] flex items-center gap-1">
                    <Users size={12} /> {Math.max(0, s.totalSeats - s.availableSeats)}/{s.totalSeats}
                  </span>
                </div>
              </button>
            ))}
          </div>
        </div>

        {/* Passenger Roster */}
        <div className="lg:col-span-3 space-y-6">
          {activeSchedule ? (
            <div className="bg-white p-6 sm:p-8 rounded-3xl border border-[#e7e0d3] shadow-sm space-y-6">
              {/* Schedule Header */}
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-[#f5f0e6] pb-6">
                <div>
                  <span className="text-xs uppercase tracking-wider text-[#E2603F] font-bold block mb-1">
                    Lịch Trình: {activeSchedule.tourCode || activeSchedule.id}
                  </span>
                  <h2 className="text-xl font-extrabold text-stone-900">
                    {activeSchedule.tourTitle || "Đoàn khởi hành"}
                  </h2>
                  <p className="text-xs text-stone-500 mt-1">
                    Khởi hành: {formatDateTime(activeSchedule.departureTime)} | Kết thúc:{" "}
                    {formatDateTime(activeSchedule.arrivalTime)}
                  </p>
                  {activeSchedule.pickupLocation && (
                    <p className="text-xs text-stone-600 mt-1">
                      Điểm đón: <strong>{activeSchedule.pickupLocation}</strong>
                    </p>
                  )}
                </div>
              </div>

              {/* Progress */}
              <div className="bg-[#FBF8F2] p-4 rounded-2xl space-y-2 border border-[#e7e0d3]">
                <div className="flex justify-between text-xs font-bold">
                  <span className="text-stone-700">Tỷ lệ điểm danh đoàn:</span>
                  <span className="text-[#E2603F]">
                    {checkedInCount} / {totalPassengers} Hành khách ({checkInPercent}%)
                  </span>
                </div>
                <div className="h-2.5 w-full bg-[#e7e0d3] rounded-full overflow-hidden">
                  <div
                    className="h-full bg-gradient-to-r from-[#E2603F] to-[#D4A24C] rounded-full transition-all duration-500"
                    style={{ width: `${checkInPercent}%` }}
                  />
                </div>
              </div>

              {/* Passenger Filter & Search */}
              <div className="flex items-center justify-between gap-4 pt-2">
                <div className="relative flex-1 max-w-sm">
                  <Search size={16} className="absolute left-3 top-3 text-slate-400" />
                  <input
                    value={searchKw}
                    onChange={(e) => setSearchKw(e.target.value)}
                    placeholder="Tìm theo tên hành khách, mã đơn, SĐT..."
                    className="w-full pl-9 pr-3 py-2 text-xs bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-[#E2603F]"
                  />
                </div>
              </div>

              {manifestError && (
                <div className="bg-rose-50 p-4 rounded-2xl border border-rose-200 text-rose-700 text-xs flex items-center gap-2">
                  <AlertCircle size={16} className="shrink-0" />
                  <span>{manifestError}</span>
                </div>
              )}

              {/* Table */}
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="bg-slate-50 text-slate-500 font-bold border-b border-slate-100 uppercase tracking-wider">
                    <tr>
                      <th className="py-3 px-4">Mã Đơn</th>
                      <th className="py-3 px-4">Họ Và Tên</th>
                      <th className="py-3 px-4">Loại Vé</th>
                      <th className="py-3 px-4">Liên Hệ</th>
                      <th className="py-3 px-4">CMND/CCCD</th>
                      <th className="py-3 px-4 text-center">Trạng Thái Check-in</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 font-medium text-slate-800">
                    {loadingManifest && (
                      <tr>
                        <td colSpan={6} className="py-8 text-center text-slate-400">
                          <Loader2 size={18} className="animate-spin inline mr-2 text-[#E2603F]" />
                          Đang tải danh sách hành khách...
                        </td>
                      </tr>
                    )}
                    {!loadingManifest && filteredPassengers.length === 0 && (
                      <tr>
                        <td colSpan={6} className="py-8 text-center text-slate-400">
                          Chưa có hành khách nào đã xác nhận thanh toán cho lịch khởi hành này.
                        </td>
                      </tr>
                    )}
                    {!loadingManifest &&
                      filteredPassengers.map((p) => (
                        <tr key={p.passengerId} className="hover:bg-slate-50/80 transition-colors">
                          <td className="py-3.5 px-4 font-mono font-bold text-[#0D2B2B]">
                            {p.bookingCode}
                          </td>
                          <td className="py-3.5 px-4 font-bold text-slate-900">{p.fullName}</td>
                          <td className="py-3.5 px-4">
                            <span className="bg-slate-100 text-slate-700 px-2 py-0.5 rounded font-semibold">
                              {PASSENGER_TYPE_LABEL[p.passengerType] ?? p.passengerType}
                            </span>
                          </td>
                          <td className="py-3.5 px-4 text-slate-600">
                            {p.contactPhone ? (
                              <a
                                href={`tel:${p.contactPhone}`}
                                className="inline-flex items-center gap-1 text-teal-700 hover:underline font-medium"
                              >
                                <PhoneCall size={12} /> {p.contactPhone}
                              </a>
                            ) : (
                              "—"
                            )}
                          </td>
                          <td className="py-3.5 px-4 text-slate-500 font-mono">
                            {p.idCardNumber || "—"}
                          </td>
                          <td className="py-3.5 px-4 text-center">
                            <button
                              type="button"
                              disabled={togglingId === p.passengerId}
                              onClick={() => handleToggleCheckIn(p)}
                              className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl font-bold transition-all disabled:opacity-50 ${
                                p.checkedIn
                                  ? "bg-emerald-100 text-emerald-700 hover:bg-emerald-200"
                                  : "bg-slate-100 text-slate-500 hover:bg-slate-200"
                              }`}
                            >
                              {p.checkedIn ? (
                                <>
                                  <CheckCircle2 size={14} className="text-emerald-600" />
                                  <span>Đã Check-in</span>
                                </>
                              ) : (
                                <>
                                  <XCircle size={14} className="text-slate-400" />
                                  <span>Chưa Check-in</span>
                                </>
                              )}
                            </button>
                          </td>
                        </tr>
                      ))}
                  </tbody>
                </table>
              </div>
            </div>
          ) : (
            <div className="bg-white p-12 rounded-3xl border border-[#e7e0d3] text-center text-stone-400">
              Chọn một đoàn tour ở cột bên trái để quản lý danh sách hành khách.
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
