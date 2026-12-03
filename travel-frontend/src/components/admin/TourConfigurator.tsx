"use client";

import { useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  ArrowLeft,
  ArrowUp,
  ArrowDown,
  Building2,
  Calendar,
  Check,
  ChevronDown,
  ExternalLink,
  FileText,
  Image as ImageIcon,
  Loader2,
  MapPin,
  Pencil,
  Plus,
  Save,
  Star,
  Trash2,
  Utensils,
} from "lucide-react";
import { tourService } from "@/lib/services/tour-service";
import { adminService } from "@/lib/services/admin-service";
import {
  CreateItineraryRequest,
  DestinationVm,
  TourDetailVm,
  TourImageVm,
  TourScheduleVm,
  TourStatus,
  UserVm,
} from "@/lib/types";
import { formatCurrency, formatDateTime } from "@/lib/format";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { TourLocationMap } from "@/components/tours/TourLocationMap";
import { useToast } from "@/lib/toast-context";
import { ApiError } from "@/lib/api-client";

type ConfigTab = "info" | "itinerary" | "logistics" | "schedules";

interface TourConfiguratorProps {
  mode: "create" | "edit";
  tourId?: string;
}

const MEAL_OPTIONS = [
  { key: "sáng", label: "Ăn sáng" },
  { key: "trưa", label: "Ăn trưa" },
  { key: "tối", label: "Ăn tối" },
];

function extractMealsFromTitle(rawTitle: string): { baseTitle: string; meals: string[] } {
  const match = rawTitle.match(/\(([^)]*(?:ăn|bữa|sáng|trưa|tối)[^)]*)\)\s*$/i);
  if (!match) {
    return { baseTitle: rawTitle, meals: [] };
  }
  const baseTitle = rawTitle.slice(0, match.index).trim();
  const mealText = match[1].toLowerCase();
  const meals = MEAL_OPTIONS.filter((m) => mealText.includes(m.key)).map((m) => m.key);
  return { baseTitle, meals };
}

function buildTitleWithMeals(baseTitle: string, meals: string[]): string {
  const clean = baseTitle.trim();
  if (!clean || meals.length === 0) return clean;
  const ordered = MEAL_OPTIONS.filter((m) => meals.includes(m.key)).map((m) => m.key);
  if (ordered.length === 0) return clean;
  return `${clean} (Ăn ${ordered.join(", ")})`;
}

function toDatetimeLocalValue(iso?: string): string {
  if (!iso) return "";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return "";
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(
    d.getMinutes()
  )}`;
}

export function TourConfigurator({ mode, tourId }: TourConfiguratorProps) {
  const router = useRouter();
  const { notify } = useToast();

  const [activeTab, setActiveTab] = useState<ConfigTab>("info");
  const [loading, setLoading] = useState(mode === "edit");
  const [saving, setSaving] = useState(false);

  const [destinations, setDestinations] = useState<DestinationVm[]>([]);
  const [guides, setGuides] = useState<UserVm[]>([]);
  const [assigningGuideSchId, setAssigningGuideSchId] = useState<string | null>(null);
  const [tour, setTour] = useState<TourDetailVm | null>(null);

  // Tab 1: General Info & Gallery
  const [code, setCode] = useState("");
  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [duration, setDuration] = useState("3 Ngày 2 Đêm");
  const [status, setStatus] = useState<TourStatus>("PUBLISHED");
  const [selectedDestIds, setSelectedDestIds] = useState<string[]>([]);
  const [imageUrl, setImageUrl] = useState("");
  const [images, setImages] = useState<TourImageVm[]>([]);

  // Tab 2: Daily Itineraries
  const [itineraries, setItineraries] = useState<CreateItineraryRequest[]>([
    { dayNumber: 1, title: "", content: "" },
  ]);
  const [collapsedDays, setCollapsedDays] = useState<Record<number, boolean>>({});

  // Tab 3: Departure, Transport, Hotel, Pickup/Dropoff, Policies & Map
  const [departureLocation, setDepartureLocation] = useState("Hà Nội");
  const [transportation, setTransportation] = useState("Xe du lịch đời mới");
  const [hotelName, setHotelName] = useState("");
  const [hotelStarRating, setHotelStarRating] = useState<number>(4);
  const [pickupLocation, setPickupLocation] = useState("");
  const [dropoffLocation, setDropoffLocation] = useState("");
  const [mapLocation, setMapLocation] = useState("");
  const [includedServicesText, setIncludedServicesText] = useState("");
  const [excludedServicesText, setExcludedServicesText] = useState("");

  // Tab 4: Schedules
  const [schedules, setSchedules] = useState<TourScheduleVm[]>([]);
  const [showAddSchedule, setShowAddSchedule] = useState(false);
  const [newSch, setNewSch] = useState({
    departureTime: "",
    arrivalTime: "",
    priceAdult: "",
    priceChild: "",
    totalSeats: "30",
  });
  const [editingSchId, setEditingSchId] = useState<string | null>(null);
  const [editSch, setEditSch] = useState({
    departureTime: "",
    arrivalTime: "",
    priceAdult: "",
    priceChild: "",
    totalSeats: "",
  });
  const [savingSchedule, setSavingSchedule] = useState(false);

  useEffect(() => {
    loadInitialData();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [mode, tourId]);

  async function loadInitialData() {
    if (mode === "edit") setLoading(true);
    try {
      const [destList, guidesPage] = await Promise.all([
        tourService.listDestinations().catch(() => []),
        adminService.getUsers({ role: "ROLE_GUIDE", status: "ACTIVE", page: 0, size: 50 }).catch(() => null),
      ]);
      setDestinations(destList || []);
      setGuides(guidesPage?.content ?? []);

      if (mode === "edit" && tourId) {
        const data = await tourService.getById(tourId);
        applyTourData(data);
      }
    } catch (err: unknown) {
      notify("error", err instanceof Error ? err.message : "Không thể tải dữ liệu tour.");
    } finally {
      setLoading(false);
    }
  }

  function applyTourData(data: TourDetailVm) {
    setTour(data);
    setCode(data.code || "");
    setTitle(data.title || "");
    setDescription(data.description || "");
    setDuration(data.duration || "3 Ngày 2 Đêm");
    setStatus(data.status || "PUBLISHED");
    setSelectedDestIds((data.destinations || []).map((d) => d.id));
    setImageUrl(data.imageUrl || "");

    if (data.images && data.images.length > 0) {
      setImages(
        [...data.images]
          .sort((a, b) => (a.displayOrder ?? 0) - (b.displayOrder ?? 0))
          .map((img, idx) => ({
            ...img,
            displayOrder: img.displayOrder ?? idx,
          }))
      );
    } else if (data.imageUrl) {
      setImages([
        {
          imageUrl: data.imageUrl,
          caption: data.title,
          isPrimary: true,
          displayOrder: 0,
        },
      ]);
    } else {
      setImages([]);
    }

    const sortedItineraries = [...(data.itineraries || [])].sort(
      (a, b) => a.dayNumber - b.dayNumber
    );
    setItineraries(
      sortedItineraries.length > 0
        ? sortedItineraries.map((it, idx) => ({
            dayNumber: idx + 1,
            title: it.title,
            content: it.content,
          }))
        : [{ dayNumber: 1, title: "", content: "" }]
    );

    setDepartureLocation(data.departureLocation || "Hà Nội");
    setTransportation(data.transportation || "Xe du lịch đời mới");
    setHotelName(data.hotelName || "");
    setHotelStarRating(data.hotelStarRating ?? 4);
    setPickupLocation(data.pickupLocation || "");
    setDropoffLocation(data.dropoffLocation || "");
    setMapLocation(data.mapLocation || "");
    setIncludedServicesText((data.includedServices || []).join("\n"));
    setExcludedServicesText((data.excludedServices || []).join("\n"));
    setSchedules(data.schedules || []);
  }

  // Destination multi-select helper
  function toggleDestination(destId: string) {
    const exists = selectedDestIds.includes(destId);
    if (!exists && !imageUrl.trim() && images.length === 0) {
      const dest = destinations.find((d) => d.id === destId);
      if (dest?.imageUrl) {
        setImageUrl(dest.imageUrl);
      }
    }
    setSelectedDestIds((prev) =>
      prev.includes(destId) ? prev.filter((id) => id !== destId) : [...prev, destId]
    );
  }

  // Image Gallery helpers
  function addGalleryImage() {
    setImages((prev) => [
      ...prev,
      {
        imageUrl: "",
        caption: "",
        isPrimary: prev.length === 0,
        displayOrder: prev.length,
      },
    ]);
  }

  function updateGalleryImage(index: number, patch: Partial<TourImageVm>) {
    setImages((prev) => {
      const updated = prev.map((img, i) => (i === index ? { ...img, ...patch } : img));
      if (patch.isPrimary) {
        return updated.map((img, i) => ({ ...img, isPrimary: i === index }));
      }
      return updated;
    });
  }

  function removeGalleryImage(index: number) {
    setImages((prev) => {
      const updated = prev.filter((_, i) => i !== index);
      const needsPrimary = updated.length > 0 && !updated.some((img) => img.isPrimary);
      return updated.map((img, idx) => ({
        ...img,
        isPrimary: needsPrimary ? idx === 0 : img.isPrimary,
        displayOrder: idx,
      }));
    });
  }

  // Daily Itinerary helpers
  function addDay() {
    setItineraries((prev) => [
      ...prev,
      { dayNumber: prev.length + 1, title: "", content: "" },
    ]);
  }

  function updateDay(index: number, patch: Partial<CreateItineraryRequest>) {
    setItineraries((prev) =>
      prev.map((it, i) => (i === index ? { ...it, ...patch } : it))
    );
  }

  function toggleDayMeal(index: number, mealKey: string) {
    const current = itineraries[index];
    const { baseTitle, meals } = extractMealsFromTitle(current.title);
    const nextMeals = meals.includes(mealKey)
      ? meals.filter((m) => m !== mealKey)
      : [...meals, mealKey];
    updateDay(index, {
      title: buildTitleWithMeals(baseTitle || `Ngày ${index + 1}`, nextMeals),
    });
  }

  function moveDay(index: number, direction: -1 | 1) {
    const target = index + direction;
    if (target < 0 || target >= itineraries.length) return;
    setItineraries((prev) => {
      const copy = [...prev];
      const temp = copy[index];
      copy[index] = copy[target];
      copy[target] = temp;
      return copy.map((it, idx) => ({ ...it, dayNumber: idx + 1 }));
    });
  }

  function removeDay(index: number) {
    if (itineraries.length <= 1) {
      notify("error", "Tour cần có ít nhất 1 ngày lịch trình.");
      return;
    }
    setItineraries((prev) =>
      prev
        .filter((_, i) => i !== index)
        .map((it, idx) => ({ ...it, dayNumber: idx + 1 }))
    );
  }

  // Live map destination query preview
  const liveDestinationQuery = useMemo(() => {
    if (mapLocation.trim()) return mapLocation.trim();
    const matchedDests = destinations.filter((d) => selectedDestIds.includes(d.id));
    if (matchedDests.length > 0) {
      return `${matchedDests[0].name}, ${matchedDests[0].city}, Việt Nam`;
    }
    return title || "Việt Nam";
  }, [mapLocation, destinations, selectedDestIds, title]);

  // Save entire tour (Info + Gallery + Itineraries + Logistics/Map)
  async function handleSaveTour(e?: React.FormEvent) {
    if (e) e.preventDefault();

    if (mode === "create" && !code.trim()) {
      setActiveTab("info");
      notify("error", "Vui lòng nhập mã tour.");
      return;
    }
    if (title.trim().length < 10) {
      setActiveTab("info");
      notify("error", "Tên tour phải có ít nhất 10 ký tự.");
      return;
    }
    if (!description.trim()) {
      setActiveTab("info");
      notify("error", "Vui lòng nhập mô tả tour.");
      return;
    }

    const validItineraries = itineraries
      .filter((it) => it.title.trim().length >= 3 && it.content.trim().length > 0)
      .map((it, idx) => ({
        dayNumber: idx + 1,
        title: it.title.trim(),
        content: it.content.trim(),
      }));

    if (validItineraries.length === 0) {
      setActiveTab("itinerary");
      notify("error", "Vui lòng nhập ít nhất 1 ngày lịch trình (tiêu đề tối thiểu 3 ký tự và có nội dung).");
      return;
    }

    const validImages = images
      .filter((img) => img.imageUrl.trim().length > 0)
      .map((img, idx, arr) => ({
        imageUrl: img.imageUrl.trim(),
        caption: img.caption?.trim() || "",
        displayOrder: idx,
        isPrimary: Boolean(img.isPrimary || (idx === 0 && !arr.some((i) => i.isPrimary))),
      }));

    const primaryImg = validImages.find((img) => img.isPrimary) || validImages[0];
    const mainImageUrl = primaryImg?.imageUrl || imageUrl.trim() || undefined;

    const parsedIncluded = includedServicesText
      .split(/\r?\n/)
      .map((s) => s.trim())
      .filter(Boolean);
    const parsedExcluded = excludedServicesText
      .split(/\r?\n/)
      .map((s) => s.trim())
      .filter(Boolean);

    setSaving(true);
    try {
      if (mode === "create") {
        const created = await tourService.create({
          code: code.trim().toUpperCase(),
          title: title.trim(),
          description: description.trim(),
          duration: duration.trim() || undefined,
          departureLocation: departureLocation.trim() || undefined,
          transportation: transportation.trim() || undefined,
          status,
          imageUrl: mainImageUrl,
          hotelName: hotelName.trim() || undefined,
          hotelStarRating,
          pickupLocation: pickupLocation.trim() || undefined,
          dropoffLocation: dropoffLocation.trim() || undefined,
          mapLocation: mapLocation.trim() || undefined,
          includedServices: parsedIncluded.length > 0 ? parsedIncluded : undefined,
          excludedServices: parsedExcluded.length > 0 ? parsedExcluded : undefined,
          destinationIds: selectedDestIds,
          images: validImages,
          itineraries: validItineraries,
        });
        notify("success", "Đã tạo tour mới thành công! Bạn có thể thêm lịch khởi hành ngay.");
        router.push(`/admin/tours/${created.tourId}`);
      } else if (tourId) {
        const updated = await tourService.update(tourId, {
          title: title.trim(),
          description: description.trim(),
          duration: duration.trim() || undefined,
          departureLocation: departureLocation.trim() || undefined,
          transportation: transportation.trim() || undefined,
          status,
          imageUrl: mainImageUrl,
          hotelName: hotelName.trim() || undefined,
          hotelStarRating,
          pickupLocation: pickupLocation.trim() || undefined,
          dropoffLocation: dropoffLocation.trim() || undefined,
          mapLocation: mapLocation.trim() || undefined,
          includedServices: parsedIncluded,
          excludedServices: parsedExcluded,
          destinationIds: selectedDestIds,
          images: validImages,
          itineraries: validItineraries,
        });
        applyTourData(updated);
        notify("success", "Đã lưu toàn bộ cấu hình tour thành công!");
      }
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Không thể lưu thông tin tour, vui lòng thử lại.");
    } finally {
      setSaving(false);
    }
  }

  // Schedule actions
  async function handleAddSchedule(e: React.FormEvent) {
    e.preventDefault();
    if (!tourId) return;
    const dep = new Date(newSch.departureTime);
    const arr = new Date(newSch.arrivalTime);
    if (Number.isNaN(dep.getTime()) || Number.isNaN(arr.getTime()) || arr <= dep) {
      notify("error", "Thời gian kết thúc phải sau thời gian khởi hành.");
      return;
    }
    setSavingSchedule(true);
    try {
      const created = await tourService.addSchedule(tourId, {
        departureTime: dep.toISOString(),
        arrivalTime: arr.toISOString(),
        priceAdult: Number(newSch.priceAdult),
        priceChild: Number(newSch.priceChild),
        totalSeats: Number(newSch.totalSeats),
      });
      setSchedules((prev) => [...prev, created]);
      setNewSch({ departureTime: "", arrivalTime: "", priceAdult: "", priceChild: "", totalSeats: "30" });
      setShowAddSchedule(false);
      notify("success", "Đã thêm lịch khởi hành mới.");
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Thêm lịch khởi hành thất bại.");
    } finally {
      setSavingSchedule(false);
    }
  }

  function startEditSchedule(sch: TourScheduleVm) {
    setEditingSchId(sch.id);
    setEditSch({
      departureTime: toDatetimeLocalValue(sch.departureTime),
      arrivalTime: toDatetimeLocalValue(sch.arrivalTime),
      priceAdult: String(sch.priceAdult),
      priceChild: String(sch.priceChild),
      totalSeats: String(sch.totalSeats),
    });
  }

  async function handleSaveScheduleEdit(scheduleId: string) {
    if (!tourId) return;
    const dep = new Date(editSch.departureTime);
    const arr = new Date(editSch.arrivalTime);
    if (Number.isNaN(dep.getTime()) || Number.isNaN(arr.getTime()) || arr <= dep) {
      notify("error", "Thời gian kết thúc phải sau thời gian khởi hành.");
      return;
    }
    setSavingSchedule(true);
    try {
      const updated = await tourService.updateSchedule(tourId, scheduleId, {
        departureTime: dep.toISOString(),
        arrivalTime: arr.toISOString(),
        priceAdult: Number(editSch.priceAdult),
        priceChild: Number(editSch.priceChild),
        totalSeats: Number(editSch.totalSeats),
      });
      setSchedules((prev) => prev.map((s) => (s.id === scheduleId ? updated : s)));
      setEditingSchId(null);
      notify("success", "Đã cập nhật lịch khởi hành.");
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Cập nhật lịch khởi hành thất bại.");
    } finally {
      setSavingSchedule(false);
    }
  }

  async function handleAssignGuide(scheduleId: string, guideId: string) {
    if (!tourId) return;
    setAssigningGuideSchId(scheduleId);
    try {
      const updated = await tourService.assignGuide(tourId, scheduleId, guideId || null);
      setSchedules((prev) => prev.map((s) => (s.id === scheduleId ? updated : s)));
      notify("success", guideId ? "Đã phân công hướng dẫn viên cho lịch khởi hành." : "Đã gỡ phân công hướng dẫn viên.");
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Không thể phân công hướng dẫn viên.");
    } finally {
      setAssigningGuideSchId(null);
    }
  }

  async function handleDeleteSchedule(scheduleId: string) {
    if (!tourId) return;
    if (!window.confirm("Bạn có chắc muốn xóa lịch khởi hành này không?")) return;
    try {
      await tourService.deleteSchedule(tourId, scheduleId);
      setSchedules((prev) => prev.filter((s) => s.id !== scheduleId));
      notify("success", "Đã xóa lịch khởi hành.");
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Không thể xóa lịch khởi hành này.");
    }
  }

  if (loading) {
    return (
      <div className="bg-white rounded-3xl border border-slate-200 p-16 text-center text-slate-500">
        <Loader2 size={28} className="animate-spin mx-auto mb-3 text-teal-600" />
        Đang tải cấu hình tour...
      </div>
    );
  }

  const tabs: { id: ConfigTab; label: string; icon: React.ComponentType<{ size?: number; className?: string }>; badge?: number }[] = [
    { id: "info", label: "Thông tin & Ảnh", icon: FileText },
    { id: "itinerary", label: "Lịch trình theo ngày", icon: Calendar, badge: itineraries.length },
    { id: "logistics", label: "Khách sạn, Đón trả & Bản đồ", icon: Building2 },
    ...(mode === "edit"
      ? [{ id: "schedules" as ConfigTab, label: "Lịch khởi hành & Giá vé", icon: MapPin, badge: schedules.length }]
      : []),
  ];

  return (
    <div className="space-y-6">
      {/* Top Action Bar */}
      <div className="bg-white rounded-3xl border border-slate-200/80 p-5 sm:p-6 shadow-xs flex flex-col lg:flex-row lg:items-center justify-between gap-4">
        <div className="space-y-1.5">
          <Link
            href="/admin/tours"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500 hover:text-teal-700"
          >
            <ArrowLeft size={14} /> Quay lại danh sách Tour
          </Link>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-xl sm:text-2xl font-extrabold text-slate-900">
              {mode === "create" ? "Tạo Tour Du Lịch Mới" : title || "Cấu Hình Chi Tiết Tour"}
            </h1>
            {mode === "edit" && <StatusBadge status={status} />}
          </div>
          {mode === "edit" && tour && (
            <p className="text-xs text-slate-500">
              Mã tour nội bộ: <span className="font-mono font-semibold text-slate-700">{tour.code}</span>
            </p>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2.5 shrink-0">
          {mode === "edit" && tourId && (
            <Link
              href={`/tours/${tourId}`}
              target="_blank"
              className="inline-flex items-center gap-1.5 px-4 py-2.5 rounded-xl border border-slate-200 bg-slate-50 hover:bg-slate-100 text-slate-700 text-xs font-bold transition-colors"
            >
              <ExternalLink size={14} /> Xem trang khách hàng
            </Link>
          )}
          <button
            type="button"
            disabled={saving}
            onClick={() => handleSaveTour()}
            className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-gradient-to-r from-teal-600 to-emerald-600 hover:from-teal-500 hover:to-emerald-500 text-white text-xs font-bold shadow-md transition-all disabled:opacity-50"
          >
            {saving ? <Loader2 size={15} className="animate-spin" /> : <Save size={15} />}
            <span>{mode === "create" ? "Tạo Tour Mới" : "Lưu Cấu Hình Tour"}</span>
          </button>
        </div>
      </div>

      {/* Navigation Tabs */}
      <div className="bg-white rounded-2xl border border-slate-200/80 p-2 flex flex-wrap gap-2 shadow-xs">
        {tabs.map((tab) => {
          const Icon = tab.icon;
          const active = activeTab === tab.id;
          return (
            <button
              key={tab.id}
              type="button"
              onClick={() => setActiveTab(tab.id)}
              className={`inline-flex items-center gap-2 px-4 py-2.5 rounded-xl text-xs font-bold transition-all ${
                active
                  ? "bg-teal-600 text-white shadow-sm"
                  : "text-slate-600 hover:bg-slate-100 hover:text-slate-900"
              }`}
            >
              <Icon size={15} />
              <span>{tab.label}</span>
              {typeof tab.badge === "number" && (
                <span
                  className={`px-1.5 py-0.5 rounded-full text-[10px] font-extrabold ${
                    active ? "bg-white/20 text-white" : "bg-slate-200 text-slate-700"
                  }`}
                >
                  {tab.badge}
                </span>
              )}
            </button>
          );
        })}
      </div>

      {/* TAB 1: GENERAL INFO & GALLERY */}
      {activeTab === "info" && (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          <div className="lg:col-span-2 bg-white rounded-3xl border border-slate-200/80 p-6 space-y-5 shadow-xs">
            <h2 className="text-base font-bold text-slate-900 border-b border-slate-100 pb-3">
              Thông Tin Cơ Bản & Mô Tả Tour
            </h2>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs">
              {mode === "create" && (
                <div>
                  <label className="font-bold text-slate-700 block mb-1.5">
                    Mã Tour <span className="text-rose-500">*</span>
                  </label>
                  <input
                    required
                    value={code}
                    onChange={(e) => setCode(e.target.value.toUpperCase())}
                    placeholder="VD: TOUR-DN-3N2D"
                    className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 font-mono font-bold"
                  />
                </div>
              )}

              <div className={mode === "create" ? "" : "sm:col-span-2"}>
                <label className="font-bold text-slate-700 block mb-1.5">
                  Tên Tour <span className="text-rose-500">*</span>
                </label>
                <input
                  required
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  placeholder="VD: Tour Đà Nẵng - Bà Nà Hills - Hội An 3 Ngày 2 Đêm"
                  className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 font-bold text-sm"
                />
              </div>

              <div>
                <label className="font-bold text-slate-700 block mb-1.5">Thời Lượng</label>
                <input
                  value={duration}
                  onChange={(e) => setDuration(e.target.value)}
                  placeholder="VD: 3 Ngày 2 Đêm"
                  className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500"
                />
              </div>

              <div>
                <label className="font-bold text-slate-700 block mb-1.5">Trạng Thái Mở Bán</label>
                <select
                  value={status}
                  onChange={(e) => setStatus(e.target.value as TourStatus)}
                  className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 font-bold cursor-pointer"
                >
                  <option value="PUBLISHED">Đang mở bán</option>
                  <option value="DRAFT">Lưu bản nháp (Ẩn)</option>
                  <option value="ARCHIVED">Ngừng bán / Lưu trữ</option>
                </select>
              </div>
            </div>

            <div className="space-y-2 text-xs">
              <label className="font-bold text-slate-700 block">
                Điểm Đến Liên Kết (Có thể chọn nhiều điểm cho tour liên tuyến)
              </label>
              <div className="flex flex-wrap gap-2">
                {destinations.map((d) => {
                  const selected = selectedDestIds.includes(d.id);
                  return (
                    <button
                      key={d.id}
                      type="button"
                      onClick={() => toggleDestination(d.id)}
                      className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border text-xs font-semibold transition-all ${
                        selected
                          ? "bg-teal-50 border-teal-500 text-teal-800 shadow-xs"
                          : "bg-slate-50 border-slate-200 text-slate-600 hover:bg-slate-100"
                      }`}
                    >
                      {selected && <Check size={13} className="text-teal-600" />}
                      <span>
                        {d.city} ({d.name})
                      </span>
                    </button>
                  );
                })}
              </div>
            </div>

            <div className="space-y-1.5 text-xs">
              <label className="font-bold text-slate-700 block">
                Mô Tả Tổng Quan & Điểm Nổi Bật <span className="text-rose-500">*</span>
              </label>
              <p className="text-[11px] text-slate-500">
                Mẹo: Mỗi dòng có dạng <span className="font-semibold">Tiêu đề: Nội dung</span> sẽ tự động hiển thị thành danh sách điểm nổi bật trên trang khách hàng.
              </p>
              <textarea
                rows={7}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder={`Hành trình khám phá miền Trung tuyệt đẹp.\nKhám phá: Bà Nà Hills - Cầu Vàng - Phố cổ Hội An.\nLưu trú: Khách sạn 4 sao trung tâm kèm buffet sáng.`}
                className="w-full p-3 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 text-sm leading-relaxed"
              />
            </div>
          </div>

          {/* Right Column: Image Gallery */}
          <div className="bg-white rounded-3xl border border-slate-200/80 p-6 space-y-4 shadow-xs">
            <div className="flex items-center justify-between border-b border-slate-100 pb-3">
              <h2 className="text-base font-bold text-slate-900 flex items-center gap-2">
                <ImageIcon size={17} className="text-teal-600" />
                Thư Viện Ảnh ({images.length})
              </h2>
              <button
                type="button"
                onClick={addGalleryImage}
                className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-teal-50 hover:bg-teal-100 text-teal-700 text-xs font-bold"
              >
                <Plus size={13} /> Thêm ảnh
              </button>
            </div>

            <div className="space-y-2 text-xs">
              <label className="font-bold text-slate-700 block">Ảnh đại diện chính (Link ảnh)</label>
              <input
                value={imageUrl}
                onChange={(e) => setImageUrl(e.target.value)}
                placeholder="https://images.unsplash.com/..."
                className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 text-xs"
              />
            </div>

            {images.length > 0 && (
              <div className="space-y-2.5 max-h-[420px] overflow-y-auto pr-1">
                {images.map((img, idx) => (
                  <div key={idx} className="p-3 rounded-2xl border border-slate-200 bg-slate-50 space-y-2">
                    <div className="flex items-start gap-2.5">
                      {img.imageUrl ? (
                        <img
                          src={img.imageUrl}
                          alt={img.caption || `Ảnh ${idx + 1}`}
                          className="w-14 h-14 rounded-xl object-cover border border-slate-200 shrink-0"
                        />
                      ) : (
                        <div className="w-14 h-14 rounded-xl bg-slate-200/70 flex items-center justify-center text-slate-400 shrink-0">
                          <ImageIcon size={18} />
                        </div>
                      )}
                      <div className="flex-1 space-y-1.5 min-w-0">
                        <input
                          value={img.imageUrl}
                          onChange={(e) => updateGalleryImage(idx, { imageUrl: e.target.value })}
                          placeholder="Dán đường dẫn ảnh (https://...)"
                          className="w-full p-1.5 bg-white border border-slate-200 rounded-lg text-[11px]"
                        />
                        <input
                          value={img.caption || ""}
                          onChange={(e) => updateGalleryImage(idx, { caption: e.target.value })}
                          placeholder="Chú thích ảnh (VD: Cầu Vàng Bà Nà)"
                          className="w-full p-1.5 bg-white border border-slate-200 rounded-lg text-[11px]"
                        />
                      </div>
                    </div>
                    <div className="flex items-center justify-between pt-1">
                      <button
                        type="button"
                        onClick={() => updateGalleryImage(idx, { isPrimary: true })}
                        className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-[11px] font-bold border ${
                          img.isPrimary
                            ? "bg-amber-50 text-amber-700 border-amber-300"
                            : "bg-white text-slate-500 border-slate-200 hover:text-slate-700"
                        }`}
                      >
                        <Star size={11} className={img.isPrimary ? "fill-amber-500 text-amber-500" : ""} />
                        {img.isPrimary ? "Ảnh chính" : "Đặt làm ảnh chính"}
                      </button>
                      <button
                        type="button"
                        onClick={() => removeGalleryImage(idx)}
                        className="inline-flex items-center gap-1 px-2 py-1 rounded-lg text-[11px] font-semibold text-rose-600 hover:bg-rose-50"
                      >
                        <Trash2 size={12} /> Xóa
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {/* TAB 2: DAILY ITINERARY EDITOR */}
      {activeTab === "itinerary" && (
        <div className="bg-white rounded-3xl border border-slate-200/80 p-6 space-y-5 shadow-xs">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-slate-100 pb-4">
            <div>
              <h2 className="text-base font-bold text-slate-900">
                Lịch Trình Chi Tiết Theo Từng Ngày ({itineraries.length} ngày)
              </h2>
              <p className="text-xs text-slate-500 mt-0.5">
                Thêm, sửa, xóa hoặc sắp xếp thứ tự các ngày tham quan. Nhấn &ldquo;Lưu Cấu Hình Tour&rdquo; ở góc trên để áp dụng.
              </p>
            </div>
            <button
              type="button"
              onClick={addDay}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-teal-600 hover:bg-teal-700 text-white text-xs font-bold shadow-xs shrink-0"
            >
              <Plus size={15} /> Thêm Ngày Mới
            </button>
          </div>

          <div className="space-y-4">
            {itineraries.map((it, idx) => {
              const isCollapsed = !!collapsedDays[idx];
              const { meals } = extractMealsFromTitle(it.title);

              return (
                <div
                  key={idx}
                  className="rounded-2xl border border-slate-200 bg-slate-50/70 overflow-hidden"
                >
                  {/* Day Card Header */}
                  <div className="px-4 py-3 bg-white border-b border-slate-100 flex flex-wrap items-center justify-between gap-2">
                    <button
                      type="button"
                      onClick={() =>
                        setCollapsedDays((prev) => ({ ...prev, [idx]: !prev[idx] }))
                      }
                      className="flex items-center gap-2.5 text-left"
                    >
                      <span className="w-7 h-7 rounded-full bg-[#0D2B2B] text-[#D4A24C] text-xs font-extrabold flex items-center justify-center">
                        N{idx + 1}
                      </span>
                      <span className="font-bold text-sm text-slate-900">
                        Ngày {idx + 1}: {it.title || "(Chưa nhập tiêu đề)"}
                      </span>
                      <ChevronDown
                        size={16}
                        className={`text-slate-400 transition-transform ${
                          isCollapsed ? "-rotate-90" : ""
                        }`}
                      />
                    </button>

                    <div className="flex items-center gap-1">
                      <button
                        type="button"
                        disabled={idx === 0}
                        onClick={() => moveDay(idx, -1)}
                        title="Đưa lên trên"
                        className="p-1.5 rounded-lg border border-slate-200 bg-white text-slate-600 hover:bg-slate-100 disabled:opacity-30"
                      >
                        <ArrowUp size={13} />
                      </button>
                      <button
                        type="button"
                        disabled={idx === itineraries.length - 1}
                        onClick={() => moveDay(idx, 1)}
                        title="Đưa xuống dưới"
                        className="p-1.5 rounded-lg border border-slate-200 bg-white text-slate-600 hover:bg-slate-100 disabled:opacity-30"
                      >
                        <ArrowDown size={13} />
                      </button>
                      <button
                        type="button"
                        onClick={() => removeDay(idx)}
                        title="Xóa ngày này"
                        className="p-1.5 rounded-lg border border-rose-200 bg-rose-50 text-rose-600 hover:bg-rose-100"
                      >
                        <Trash2 size={13} />
                      </button>
                    </div>
                  </div>

                  {/* Day Card Body */}
                  {!isCollapsed && (
                    <div className="p-4 space-y-3 text-xs">
                      <div className="grid grid-cols-1 md:grid-cols-3 gap-3 items-end">
                        <div className="md:col-span-2">
                          <label className="font-bold text-slate-700 block mb-1">
                            Tiêu đề ngày {idx + 1} <span className="text-rose-500">*</span>
                          </label>
                          <input
                            value={it.title}
                            onChange={(e) => updateDay(idx, { title: e.target.value })}
                            placeholder="VD: Khám phá Bà Nà Hills - Cầu Vàng - Hội An"
                            className="w-full p-2.5 bg-white border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 font-semibold text-sm"
                          />
                        </div>

                        {/* Quick Meal Checkboxes */}
                        <div className="bg-white border border-slate-200 rounded-xl p-2.5">
                          <span className="text-[11px] font-bold text-slate-500 flex items-center gap-1 mb-1.5">
                            <Utensils size={12} className="text-[#D4A24C]" /> Bữa ăn trong ngày
                          </span>
                          <div className="flex flex-wrap gap-2">
                            {MEAL_OPTIONS.map((m) => (
                              <label
                                key={m.key}
                                className="inline-flex items-center gap-1 cursor-pointer text-xs font-medium text-slate-700"
                              >
                                <input
                                  type="checkbox"
                                  checked={meals.includes(m.key)}
                                  onChange={() => toggleDayMeal(idx, m.key)}
                                  className="rounded border-slate-300 text-teal-600 focus:ring-teal-500"
                                />
                                <span>{m.label}</span>
                              </label>
                            ))}
                          </div>
                        </div>
                      </div>

                      <div>
                        <div className="flex items-center justify-between mb-1">
                          <label className="font-bold text-slate-700">
                            Nội dung hoạt động chi tiết <span className="text-rose-500">*</span>
                          </label>
                          <button
                            type="button"
                            onClick={() => {
                              if (!it.content.trim()) {
                                updateDay(idx, {
                                  content:
                                    "Sáng: Xe và Hướng dẫn viên đón đoàn khởi hành tham quan...\nTrưa: Dùng bữa trưa tại nhà hàng địa phương, nhận phòng nghỉ ngơi.\nChiều: Tiếp tục tham quan các điểm nổi bật...\nTối: Tự do dạo phố và thưởng thức ẩm thực địa phương.",
                                });
                              }
                            }}
                            className="text-[11px] font-semibold text-teal-700 hover:underline"
                          >
                            + Chèn khung giờ mẫu (Sáng / Trưa / Chiều / Tối)
                          </button>
                        </div>
                        <textarea
                          rows={4}
                          value={it.content}
                          onChange={(e) => updateDay(idx, { content: e.target.value })}
                          placeholder="Sáng: Tham quan...&#10;Trưa: Dùng bữa tại nhà hàng...&#10;Chiều: Khám phá..."
                          className="w-full p-3 bg-white border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 text-sm leading-relaxed"
                        />
                      </div>
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* TAB 3: DEPARTURE, TRANSPORT, HOTEL, PICKUP/DROPOFF, POLICIES & LIVE MAP */}
      {activeTab === "logistics" && (
        <div className="grid grid-cols-1 xl:grid-cols-2 gap-6 items-start">
          {/* Form Inputs */}
          <div className="bg-white rounded-3xl border border-slate-200/80 p-6 space-y-4 shadow-xs text-xs">
            <h2 className="text-base font-bold text-slate-900 border-b border-slate-100 pb-3">
              Nơi Khởi Hành, Phương Tiện, Khách Sạn &amp; Chính Sách Dịch Vụ
            </h2>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="font-bold text-slate-700 block mb-1.5">
                  Nơi khởi hành (Thành phố xuất phát)
                </label>
                <input
                  list="departure-city-presets"
                  value={departureLocation}
                  onChange={(e) => setDepartureLocation(e.target.value)}
                  placeholder="VD: Hà Nội hoặc TP. Hồ Chí Minh"
                  className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 text-sm font-semibold"
                />
                <datalist id="departure-city-presets">
                  <option value="Hà Nội" />
                  <option value="TP. Hồ Chí Minh" />
                  <option value="Đà Nẵng" />
                  <option value="Hải Phòng" />
                  <option value="Cần Thơ" />
                  <option value="Nha Trang" />
                </datalist>
              </div>

              <div>
                <label className="font-bold text-slate-700 block mb-1.5">
                  Phương tiện di chuyển chính
                </label>
                <input
                  value={transportation}
                  onChange={(e) => setTransportation(e.target.value)}
                  placeholder="VD: Vietnam Airlines hoặc Xe du lịch đời mới"
                  className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 text-sm font-semibold"
                />
              </div>
            </div>

            <div className="flex flex-wrap gap-1.5">
              {[
                "Vietnam Airlines",
                "Vietjet Air",
                "Bamboo Airways",
                "Singapore Airlines & Malaysia Airlines",
                "Xe du lịch đời mới",
                "Du thuyền 5 sao & Xe du lịch",
              ].map((preset) => (
                <button
                  key={preset}
                  type="button"
                  onClick={() => setTransportation(preset)}
                  className={`px-2.5 py-1 rounded-lg border text-[11px] font-semibold transition-colors ${
                    transportation === preset
                      ? "bg-teal-600 text-white border-teal-600"
                      : "bg-slate-50 text-slate-600 border-slate-200 hover:border-teal-400"
                  }`}
                >
                  {preset}
                </button>
              ))}
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              <div className="sm:col-span-2">
                <label className="font-bold text-slate-700 block mb-1.5">Khách sạn lưu trú</label>
                <input
                  value={hotelName}
                  onChange={(e) => setHotelName(e.target.value)}
                  placeholder="VD: Khách sạn Mường Thanh Luxury Đà Nẵng"
                  className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 text-sm"
                />
              </div>
              <div>
                <label className="font-bold text-slate-700 block mb-1.5">Hạng sao</label>
                <select
                  value={hotelStarRating}
                  onChange={(e) => setHotelStarRating(Number(e.target.value))}
                  className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 text-sm font-semibold"
                >
                  <option value={3}>3 Sao</option>
                  <option value={4}>4 Sao</option>
                  <option value={5}>5 Sao</option>
                </select>
              </div>
            </div>

            <div>
              <label className="font-bold text-slate-700 block mb-1.5">Điểm tập trung đón khách</label>
              <input
                value={pickupLocation}
                onChange={(e) => setPickupLocation(e.target.value)}
                placeholder="VD: Rạp Xiếc TW Hà Nội / Sân bay Nội Bài (05:30)"
                className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 text-sm"
              />
            </div>

            <div>
              <label className="font-bold text-slate-700 block mb-1.5">Điểm trả khách</label>
              <input
                value={dropoffLocation}
                onChange={(e) => setDropoffLocation(e.target.value)}
                placeholder="VD: Sân bay Nội Bài / Điểm đón ban đầu"
                className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 text-sm"
              />
            </div>

            <div>
              <label className="font-bold text-slate-700 block mb-1.5">
                Địa điểm hiển thị trên Bản đồ (Điểm đến chính)
              </label>
              <input
                value={mapLocation}
                onChange={(e) => setMapLocation(e.target.value)}
                placeholder="VD: Cầu Rồng, Đà Nẵng, Việt Nam"
                className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 text-sm"
              />
              <p className="text-[11px] text-slate-500 mt-1">
                Bản đồ bên cạnh sẽ tự động cập nhật theo địa chỉ bạn nhập ở trên để bạn kiểm tra ngay trước khi lưu.
              </p>
            </div>

            <div className="grid grid-cols-1 gap-3 pt-2 border-t border-slate-100">
              <div>
                <label className="font-bold text-slate-700 block mb-1">
                  Dịch vụ bao gồm (Mỗi dòng 1 mục)
                </label>
                <textarea
                  rows={4}
                  value={includedServicesText}
                  onChange={(e) => setIncludedServicesText(e.target.value)}
                  placeholder="Vé máy bay khứ hồi Vietnam Airlines + 23kg hành lý ký gửi&#10;Khách sạn tiêu chuẩn 4 sao trung tâm..."
                  className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 text-xs leading-relaxed"
                />
              </div>

              <div>
                <label className="font-bold text-slate-700 block mb-1">
                  Dịch vụ chưa bao gồm (Mỗi dòng 1 mục)
                </label>
                <textarea
                  rows={3}
                  value={excludedServicesText}
                  onChange={(e) => setExcludedServicesText(e.target.value)}
                  placeholder="Phụ thu phòng đơn&#10;Chi phí cá nhân ngoài chương trình..."
                  className="w-full p-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:border-teal-500 text-xs leading-relaxed"
                />
              </div>
            </div>
          </div>

          {/* Live Map Preview */}
          <div className="space-y-2">
            <p className="text-xs font-bold uppercase tracking-wider text-teal-700 px-1">
              Xem trước bản đồ hiển thị trên trang khách hàng
            </p>
            <TourLocationMap
              title={title || "Xem trước vị trí tour"}
              destinationQuery={liveDestinationQuery}
              hotelName={hotelName || undefined}
              pickupLocation={pickupLocation || undefined}
              dropoffLocation={dropoffLocation || undefined}
            />
          </div>
        </div>
      )}

      {/* TAB 4: SCHEDULES & PRICING (EDIT MODE) */}
      {activeTab === "schedules" && mode === "edit" && (
        <div className="bg-white rounded-3xl border border-slate-200/80 p-6 space-y-5 shadow-xs">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-slate-100 pb-4">
            <div>
              <h2 className="text-base font-bold text-slate-900">
                Lịch Khởi Hành & Giá Vé ({schedules.length})
              </h2>
              <p className="text-xs text-slate-500 mt-0.5">
                Quản lý các đợt khởi hành, cập nhật giá người lớn / trẻ em và số chỗ mở bán.
              </p>
            </div>
            <button
              type="button"
              onClick={() => setShowAddSchedule((v) => !v)}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-teal-600 hover:bg-teal-700 text-white text-xs font-bold shadow-xs shrink-0"
            >
              <Plus size={15} /> {showAddSchedule ? "Đóng form thêm" : "Thêm Lịch Mới"}
            </button>
          </div>

          {showAddSchedule && (
            <form
              onSubmit={handleAddSchedule}
              className="rounded-2xl border border-teal-200 bg-teal-50/40 p-4 space-y-3 text-xs"
            >
              <h3 className="font-bold text-teal-900">Tạo lịch khởi hành mới</h3>
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3">
                <div>
                  <label className="font-semibold text-slate-700 block mb-1">Ngày giờ khởi hành</label>
                  <input
                    required
                    type="datetime-local"
                    value={newSch.departureTime}
                    onChange={(e) => setNewSch({ ...newSch, departureTime: e.target.value })}
                    className="w-full p-2 bg-white border border-slate-200 rounded-xl"
                  />
                </div>
                <div>
                  <label className="font-semibold text-slate-700 block mb-1">Ngày giờ kết thúc</label>
                  <input
                    required
                    type="datetime-local"
                    value={newSch.arrivalTime}
                    onChange={(e) => setNewSch({ ...newSch, arrivalTime: e.target.value })}
                    className="w-full p-2 bg-white border border-slate-200 rounded-xl"
                  />
                </div>
                <div>
                  <label className="font-semibold text-slate-700 block mb-1">Giá người lớn (VNĐ)</label>
                  <input
                    required
                    type="number"
                    min={1}
                    value={newSch.priceAdult}
                    onChange={(e) => setNewSch({ ...newSch, priceAdult: e.target.value })}
                    placeholder="4500000"
                    className="w-full p-2 bg-white border border-slate-200 rounded-xl font-bold"
                  />
                </div>
                <div>
                  <label className="font-semibold text-slate-700 block mb-1">Giá trẻ em (VNĐ)</label>
                  <input
                    required
                    type="number"
                    min={0}
                    value={newSch.priceChild}
                    onChange={(e) => setNewSch({ ...newSch, priceChild: e.target.value })}
                    placeholder="3150000"
                    className="w-full p-2 bg-white border border-slate-200 rounded-xl"
                  />
                </div>
                <div>
                  <label className="font-semibold text-slate-700 block mb-1">Tổng số chỗ</label>
                  <input
                    required
                    type="number"
                    min={1}
                    value={newSch.totalSeats}
                    onChange={(e) => setNewSch({ ...newSch, totalSeats: e.target.value })}
                    className="w-full p-2 bg-white border border-slate-200 rounded-xl font-bold"
                  />
                </div>
              </div>
              <div className="flex justify-end">
                <button
                  type="submit"
                  disabled={savingSchedule}
                  className="px-4 py-2 rounded-xl bg-teal-600 hover:bg-teal-700 text-white font-bold disabled:opacity-50"
                >
                  {savingSchedule ? "Đang lưu..." : "Lưu Lịch Khởi Hành"}
                </button>
              </div>
            </form>
          )}

          <div className="space-y-3">
            {schedules.length === 0 && (
              <p className="text-sm text-slate-400 text-center py-8">
                Tour này chưa có lịch khởi hành nào. Hãy bấm &ldquo;Thêm Lịch Mới&rdquo; ở trên.
              </p>
            )}

            {schedules.map((sch) => {
              const isEditing = editingSchId === sch.id;
              if (isEditing) {
                return (
                  <div
                    key={sch.id}
                    className="rounded-2xl border border-amber-300 bg-amber-50/40 p-4 space-y-3 text-xs"
                  >
                    <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3">
                      <div>
                        <label className="font-semibold text-slate-700 block mb-1">Khởi hành</label>
                        <input
                          type="datetime-local"
                          value={editSch.departureTime}
                          onChange={(e) => setEditSch({ ...editSch, departureTime: e.target.value })}
                          className="w-full p-2 bg-white border border-slate-200 rounded-xl"
                        />
                      </div>
                      <div>
                        <label className="font-semibold text-slate-700 block mb-1">Kết thúc</label>
                        <input
                          type="datetime-local"
                          value={editSch.arrivalTime}
                          onChange={(e) => setEditSch({ ...editSch, arrivalTime: e.target.value })}
                          className="w-full p-2 bg-white border border-slate-200 rounded-xl"
                        />
                      </div>
                      <div>
                        <label className="font-semibold text-slate-700 block mb-1">Giá người lớn</label>
                        <input
                          type="number"
                          value={editSch.priceAdult}
                          onChange={(e) => setEditSch({ ...editSch, priceAdult: e.target.value })}
                          className="w-full p-2 bg-white border border-slate-200 rounded-xl font-bold"
                        />
                      </div>
                      <div>
                        <label className="font-semibold text-slate-700 block mb-1">Giá trẻ em</label>
                        <input
                          type="number"
                          value={editSch.priceChild}
                          onChange={(e) => setEditSch({ ...editSch, priceChild: e.target.value })}
                          className="w-full p-2 bg-white border border-slate-200 rounded-xl"
                        />
                      </div>
                      <div>
                        <label className="font-semibold text-slate-700 block mb-1">Tổng số chỗ</label>
                        <input
                          type="number"
                          value={editSch.totalSeats}
                          onChange={(e) => setEditSch({ ...editSch, totalSeats: e.target.value })}
                          className="w-full p-2 bg-white border border-slate-200 rounded-xl font-bold"
                        />
                      </div>
                    </div>
                    <div className="flex justify-end gap-2">
                      <button
                        type="button"
                        onClick={() => setEditingSchId(null)}
                        className="px-3 py-1.5 rounded-lg border border-slate-200 bg-white text-slate-600 font-semibold"
                      >
                        Hủy
                      </button>
                      <button
                        type="button"
                        disabled={savingSchedule}
                        onClick={() => handleSaveScheduleEdit(sch.id)}
                        className="px-4 py-1.5 rounded-lg bg-amber-600 hover:bg-amber-700 text-white font-bold disabled:opacity-50"
                      >
                        {savingSchedule ? "Đang lưu..." : "Lưu thay đổi"}
                      </button>
                    </div>
                  </div>
                );
              }

              return (
                <div
                  key={sch.id}
                  className="rounded-2xl border border-slate-200 bg-slate-50/50 p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-xs"
                >
                  <div className="space-y-1">
                    <p className="font-bold text-slate-900 text-sm">
                      {formatDateTime(sch.departureTime)} → {formatDateTime(sch.arrivalTime)}
                    </p>
                    <div className="flex flex-wrap items-center gap-3 text-slate-600">
                      <span>
                        Người lớn:{" "}
                        <strong className="text-[#E2603F]">{formatCurrency(sch.priceAdult)}</strong>
                      </span>
                      <span>
                        Trẻ em: <strong>{formatCurrency(sch.priceChild)}</strong>
                      </span>
                      <span className="bg-teal-50 text-teal-700 px-2 py-0.5 rounded-full font-bold">
                        Còn {sch.availableSeats} / {sch.totalSeats} chỗ
                      </span>
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center gap-2 shrink-0">
                    <select
                      aria-label="Phân công hướng dẫn viên"
                      disabled={assigningGuideSchId === sch.id}
                      value={sch.assignedGuideId ?? ""}
                      onChange={(e) => handleAssignGuide(sch.id, e.target.value)}
                      className="px-2.5 py-1.5 rounded-lg border border-slate-200 bg-white text-slate-700 font-semibold focus:outline-none focus:border-teal-500 disabled:opacity-50"
                    >
                      <option value="">-- Chưa gán HDV --</option>
                      {guides.map((g) => (
                        <option key={g.userId} value={g.userId}>
                          HDV: {g.fullName || g.email}
                        </option>
                      ))}
                    </select>
                    <button
                      type="button"
                      onClick={() => startEditSchedule(sch)}
                      className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg border border-amber-200 bg-amber-50 hover:bg-amber-100 text-amber-700 font-bold"
                    >
                      <Pencil size={12} /> Sửa
                    </button>
                    <button
                      type="button"
                      onClick={() => handleDeleteSchedule(sch.id)}
                      className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg border border-rose-200 bg-rose-50 hover:bg-rose-100 text-rose-700 font-bold"
                    >
                      <Trash2 size={12} /> Xóa
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
