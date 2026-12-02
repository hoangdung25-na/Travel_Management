"use client";

import { Suspense, use, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import {
  ArrowLeft,
  ArrowRight,
  BookmarkCheck,
  Bus,
  CalendarDays,
  Check,
  Minus,
  Plus,
  ShieldCheck,
  Sparkles,
  UserCheck,
  Users,
} from "lucide-react";
import { tourService } from "@/lib/services/tour-service";
import { bookingService } from "@/lib/services/booking-service";
import { authService } from "@/lib/services/auth-service";
import {
  GenderType,
  PassengerRequest,
  PassengerType,
  SavedPassengerVm,
  TourDetailVm,
  TourScheduleVm,
} from "@/lib/types";
import {
  formatCompactCurrency,
  formatCurrency,
  formatDateTime,
  formatDayMonth,
  maskIdCard,
} from "@/lib/format";
import { useAuth } from "@/lib/auth-context";
import { useToast } from "@/lib/toast-context";
import { ApiError } from "@/lib/api-client";
import { BookingStepper } from "@/components/booking/BookingStepper";
import { BookingSummaryCard } from "@/components/booking/BookingSummaryCard";

const PASSENGER_BADGE: Record<PassengerType, { label: string; ageNote: string; badgeClass: string }> = {
  ADULT: {
    label: "NGƯỜI LỚN",
    ageNote: "Từ 12 tuổi trở lên",
    badgeClass: "bg-[#0D2B2B]/10 text-[#0D2B2B] border-[#0D2B2B]/20",
  },
  CHILD: {
    label: "TRẺ EM",
    ageNote: "Từ 2–11 tuổi",
    badgeClass: "bg-[#E2603F]/10 text-[#E2603F] border-[#E2603F]/20",
  },
  INFANT: {
    label: "EM BÉ",
    ageNote: "Dưới 2 tuổi",
    badgeClass: "bg-[#D4A24C]/20 text-amber-900 border-[#D4A24C]/40",
  },
};

function createPassenger(type: PassengerType, defaultName = ""): PassengerRequest {
  return {
    fullName: defaultName,
    dateOfBirth: "",
    passengerType: type,
    idCardNumber: "",
    gender: "MALE",
    nationality: "Việt Nam",
  };
}

function reconcilePassengers(
  prev: PassengerRequest[],
  adults: number,
  children: number,
  infants: number,
  defaultFirstAdultName: string
): PassengerRequest[] {
  const prevAdults = prev.filter((p) => p.passengerType === "ADULT");
  const prevChildren = prev.filter((p) => p.passengerType === "CHILD");
  const prevInfants = prev.filter((p) => p.passengerType === "INFANT");

  const next: PassengerRequest[] = [];
  for (let i = 0; i < adults; i++) {
    next.push(
      prevAdults[i] ?? createPassenger("ADULT", i === 0 ? defaultFirstAdultName : "")
    );
  }
  for (let i = 0; i < children; i++) {
    next.push(prevChildren[i] ?? createPassenger("CHILD"));
  }
  for (let i = 0; i < infants; i++) {
    next.push(prevInfants[i] ?? createPassenger("INFANT"));
  }
  return next;
}

function parsePositiveInt(raw: string | null, fallback: number, min: number): number {
  if (!raw) return fallback;
  const parsed = Number.parseInt(raw, 10);
  if (Number.isNaN(parsed) || parsed < min) return fallback;
  return parsed;
}

function BookTourContent({ id }: { id: string }) {
  const searchParams = useSearchParams();
  const initialScheduleId = searchParams.get("scheduleId");
  const initialAdults = parsePositiveInt(searchParams.get("adults"), 1, 1);
  const initialChildren = parsePositiveInt(searchParams.get("children"), 0, 0);
  const initialInfants = parsePositiveInt(searchParams.get("infants"), 0, 0);

  const router = useRouter();
  const { user, isAuthenticated, isLoading: authLoading } = useAuth();
  const { notify } = useToast();

  const [step, setStep] = useState<1 | 2>(1);
  const [tour, setTour] = useState<TourDetailVm | null | "error">(null);
  const [schedule, setSchedule] = useState<TourScheduleVm | null>(null);

  const [adultCount, setAdultCount] = useState<number>(initialAdults);
  const [childCount, setChildCount] = useState<number>(initialChildren);
  const [infantCount, setInfantCount] = useState<number>(initialInfants);

  // Contact state (lazy-editable; defaults fall back to logged-in user until edited)
  const [contactNameOverride, setContactNameOverride] = useState<string | null>(null);
  const [contactPhoneOverride, setContactPhoneOverride] = useState<string | null>(null);
  const [contactEmailOverride, setContactEmailOverride] = useState<string | null>(null);
  const [contactGender, setContactGender] = useState<GenderType>("MALE");
  const [pickupLocationOverride, setPickupLocationOverride] = useState<string | null>(null);
  const [note, setNote] = useState<string>("");

  const contactName = contactNameOverride ?? user?.fullName ?? "";
  const contactPhone = contactPhoneOverride ?? user?.phoneNumber ?? "";
  const contactEmail = contactEmailOverride ?? user?.email ?? "";
  const pickupLocation =
    pickupLocationOverride ?? (tour && tour !== "error" ? tour.pickupLocation ?? "" : "");

  const [passengers, setPassengers] = useState<PassengerRequest[]>(() =>
    reconcilePassengers([], initialAdults, initialChildren, initialInfants, "")
  );
  const [savedPassengers, setSavedPassengers] = useState<SavedPassengerVm[]>([]);
  const [saveToDirectory, setSaveToDirectory] = useState<boolean>(true);
  const [submitting, setSubmitting] = useState<boolean>(false);

  // Redirect unauthenticated users to login while preserving exact query string
  useEffect(() => {
    if (!authLoading && !isAuthenticated) {
      const qs = searchParams.toString();
      const target = `/tours/${id}/book${qs ? `?${qs}` : ""}`;
      router.push(`/login?redirect=${encodeURIComponent(target)}`);
    }
  }, [authLoading, isAuthenticated, id, router, searchParams]);

  // Load tour & matching schedule
  useEffect(() => {
    tourService
      .getById(id)
      .then((data) => {
        if (!data || !data.tourId) {
          setTour("error");
          return;
        }
        setTour(data);
        const matched =
          data.schedules?.find((s) => s.id === initialScheduleId && s.availableSeats > 0) ??
          data.schedules?.find((s) => s.availableSeats > 0) ??
          data.schedules?.[0] ??
          null;
        setSchedule(matched);

        if (matched && matched.availableSeats > 0) {
          const totalOccupied = initialAdults + initialChildren;
          if (totalOccupied > matched.availableSeats) {
            setAdultCount(Math.min(initialAdults, Math.max(1, matched.availableSeats)));
            setChildCount(0);
            setInfantCount(0);
          }
        }
      })
      .catch(() => setTour("error"));
  }, [id, initialScheduleId, initialAdults, initialChildren, initialInfants]);

  // Load user's saved passengers notebook
  useEffect(() => {
    if (!isAuthenticated) return;
    authService
      .getSavedPassengers()
      .then((list) => setSavedPassengers(list || []))
      .catch(() => setSavedPassengers([]));
  }, [isAuthenticated]);

  const totalPassengers = adultCount + childCount + infantCount;
  const occupiedSeats = adultCount + childCount;
  const maxSeats = schedule?.availableSeats ?? 0;

  function handleSelectSchedule(nextSchedule: TourScheduleVm) {
    setSchedule(nextSchedule);
    if (nextSchedule.availableSeats > 0 && occupiedSeats > nextSchedule.availableSeats) {
      const cappedAdults = Math.min(adultCount, Math.max(1, nextSchedule.availableSeats));
      const remAfterAdults = Math.max(0, nextSchedule.availableSeats - cappedAdults);
      const cappedChildren = Math.min(childCount, remAfterAdults);
      setAdultCount(cappedAdults);
      setChildCount(cappedChildren);
      setInfantCount(Math.min(infantCount, cappedAdults * 2));
    }
  }

  function adjustCounts(nextAdults: number, nextChildren: number, nextInfants: number) {
    if (nextAdults < 1 || nextChildren < 0 || nextInfants < 0) return;
    if (nextInfants > nextAdults * 2) {
      notify("info", "Mỗi người lớn đi kèm tối đa 2 em bé dưới 2 tuổi.");
      return;
    }
    const nextOccupied = nextAdults + nextChildren;
    if (maxSeats > 0 && nextOccupied > maxSeats) {
      notify("error", `Lịch khởi hành này chỉ còn tối đa ${maxSeats} ghế trống.`);
      return;
    }
    setAdultCount(nextAdults);
    setChildCount(nextChildren);
    setInfantCount(nextInfants);
  }

  function handleContinueToStep2() {
    if (!schedule || schedule.availableSeats <= 0) {
      notify("error", "Vui lòng chọn ngày khởi hành còn chỗ nhận khách.");
      return;
    }
    if (occupiedSeats > schedule.availableSeats) {
      notify("error", `Số ghế yêu cầu vượt quá ${schedule.availableSeats} chỗ còn trống.`);
      return;
    }
    setPassengers((prev) =>
      reconcilePassengers(prev, adultCount, childCount, infantCount, contactName)
    );
    setStep(2);
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  function updatePassenger(index: number, patch: Partial<PassengerRequest>) {
    setPassengers((prev) => prev.map((p, i) => (i === index ? { ...p, ...patch } : p)));
  }

  function applyContactToFirstAdult() {
    const firstAdultIdx = passengers.findIndex((p) => p.passengerType === "ADULT");
    if (firstAdultIdx < 0) return;
    updatePassenger(firstAdultIdx, {
      fullName: contactName.trim(),
      gender: contactGender,
      nationality: passengers[firstAdultIdx].nationality || "Việt Nam",
    });
    notify("success", "Đã điền thông tin người liên hệ vào Hành khách 1.");
  }

  const assignedSavedIds = useMemo(() => {
    const set = new Set<string>();
    savedPassengers.forEach((sp) => {
      const matched = passengers.some((p) => {
        if (sp.idCardNumber && p.idCardNumber && sp.idCardNumber === p.idCardNumber) {
          return true;
        }
        return (
          p.fullName.trim().toLowerCase() === sp.fullName.trim().toLowerCase() &&
          p.passengerType === sp.passengerType
        );
      });
      if (matched) set.add(sp.id);
    });
    return set;
  }, [savedPassengers, passengers]);

  function handleApplySavedPassenger(sp: SavedPassengerVm) {
    const targetType = (sp.passengerType || "ADULT") as PassengerType;

    // 1. Prefer an empty slot matching passengerType
    let slotIdx = passengers.findIndex(
      (p) => p.passengerType === targetType && !p.fullName.trim()
    );
    // 2. Otherwise first slot matching passengerType
    if (slotIdx < 0) {
      slotIdx = passengers.findIndex((p) => p.passengerType === targetType);
    }
    // 3. Otherwise any empty slot
    if (slotIdx < 0) {
      slotIdx = passengers.findIndex((p) => !p.fullName.trim());
    }

    if (slotIdx < 0) {
      notify(
        "info",
        `Tất cả ô hành khách đã được điền. Bạn có thể tăng số lượng ${PASSENGER_BADGE[targetType].label.toLowerCase()} ở Bước 1 nếu muốn thêm người.`
      );
      return;
    }

    updatePassenger(slotIdx, {
      fullName: sp.fullName,
      gender: sp.gender || "MALE",
      dateOfBirth: sp.dateOfBirth || "",
      idCardNumber: sp.idCardNumber || "",
      nationality: sp.nationality || "Việt Nam",
    });
    notify("success", `Đã điền "${sp.fullName}" vào Hành khách ${slotIdx + 1}.`);
  }

  async function handleSubmitBooking(e: React.FormEvent) {
    e.preventDefault();
    if (!schedule) return;

    const trimmedContactName = contactName.trim();
    const trimmedPhone = contactPhone.trim();
    const trimmedEmail = contactEmail.trim();

    if (!trimmedContactName) {
      notify("error", "Vui lòng nhập họ và tên người liên hệ.");
      return;
    }
    if (!/^(\+?84|0)[0-9]{8,10}$/.test(trimmedPhone)) {
      notify("error", "Vui lòng nhập số điện thoại Việt Nam hợp lệ (VD: 0901234567).");
      return;
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      notify("error", "Vui lòng nhập địa chỉ email liên hệ hợp lệ.");
      return;
    }
    if (passengers.some((p) => !p.fullName || !p.fullName.trim())) {
      notify("error", "Vui lòng nhập đầy đủ họ và tên cho tất cả hành khách.");
      return;
    }

    setSubmitting(true);
    try {
      const cleanedPassengers: PassengerRequest[] = passengers.map((p) => ({
        fullName: p.fullName.trim(),
        passengerType: p.passengerType,
        dateOfBirth: p.dateOfBirth?.trim() ? p.dateOfBirth.trim() : undefined,
        idCardNumber: p.idCardNumber?.trim() ? p.idCardNumber.trim() : undefined,
        gender: p.gender || undefined,
        nationality: p.nationality?.trim() || "Việt Nam",
      }));

      const booking = await bookingService.create({
        tourScheduleId: schedule.id,
        pickupLocation: pickupLocation.trim() || undefined,
        contactName: trimmedContactName,
        contactPhone: trimmedPhone,
        contactEmail: trimmedEmail,
        contactGender,
        note: note.trim() || undefined,
        passengers: cleanedPassengers,
      });

      if (saveToDirectory && isAuthenticated) {
        await Promise.allSettled(
          cleanedPassengers.map((p) =>
            authService.createSavedPassenger({
              fullName: p.fullName,
              passengerType: p.passengerType,
              gender: p.gender,
              dateOfBirth: p.dateOfBirth,
              idCardNumber: p.idCardNumber,
              nationality: p.nationality,
            })
          )
        );
      }

      notify("success", "Đã khởi tạo đơn giữ chỗ thành công! Vui lòng thanh toán trong 15 phút.");
      router.push(`/checkout/${booking.bookingId}`);
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Không thể khởi tạo đơn đặt tour, vui lòng thử lại.");
    } finally {
      setSubmitting(false);
    }
  }

  if (tour === "error") {
    return (
      <div className="mx-auto max-w-3xl px-4 py-24 text-center space-y-4">
        <p className="text-stone-600 font-medium">Không tìm thấy thông tin tour cần đặt.</p>
        <Link
          href="/tours"
          className="inline-flex items-center gap-1.5 text-sm font-bold text-[#E2603F] hover:underline"
        >
          <ArrowLeft size={16} /> Quay lại danh sách Tour
        </Link>
      </div>
    );
  }

  if (!tour) {
    return (
      <div className="mx-auto max-w-6xl px-4 sm:px-6 py-16 animate-pulse space-y-6">
        <div className="h-8 w-44 bg-stone-200 rounded-xl" />
        <div className="h-16 w-full bg-stone-200 rounded-2xl" />
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8">
          <div className="lg:col-span-8 h-96 bg-stone-200 rounded-3xl" />
          <div className="lg:col-span-4 h-96 bg-stone-200 rounded-3xl" />
        </div>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-6xl px-4 sm:px-6 py-8 sm:py-10 space-y-8">
      {/* Top Breadcrumb & Title */}
      <div className="space-y-3">
        <Link
          href={`/tours/${tour.tourId}`}
          className="inline-flex items-center gap-1.5 text-xs sm:text-sm font-semibold text-stone-500 hover:text-[#E2603F] transition-colors"
        >
          <ArrowLeft size={15} /> Quay lại chi tiết tour
        </Link>

        <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-2">
          <div>
            <span className="text-xs uppercase tracking-[0.2em] text-[#E2603F] font-bold block">
              Trực tuyến · An toàn · Giữ chỗ 15 phút
            </span>
            <h1 className="font-display text-3xl sm:text-4xl font-extrabold text-stone-900 tracking-tight">
              Đặt tour
            </h1>
          </div>
          <p className="text-xs text-stone-500 flex items-center gap-1.5">
            <ShieldCheck size={15} className="text-[#0D2B2B]" />
            Cam kết đúng giá niêm yết &amp; xác nhận vé điện tử tức thì
          </p>
        </div>
      </div>

      {/* 4-Step Progress Stepper */}
      <div className="rounded-3xl border border-[#e7e0d3] bg-white px-4 sm:px-8 py-5 shadow-sm">
        <BookingStepper
          currentStep={step}
          onStepSelect={(target) => {
            if (target === 1) setStep(1);
          }}
        />
      </div>

      {/* Main 2-Column Layout */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Left Column: Step Content */}
        <div className="lg:col-span-8 space-y-6">
          {step === 1 ? (
            <>
              {/* Step 1 - Card 1: Select Departure Date */}
              <section className="rounded-3xl border border-[#e7e0d3] bg-white p-6 sm:p-8 shadow-sm space-y-5">
                <div className="flex items-center justify-between gap-3">
                  <div className="flex items-center gap-3">
                    <span className="w-8 h-8 rounded-full bg-[#0D2B2B] text-[#D4A24C] font-extrabold text-sm flex items-center justify-center">
                      1
                    </span>
                    <h2 className="text-lg sm:text-xl font-extrabold text-stone-900">
                      Chọn ngày khởi hành
                    </h2>
                  </div>
                  {schedule && (
                    <span className="text-xs font-bold text-[#0D2B2B] bg-[#FBF8F2] border border-[#e7e0d3] px-3 py-1 rounded-full flex items-center gap-1.5">
                      <Users size={13} className="text-[#E2603F]" />
                      Còn {schedule.availableSeats} chỗ trống
                    </span>
                  )}
                </div>

                {tour.schedules.length === 0 ? (
                  <p className="text-sm text-stone-500 py-6 text-center">
                    Hiện chưa có lịch khởi hành mở bán cho tour này.
                  </p>
                ) : (
                  <div className="flex flex-wrap gap-3">
                    {tour.schedules.map((s) => {
                      const active = schedule?.id === s.id;
                      const soldOut = s.availableSeats <= 0;
                      return (
                        <button
                          key={s.id}
                          type="button"
                          disabled={soldOut}
                          onClick={() => handleSelectSchedule(s)}
                          className={`min-w-[92px] rounded-2xl border px-4 py-3 text-center transition-all disabled:opacity-40 disabled:cursor-not-allowed ${
                            active
                              ? "bg-[#E2603F] border-[#E2603F] text-white shadow-md shadow-[#E2603F]/25"
                              : "bg-[#FBF8F2] border-[#e7e0d3] text-stone-800 hover:border-[#E2603F]/60 hover:bg-white"
                          }`}
                        >
                          <span className="block text-sm font-extrabold tracking-tight">
                            {formatDayMonth(s.departureTime)}
                          </span>
                          <span
                            className={`block my-1.5 border-t border-dashed ${
                              active ? "border-white/40" : "border-[#e7e0d3]"
                            }`}
                          />
                          <span
                            className={`block text-xs font-bold ${
                              active ? "text-white" : "text-[#E2603F]"
                            }`}
                          >
                            {soldOut ? "Hết chỗ" : formatCompactCurrency(s.priceAdult)}
                          </span>
                        </button>
                      );
                    })}
                  </div>
                )}

                {schedule && (
                  <div className="rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3] p-4 flex flex-wrap items-center justify-between gap-3 text-xs text-stone-700">
                    <span className="flex items-center gap-2 font-semibold">
                      <CalendarDays size={15} className="text-[#E2603F]" />
                      Khởi hành: <strong className="text-stone-900">{formatDateTime(schedule.departureTime)}</strong>
                    </span>
                    <span className="text-stone-500">
                      Kết thúc dự kiến: <strong className="text-stone-800">{formatDateTime(schedule.arrivalTime)}</strong>
                    </span>
                  </div>
                )}
              </section>

              {/* Step 1 - Card 2: Passenger Counts */}
              <section className="rounded-3xl border border-[#e7e0d3] bg-white p-6 sm:p-8 shadow-sm space-y-5">
                <div className="flex items-center gap-3">
                  <span className="w-8 h-8 rounded-full bg-[#0D2B2B] text-[#D4A24C] font-extrabold text-sm flex items-center justify-center">
                    2
                  </span>
                  <h2 className="text-lg sm:text-xl font-extrabold text-stone-900">
                    Số lượng hành khách
                  </h2>
                </div>

                <div className="space-y-3.5">
                  {/* Adult Row */}
                  <div className="rounded-2xl border border-[#e7e0d3] bg-[#FBF8F2]/70 p-4 sm:p-5 flex items-center justify-between gap-4">
                    <div className="space-y-0.5">
                      <p className="text-sm sm:text-base font-extrabold text-stone-900">Người lớn</p>
                      <p className="text-xs text-stone-500">Từ 12 tuổi trở lên</p>
                      <p className="text-xs sm:text-sm font-extrabold text-[#E2603F] pt-1">
                        {schedule ? `${formatCurrency(schedule.priceAdult)} / người` : "—"}
                      </p>
                    </div>

                    <div className="flex items-center gap-3">
                      <button
                        type="button"
                        disabled={adultCount <= 1}
                        onClick={() => adjustCounts(adultCount - 1, childCount, infantCount)}
                        className="w-9 h-9 rounded-full border border-[#e7e0d3] bg-white hover:border-[#E2603F] text-stone-700 flex items-center justify-center transition-colors disabled:opacity-40"
                        aria-label="Giảm người lớn"
                      >
                        <Minus size={15} />
                      </button>
                      <span className="w-7 text-center text-base font-extrabold text-stone-900">
                        {adultCount}
                      </span>
                      <button
                        type="button"
                        disabled={maxSeats > 0 && occupiedSeats >= maxSeats}
                        onClick={() => adjustCounts(adultCount + 1, childCount, infantCount)}
                        className="w-9 h-9 rounded-full border border-[#e7e0d3] bg-white hover:border-[#E2603F] text-stone-700 flex items-center justify-center transition-colors disabled:opacity-40"
                        aria-label="Tăng người lớn"
                      >
                        <Plus size={15} />
                      </button>
                    </div>
                  </div>

                  {/* Child Row */}
                  <div className="rounded-2xl border border-[#e7e0d3] bg-[#FBF8F2]/70 p-4 sm:p-5 flex items-center justify-between gap-4">
                    <div className="space-y-0.5">
                      <p className="text-sm sm:text-base font-extrabold text-stone-900">Trẻ em</p>
                      <p className="text-xs text-stone-500">Từ 2–11 tuổi</p>
                      <p className="text-xs sm:text-sm font-extrabold text-[#E2603F] pt-1">
                        {schedule ? `${formatCurrency(schedule.priceChild)} / trẻ` : "—"}
                      </p>
                    </div>

                    <div className="flex items-center gap-3">
                      <button
                        type="button"
                        disabled={childCount <= 0}
                        onClick={() => adjustCounts(adultCount, childCount - 1, infantCount)}
                        className="w-9 h-9 rounded-full border border-[#e7e0d3] bg-white hover:border-[#E2603F] text-stone-700 flex items-center justify-center transition-colors disabled:opacity-40"
                        aria-label="Giảm trẻ em"
                      >
                        <Minus size={15} />
                      </button>
                      <span className="w-7 text-center text-base font-extrabold text-stone-900">
                        {childCount}
                      </span>
                      <button
                        type="button"
                        disabled={maxSeats > 0 && occupiedSeats >= maxSeats}
                        onClick={() => adjustCounts(adultCount, childCount + 1, infantCount)}
                        className="w-9 h-9 rounded-full border border-[#e7e0d3] bg-white hover:border-[#E2603F] text-stone-700 flex items-center justify-center transition-colors disabled:opacity-40"
                        aria-label="Tăng trẻ em"
                      >
                        <Plus size={15} />
                      </button>
                    </div>
                  </div>

                  {/* Infant Row */}
                  <div className="rounded-2xl border border-[#e7e0d3] bg-[#FBF8F2]/70 p-4 sm:p-5 flex items-center justify-between gap-4">
                    <div className="space-y-0.5">
                      <p className="text-sm sm:text-base font-extrabold text-stone-900">Em bé</p>
                      <p className="text-xs text-stone-500">Dưới 2 tuổi (Ngồi chung với bố mẹ)</p>
                      <p className="text-xs sm:text-sm font-extrabold text-emerald-700 pt-1">
                        0 ₫ / bé (Miễn phí)
                      </p>
                    </div>

                    <div className="flex items-center gap-3">
                      <button
                        type="button"
                        disabled={infantCount <= 0}
                        onClick={() => adjustCounts(adultCount, childCount, infantCount - 1)}
                        className="w-9 h-9 rounded-full border border-[#e7e0d3] bg-white hover:border-[#E2603F] text-stone-700 flex items-center justify-center transition-colors disabled:opacity-40"
                        aria-label="Giảm em bé"
                      >
                        <Minus size={15} />
                      </button>
                      <span className="w-7 text-center text-base font-extrabold text-stone-900">
                        {infantCount}
                      </span>
                      <button
                        type="button"
                        disabled={infantCount >= adultCount * 2}
                        onClick={() => adjustCounts(adultCount, childCount, infantCount + 1)}
                        className="w-9 h-9 rounded-full border border-[#e7e0d3] bg-white hover:border-[#E2603F] text-stone-700 flex items-center justify-center transition-colors disabled:opacity-40"
                        aria-label="Tăng em bé"
                      >
                        <Plus size={15} />
                      </button>
                    </div>
                  </div>
                </div>

                <div className="pt-2 flex flex-col sm:flex-row items-center justify-between gap-4">
                  <p className="text-xs text-stone-500">
                    Tổng số khách đang chọn: <strong className="text-stone-900">{totalPassengers} khách</strong>
                  </p>
                  <button
                    type="button"
                    disabled={!schedule || schedule.availableSeats <= 0}
                    onClick={handleContinueToStep2}
                    className="w-full sm:w-auto inline-flex items-center justify-center gap-2 bg-[#E2603F] hover:bg-[#d55333] text-white font-extrabold text-sm px-8 py-3.5 rounded-2xl shadow-lg shadow-[#E2603F]/25 transition-all disabled:opacity-50"
                  >
                    <span>Tiếp tục nhập thông tin</span>
                    <ArrowRight size={17} />
                  </button>
                </div>
              </section>
            </>
          ) : (
            <form onSubmit={handleSubmitBooking} className="space-y-6">
              {/* Step 2 - Card 1: Contact Information */}
              <section className="rounded-3xl border border-[#e7e0d3] bg-white p-6 sm:p-8 shadow-sm space-y-5">
                <div className="flex items-center justify-between gap-3">
                  <div className="flex items-center gap-3">
                    <span className="w-8 h-8 rounded-full bg-[#0D2B2B] text-[#D4A24C] font-extrabold text-sm flex items-center justify-center">
                      1
                    </span>
                    <h2 className="text-lg sm:text-xl font-extrabold text-stone-900">
                      Thông tin liên hệ
                    </h2>
                  </div>
                  {user && (
                    <span className="text-xs font-semibold text-teal-800 bg-[#FBF8F2] border border-[#e7e0d3] px-3 py-1 rounded-full">
                      Đã đồng bộ từ tài khoản
                    </span>
                  )}
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <div>
                    <label className="block text-[11px] font-extrabold uppercase tracking-wider text-stone-600 mb-1.5">
                      Họ và tên <span className="text-[#E2603F]">*</span>
                    </label>
                    <input
                      type="text"
                      required
                      value={contactName}
                      onChange={(e) => setContactNameOverride(e.target.value)}
                      placeholder="VD: Nguyễn Văn A"
                      className="w-full rounded-xl border border-[#e7e0d3] bg-[#FBF8F2]/60 px-3.5 py-2.5 text-sm text-stone-900 focus:bg-white focus:outline-none focus:border-[#E2603F]"
                    />
                  </div>

                  <div>
                    <label className="block text-[11px] font-extrabold uppercase tracking-wider text-stone-600 mb-1.5">
                      Giới tính
                    </label>
                    <div className="grid grid-cols-2 gap-3">
                      {(
                        [
                          { value: "MALE", label: "Nam" },
                          { value: "FEMALE", label: "Nữ" },
                        ] as const
                      ).map((opt) => {
                        const checked = contactGender === opt.value;
                        return (
                          <button
                            key={opt.value}
                            type="button"
                            onClick={() => setContactGender(opt.value)}
                            className={`rounded-xl border px-3.5 py-2.5 text-sm font-bold flex items-center gap-2 transition-all ${
                              checked
                                ? "border-[#E2603F] bg-[#E2603F]/10 text-[#E2603F]"
                                : "border-[#e7e0d3] bg-white text-stone-600 hover:border-stone-300"
                            }`}
                          >
                            <span
                              className={`w-4 h-4 rounded-full border-2 flex items-center justify-center ${
                                checked ? "border-[#E2603F]" : "border-stone-300"
                              }`}
                            >
                              {checked && <span className="w-2 h-2 rounded-full bg-[#E2603F]" />}
                            </span>
                            {opt.label}
                          </button>
                        );
                      })}
                    </div>
                  </div>

                  <div>
                    <label className="block text-[11px] font-extrabold uppercase tracking-wider text-stone-600 mb-1.5">
                      Số điện thoại <span className="text-[#E2603F]">*</span>
                    </label>
                    <input
                      type="tel"
                      required
                      value={contactPhone}
                      onChange={(e) => setContactPhoneOverride(e.target.value)}
                      placeholder="VD: 0901234567 hoặc +84901234567"
                      className="w-full rounded-xl border border-[#e7e0d3] bg-[#FBF8F2]/60 px-3.5 py-2.5 text-sm text-stone-900 focus:bg-white focus:outline-none focus:border-[#E2603F]"
                    />
                    <p className="mt-1 text-[11px] text-stone-400">
                      Nhập số VN (Viettel, Mobifone, Vinaphone...) để nhận thông báo đoàn
                    </p>
                  </div>

                  <div>
                    <label className="block text-[11px] font-extrabold uppercase tracking-wider text-stone-600 mb-1.5">
                      Email nhận vé điện tử <span className="text-[#E2603F]">*</span>
                    </label>
                    <input
                      type="email"
                      required
                      value={contactEmail}
                      onChange={(e) => setContactEmailOverride(e.target.value)}
                      placeholder="example@email.com"
                      className="w-full rounded-xl border border-[#e7e0d3] bg-[#FBF8F2]/60 px-3.5 py-2.5 text-sm text-stone-900 focus:bg-white focus:outline-none focus:border-[#E2603F]"
                    />
                  </div>

                  <div className="sm:col-span-2">
                    <label className="block text-[11px] font-extrabold uppercase tracking-wider text-stone-600 mb-1.5 flex items-center gap-1.5">
                      <Bus size={13} className="text-[#E2603F]" /> Điểm đón khách mong muốn
                    </label>
                    <input
                      type="text"
                      value={pickupLocation}
                      onChange={(e) => setPickupLocationOverride(e.target.value)}
                      placeholder={
                        tour.pickupLocation || "Nhập địa chỉ điểm đón hoặc khách sạn của bạn..."
                      }
                      className="w-full rounded-xl border border-[#e7e0d3] bg-[#FBF8F2]/60 px-3.5 py-2.5 text-sm text-stone-900 focus:bg-white focus:outline-none focus:border-[#E2603F]"
                    />
                  </div>

                  <div className="sm:col-span-2">
                    <label className="block text-[11px] font-extrabold uppercase tracking-wider text-stone-600 mb-1.5">
                      Ghi chú yêu cầu đặc biệt (Tùy chọn)
                    </label>
                    <input
                      type="text"
                      value={note}
                      onChange={(e) => setNote(e.target.value)}
                      placeholder="VD: Suất ăn chay, có người lớn tuổi, phòng tầng thấp..."
                      className="w-full rounded-xl border border-[#e7e0d3] bg-[#FBF8F2]/60 px-3.5 py-2.5 text-sm text-stone-900 focus:bg-white focus:outline-none focus:border-[#E2603F]"
                    />
                  </div>
                </div>
              </section>

              {/* Step 2 - Card 2: Passenger Details + 1-Tap Saved Passengers */}
              <section className="rounded-3xl border border-[#e7e0d3] bg-white p-6 sm:p-8 shadow-sm space-y-5">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div className="flex items-center gap-3">
                    <span className="w-8 h-8 rounded-full bg-[#0D2B2B] text-[#D4A24C] font-extrabold text-sm flex items-center justify-center">
                      2
                    </span>
                    <h2 className="text-lg sm:text-xl font-extrabold text-stone-900">
                      Hành khách ({passengers.length})
                    </h2>
                  </div>

                  <button
                    type="button"
                    onClick={applyContactToFirstAdult}
                    className="inline-flex items-center gap-1.5 text-xs font-bold text-[#0D2B2B] hover:text-[#E2603F] bg-[#FBF8F2] border border-[#e7e0d3] px-3 py-1.5 rounded-xl transition-colors"
                  >
                    <UserCheck size={14} className="text-[#E2603F]" />
                    Điền người liên hệ vào Hành khách 1
                  </button>
                </div>

                {/* 1-Tap Saved Passengers Notebook Picker */}
                {savedPassengers.length > 0 && (
                  <div className="rounded-2xl bg-[#FBF8F2] border border-[#D4A24C]/40 p-4 space-y-2.5">
                    <div className="flex items-center justify-between gap-2">
                      <p className="text-xs font-extrabold text-[#0D2B2B] flex items-center gap-1.5">
                        <Sparkles size={14} className="text-[#D4A24C]" />
                        Chọn 1 chạm từ Sổ tay hành khách của bạn
                      </p>
                      <Link
                        href="/account/profile"
                        className="text-[11px] font-bold text-[#E2603F] hover:underline"
                      >
                        Quản lý sổ tay →
                      </Link>
                    </div>
                    <div className="flex flex-wrap gap-2">
                      {savedPassengers.map((sp) => {
                        const selected = assignedSavedIds.has(sp.id);
                        return (
                          <button
                            key={sp.id}
                            type="button"
                            onClick={() => handleApplySavedPassenger(sp)}
                            className={`inline-flex items-center gap-1.5 rounded-xl border px-3 py-1.5 text-xs font-semibold transition-all ${
                              selected
                                ? "bg-[#0D2B2B] text-white border-[#0D2B2B]"
                                : "bg-white text-stone-800 border-[#e7e0d3] hover:border-[#E2603F]"
                            }`}
                          >
                            {selected && <Check size={12} className="text-[#D4A24C]" />}
                            <span>{sp.fullName}</span>
                            {sp.relationship && (
                              <span
                                className={`text-[10px] px-1.5 py-0.2 rounded ${
                                  selected
                                    ? "bg-white/15 text-[#D4A24C]"
                                    : "bg-[#FBF8F2] text-stone-500"
                                }`}
                              >
                                {sp.relationship}
                              </span>
                            )}
                            {sp.idCardNumber && (
                              <span className="text-[10px] opacity-70 font-mono">
                                {maskIdCard(sp.idCardNumber)}
                              </span>
                            )}
                          </button>
                        );
                      })}
                    </div>
                  </div>
                )}

                {/* Individual Passenger Cards */}
                <div className="space-y-4">
                  {passengers.map((p, idx) => {
                    const meta = PASSENGER_BADGE[p.passengerType];
                    return (
                      <div
                        key={idx}
                        className="rounded-2xl border border-[#e7e0d3] bg-[#FBF8F2]/60 p-5 space-y-4"
                      >
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <div className="flex items-center gap-2.5">
                            <span className="text-xs font-extrabold uppercase tracking-wider text-[#0D2B2B]">
                              Hành khách {idx + 1}
                            </span>
                            <span
                              className={`text-[10px] font-extrabold px-2.5 py-0.5 rounded-full border ${meta.badgeClass}`}
                            >
                              {meta.label}
                            </span>
                          </div>
                          <span className="text-[11px] text-stone-500">{meta.ageNote}</span>
                        </div>

                        <div className="grid grid-cols-1 sm:grid-cols-12 gap-3.5">
                          <div className="sm:col-span-6">
                            <label className="block text-[11px] font-extrabold uppercase tracking-wider text-stone-600 mb-1">
                              Họ và tên <span className="text-[#E2603F]">*</span>
                            </label>
                            <input
                              type="text"
                              required
                              value={p.fullName}
                              onChange={(e) => updatePassenger(idx, { fullName: e.target.value })}
                              placeholder="VD: Nguyễn Văn A"
                              className="w-full rounded-xl border border-[#e7e0d3] bg-white px-3.5 py-2.5 text-sm text-stone-900 focus:outline-none focus:border-[#E2603F]"
                            />
                          </div>

                          <div className="sm:col-span-3">
                            <label className="block text-[11px] font-extrabold uppercase tracking-wider text-stone-600 mb-1">
                              Giới tính
                            </label>
                            <select
                              value={p.gender || "MALE"}
                              onChange={(e) => updatePassenger(idx, { gender: e.target.value })}
                              className="w-full rounded-xl border border-[#e7e0d3] bg-white px-3 py-2.5 text-sm text-stone-900 focus:outline-none focus:border-[#E2603F]"
                            >
                              <option value="MALE">Nam</option>
                              <option value="FEMALE">Nữ</option>
                              <option value="OTHER">Khác</option>
                            </select>
                          </div>

                          <div className="sm:col-span-3">
                            <label className="block text-[11px] font-extrabold uppercase tracking-wider text-stone-600 mb-1">
                              Ngày sinh
                            </label>
                            <input
                              type="date"
                              value={p.dateOfBirth || ""}
                              onChange={(e) => updatePassenger(idx, { dateOfBirth: e.target.value })}
                              className="w-full rounded-xl border border-[#e7e0d3] bg-white px-3 py-2.5 text-sm text-stone-900 focus:outline-none focus:border-[#E2603F]"
                            />
                          </div>

                          {p.passengerType !== "INFANT" && (
                            <div className="sm:col-span-6">
                              <label className="block text-[11px] font-extrabold uppercase tracking-wider text-stone-600 mb-1">
                                CCCD / Hộ chiếu
                              </label>
                              <input
                                type="text"
                                value={p.idCardNumber || ""}
                                onChange={(e) =>
                                  updatePassenger(idx, { idCardNumber: e.target.value })
                                }
                                placeholder="Nhập số CCCD hoặc Passport"
                                className="w-full rounded-xl border border-[#e7e0d3] bg-white px-3.5 py-2.5 text-sm text-stone-900 focus:outline-none focus:border-[#E2603F]"
                              />
                            </div>
                          )}

                          <div
                            className={
                              p.passengerType !== "INFANT" ? "sm:col-span-6" : "sm:col-span-12"
                            }
                          >
                            <label className="block text-[11px] font-extrabold uppercase tracking-wider text-stone-600 mb-1">
                              Quốc tịch
                            </label>
                            <input
                              type="text"
                              value={p.nationality ?? "Việt Nam"}
                              onChange={(e) =>
                                updatePassenger(idx, { nationality: e.target.value })
                              }
                              placeholder="Nhập quốc tịch..."
                              className="w-full rounded-xl border border-[#e7e0d3] bg-white px-3.5 py-2.5 text-sm text-stone-900 focus:outline-none focus:border-[#E2603F]"
                            />
                          </div>
                        </div>
                      </div>
                    );
                  })}
                </div>

                {/* Auto-save to Saved Passengers Notebook checkbox */}
                <label className="flex items-start gap-2.5 rounded-2xl bg-[#FBF8F2] border border-[#e7e0d3] p-4 cursor-pointer select-none">
                  <input
                    type="checkbox"
                    checked={saveToDirectory}
                    onChange={(e) => setSaveToDirectory(e.target.checked)}
                    className="mt-0.5 h-4 w-4 rounded border-[#e7e0d3] accent-[#E2603F]"
                  />
                  <div className="text-xs">
                    <span className="font-bold text-stone-800 flex items-center gap-1.5">
                      <BookmarkCheck size={14} className="text-[#0D2B2B]" />
                      Lưu danh sách hành khách vào Sổ tay tài khoản
                    </span>
                    <span className="text-stone-500 block mt-0.5">
                      Giúp lần đặt tour tiếp theo của gia đình / người thân chỉ cần chọn 1 chạm, không phải nhập lại.
                    </span>
                  </div>
                </label>

                {/* Step 2 Navigation Buttons */}
                <div className="pt-2 flex flex-col-reverse sm:flex-row items-center justify-between gap-3">
                  <button
                    type="button"
                    onClick={() => setStep(1)}
                    className="w-full sm:w-auto inline-flex items-center justify-center gap-2 rounded-2xl border border-[#e7e0d3] bg-white hover:bg-[#FBF8F2] text-stone-700 font-bold text-sm px-6 py-3.5 transition-colors"
                  >
                    <ArrowLeft size={16} /> Quay lại chọn dịch vụ
                  </button>

                  <button
                    type="submit"
                    disabled={submitting}
                    className="w-full sm:w-auto inline-flex items-center justify-center gap-2 bg-[#E2603F] hover:bg-[#d55333] text-white font-extrabold text-sm px-8 py-3.5 rounded-2xl shadow-lg shadow-[#E2603F]/30 transition-all disabled:opacity-50"
                  >
                    {submitting ? (
                      <span>Đang giữ chỗ &amp; tạo đơn...</span>
                    ) : (
                      <>
                        <span>Tiếp tục thanh toán</span>
                        <ArrowRight size={17} />
                      </>
                    )}
                  </button>
                </div>
              </section>
            </form>
          )}
        </div>

        {/* Right Column: Sticky Tour & Price Summary */}
        <div className="lg:col-span-4">
          <BookingSummaryCard
            tour={tour}
            schedule={schedule}
            adultCount={adultCount}
            childCount={childCount}
            infantCount={infantCount}
          />
        </div>
      </div>
    </div>
  );
}

export default function BookTourPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  return (
    <Suspense
      fallback={
        <div className="mx-auto max-w-6xl px-4 py-24 text-center text-stone-500">
          Đang tải trang đặt tour...
        </div>
      }
    >
      <BookTourContent id={id} />
    </Suspense>
  );
}
