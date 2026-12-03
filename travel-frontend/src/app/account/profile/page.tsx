"use client";

import { useEffect, useState } from "react";
import Image from "next/image";
import { Edit3, Plus, Trash2, Users, X, ShieldCheck } from "lucide-react";
import { useAuth } from "@/lib/auth-context";
import { authService } from "@/lib/services/auth-service";
import { useToast } from "@/lib/toast-context";
import { ApiError } from "@/lib/api-client";
import { Button } from "@/components/ui/Button";
import { PassengerType, SavedPassengerRequest, SavedPassengerVm } from "@/lib/types";
import { formatDate } from "@/lib/format";

const PASSENGER_TYPE_LABEL: Record<PassengerType, string> = {
  ADULT: "Người lớn",
  CHILD: "Trẻ em",
  INFANT: "Em bé",
};

const EMPTY_SAVED_FORM: SavedPassengerRequest = {
  fullName: "",
  relationship: "Người thân",
  passengerType: "ADULT",
  gender: "MALE",
  dateOfBirth: "",
  idCardNumber: "",
  nationality: "Việt Nam",
};

export default function ProfilePage() {
  const { user, isLoading } = useAuth();

  if (isLoading) {
    return <div className="mx-auto max-w-4xl px-4 py-24 text-center text-stone-500">Đang tải hồ sơ...</div>;
  }

  if (!user) {
    return (
      <div className="mx-auto max-w-xl px-4 py-24 text-center space-y-4">
        <p className="text-lg font-bold text-stone-900">Không thể tải thông tin tài khoản</p>
        <p className="text-sm text-stone-500">Vui lòng đăng nhập lại để quản lý hồ sơ cá nhân.</p>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-5xl px-4 sm:px-6 py-10 space-y-10">
      <ProfileForm key={user.userId} user={user} />
      <SavedPassengersSection />
    </div>
  );
}

function ProfileForm({ user }: { user: NonNullable<ReturnType<typeof useAuth>["user"]> }) {
  const { refreshUser } = useAuth();
  const { notify } = useToast();

  const [form, setForm] = useState({
    fullName: user.fullName ?? "",
    phoneNumber: user.phoneNumber ?? "",
    dateOfBirth: user.dateOfBirth ?? "",
    emergencyContact: user.emergencyContact ?? "",
  });
  const [avatar, setAvatar] = useState<File | null>(null);
  const [avatarPreview, setAvatarPreview] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!avatar) {
      setAvatarPreview(null);
      return;
    }
    const url = URL.createObjectURL(avatar);
    setAvatarPreview(url);
    return () => URL.revokeObjectURL(url);
  }, [avatar]);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setSaving(true);
    try {
      await authService.updateProfile({
        fullName: form.fullName.trim() || undefined,
        phoneNumber: form.phoneNumber.trim() || undefined,
        dateOfBirth: form.dateOfBirth.trim() || undefined,
        emergencyContact: form.emergencyContact.trim() || undefined,
      });
      if (avatar) {
        await authService.uploadAvatar(avatar);
        setAvatar(null);
      }
      await refreshUser();
      notify("success", "Đã cập nhật hồ sơ cá nhân.");
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Không thể cập nhật hồ sơ.");
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="rounded-3xl border border-[#e7e0d3] bg-white p-6 sm:p-8 shadow-sm">
      <p className="text-xs uppercase tracking-[0.2em] text-[#E2603F] font-bold mb-1">Tài khoản</p>
      <h1 className="font-display text-2xl sm:text-3xl font-extrabold text-stone-900 mb-6">
        Hồ sơ cá nhân
      </h1>

      <div className="flex items-center gap-4 mb-6">
        <Image
          src={
            avatarPreview ||
            user.avatarUrl?.trim() ||
            `https://api.dicebear.com/9.x/initials/svg?seed=${encodeURIComponent(
              (user.fullName || user.email || "User").trim()
            )}`
          }
          alt="Avatar"
          width={64}
          height={64}
          unoptimized
          className="w-16 h-16 rounded-full object-cover border border-[#e7e0d3]"
        />
        <div className="space-y-1">
          <label className="text-sm font-semibold text-[#0D2B2B] hover:text-[#E2603F] cursor-pointer block">
            Đổi ảnh đại diện
            <input
              type="file"
              accept="image/jpeg,image/png,image/webp,image/gif"
              className="hidden"
              onChange={(e) => setAvatar(e.target.files?.[0] ?? null)}
            />
          </label>
          {avatar && (
            <p className="text-xs text-emerald-700 font-medium">
              Đã chọn: {avatar.name} (nhấn &quot;Lưu thay đổi hồ sơ&quot; để tải lên)
            </p>
          )}
        </div>
      </div>

      <form onSubmit={handleSubmit} className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        <div className="sm:col-span-2">
          <label className="text-xs font-semibold text-stone-500 mb-1 block">Email đăng nhập</label>
          <input
            disabled
            value={user.email}
            className="w-full rounded-xl border border-[#e7e0d3] px-4 py-2.5 text-sm bg-[#FBF8F2] text-stone-500"
          />
        </div>
        <div>
          <label className="text-xs font-semibold text-stone-600 mb-1 block">Họ và tên</label>
          <input
            value={form.fullName}
            onChange={(e) => setForm({ ...form, fullName: e.target.value })}
            className="w-full rounded-xl border border-[#e7e0d3] px-4 py-2.5 text-sm focus:outline-none focus:border-[#E2603F]"
          />
        </div>
        <div>
          <label className="text-xs font-semibold text-stone-600 mb-1 block">Số điện thoại</label>
          <input
            value={form.phoneNumber}
            onChange={(e) => setForm({ ...form, phoneNumber: e.target.value })}
            className="w-full rounded-xl border border-[#e7e0d3] px-4 py-2.5 text-sm focus:outline-none focus:border-[#E2603F]"
          />
        </div>
        <div>
          <label className="text-xs font-semibold text-stone-600 mb-1 block">Ngày sinh</label>
          <input
            type="date"
            value={form.dateOfBirth}
            onChange={(e) => setForm({ ...form, dateOfBirth: e.target.value })}
            className="w-full rounded-xl border border-[#e7e0d3] px-4 py-2.5 text-sm focus:outline-none focus:border-[#E2603F]"
          />
        </div>
        <div>
          <label className="text-xs font-semibold text-stone-600 mb-1 block">Liên hệ khẩn cấp</label>
          <input
            value={form.emergencyContact}
            onChange={(e) => setForm({ ...form, emergencyContact: e.target.value })}
            className="w-full rounded-xl border border-[#e7e0d3] px-4 py-2.5 text-sm focus:outline-none focus:border-[#E2603F]"
          />
        </div>
        <div className="sm:col-span-2 pt-2">
          <Button type="submit" loading={saving}>
            Lưu thay đổi hồ sơ
          </Button>
        </div>
      </form>
    </section>
  );
}

function SavedPassengersSection() {
  const { notify } = useToast();
  const [items, setItems] = useState<SavedPassengerVm[]>([]);
  const [loading, setLoading] = useState(true);
  const [editingId, setEditingId] = useState<string | "new" | null>(null);
  const [form, setForm] = useState<SavedPassengerRequest>(EMPTY_SAVED_FORM);
  const [saving, setSaving] = useState(false);

  async function reload() {
    setLoading(true);
    try {
      const list = await authService.getSavedPassengers();
      setItems(list || []);
    } catch {
      setItems([]);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    let active = true;
    authService
      .getSavedPassengers()
      .then((list) => {
        if (active) setItems(list || []);
      })
      .catch(() => {
        if (active) setItems([]);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  function startAdd() {
    setEditingId("new");
    setForm(EMPTY_SAVED_FORM);
  }

  function startEdit(item: SavedPassengerVm) {
    setEditingId(item.id);
    setForm({
      fullName: item.fullName,
      relationship: item.relationship || "Người thân",
      passengerType: item.passengerType || "ADULT",
      gender: item.gender || "MALE",
      dateOfBirth: item.dateOfBirth || "",
      idCardNumber: item.idCardNumber || "",
      nationality: item.nationality || "Việt Nam",
    });
  }

  async function handleSave(e: React.FormEvent) {
    e.preventDefault();
    if (!form.fullName.trim()) {
      notify("error", "Vui lòng nhập họ và tên hành khách.");
      return;
    }
    setSaving(true);
    try {
      const payload: SavedPassengerRequest = {
        ...form,
        fullName: form.fullName.trim(),
        dateOfBirth: form.dateOfBirth?.trim() ? form.dateOfBirth.trim() : undefined,
        idCardNumber: form.idCardNumber?.trim() ? form.idCardNumber.trim() : undefined,
        nationality: form.nationality?.trim() || "Việt Nam",
      };
      if (editingId === "new") {
        await authService.createSavedPassenger(payload);
        notify("success", "Đã thêm hành khách vào sổ tay.");
      } else if (editingId) {
        await authService.updateSavedPassenger(editingId, payload);
        notify("success", "Đã cập nhật hành khách trong sổ tay.");
      }
      setEditingId(null);
      await reload();
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Không thể lưu hành khách vào sổ tay.");
    } finally {
      setSaving(false);
    }
  }

  async function handleDelete(id: string, name: string) {
    try {
      await authService.deleteSavedPassenger(id);
      notify("success", `Đã xóa "${name}" khỏi sổ tay hành khách.`);
      await reload();
    } catch (err) {
      if (err instanceof ApiError) notify("error", err.message);
      else notify("error", "Không thể xóa hành khách.");
    }
  }

  return (
    <section className="rounded-3xl border border-[#e7e0d3] bg-white p-6 sm:p-8 shadow-sm space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-[#f5f0e6] pb-4">
        <div>
          <span className="text-xs uppercase tracking-[0.2em] text-[#E2603F] font-bold flex items-center gap-1.5 mb-1">
            <ShieldCheck size={14} /> Bảo mật riêng tư theo tài khoản
          </span>
          <h2 className="font-display text-xl sm:text-2xl font-extrabold text-stone-900 flex items-center gap-2">
            <Users size={22} className="text-[#0D2B2B]" />
            Sổ tay hành khách thường đi ({items.length})
          </h2>
          <p className="text-xs text-stone-500 mt-1">
            Lưu sẵn thông tin người thân &amp; gia đình để chọn 1 chạm khi đặt tour mới.
          </p>
        </div>

        {!editingId && (
          <button
            type="button"
            onClick={startAdd}
            className="inline-flex items-center gap-1.5 bg-[#0D2B2B] hover:bg-[#123A3A] text-white font-bold text-xs px-4 py-2.5 rounded-xl shadow-sm transition-colors shrink-0"
          >
            <Plus size={15} className="text-[#D4A24C]" /> Thêm hành khách
          </button>
        )}
      </div>

      {editingId && (
        <form
          onSubmit={handleSave}
          className="rounded-2xl border border-[#D4A24C]/50 bg-[#FBF8F2] p-5 space-y-4"
        >
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-extrabold text-stone-900">
              {editingId === "new" ? "Thêm người thân vào sổ tay" : "Chỉnh sửa thông tin người thân"}
            </h3>
            <button
              type="button"
              onClick={() => setEditingId(null)}
              className="text-stone-400 hover:text-stone-700"
            >
              <X size={17} />
            </button>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3.5">
            <div className="sm:col-span-2">
              <label className="text-[11px] font-bold uppercase text-stone-600 block mb-1">
                Họ và tên *
              </label>
              <input
                required
                value={form.fullName}
                onChange={(e) => setForm({ ...form, fullName: e.target.value })}
                placeholder="VD: Nguyễn Thị Minh"
                className="w-full rounded-xl border border-[#e7e0d3] bg-white px-3.5 py-2 text-sm focus:outline-none focus:border-[#E2603F]"
              />
            </div>

            <div>
              <label className="text-[11px] font-bold uppercase text-stone-600 block mb-1">
                Mối quan hệ
              </label>
              <select
                value={form.relationship || "Người thân"}
                onChange={(e) => setForm({ ...form, relationship: e.target.value })}
                className="w-full rounded-xl border border-[#e7e0d3] bg-white px-3 py-2 text-sm focus:outline-none focus:border-[#E2603F]"
              >
                <option value="Bản thân">Bản thân</option>
                <option value="Vợ/Chồng">Vợ/Chồng</option>
                <option value="Con">Con</option>
                <option value="Bố/Mẹ">Bố/Mẹ</option>
                <option value="Người thân">Người thân</option>
                <option value="Bạn bè">Bạn bè</option>
              </select>
            </div>

            <div>
              <label className="text-[11px] font-bold uppercase text-stone-600 block mb-1">
                Nhóm độ tuổi
              </label>
              <select
                value={form.passengerType || "ADULT"}
                onChange={(e) =>
                  setForm({ ...form, passengerType: e.target.value as PassengerType })
                }
                className="w-full rounded-xl border border-[#e7e0d3] bg-white px-3 py-2 text-sm focus:outline-none focus:border-[#E2603F]"
              >
                <option value="ADULT">Người lớn (≥ 12 tuổi)</option>
                <option value="CHILD">Trẻ em (2–11 tuổi)</option>
                <option value="INFANT">Em bé (&lt; 2 tuổi)</option>
              </select>
            </div>

            <div>
              <label className="text-[11px] font-bold uppercase text-stone-600 block mb-1">
                Giới tính
              </label>
              <select
                value={form.gender || "MALE"}
                onChange={(e) => setForm({ ...form, gender: e.target.value })}
                className="w-full rounded-xl border border-[#e7e0d3] bg-white px-3 py-2 text-sm focus:outline-none focus:border-[#E2603F]"
              >
                <option value="MALE">Nam</option>
                <option value="FEMALE">Nữ</option>
                <option value="OTHER">Khác</option>
              </select>
            </div>

            <div>
              <label className="text-[11px] font-bold uppercase text-stone-600 block mb-1">
                Ngày sinh
              </label>
              <input
                type="date"
                value={form.dateOfBirth || ""}
                onChange={(e) => setForm({ ...form, dateOfBirth: e.target.value })}
                className="w-full rounded-xl border border-[#e7e0d3] bg-white px-3 py-2 text-sm focus:outline-none focus:border-[#E2603F]"
              />
            </div>

            <div className="sm:col-span-2">
              <label className="text-[11px] font-bold uppercase text-stone-600 block mb-1">
                CCCD / Hộ chiếu
              </label>
              <input
                value={form.idCardNumber || ""}
                onChange={(e) => setForm({ ...form, idCardNumber: e.target.value })}
                placeholder="Nhập số CCCD hoặc Passport"
                className="w-full rounded-xl border border-[#e7e0d3] bg-white px-3.5 py-2 text-sm focus:outline-none focus:border-[#E2603F]"
              />
            </div>

            <div>
              <label className="text-[11px] font-bold uppercase text-stone-600 block mb-1">
                Quốc tịch
              </label>
              <input
                value={form.nationality || "Việt Nam"}
                onChange={(e) => setForm({ ...form, nationality: e.target.value })}
                className="w-full rounded-xl border border-[#e7e0d3] bg-white px-3.5 py-2 text-sm focus:outline-none focus:border-[#E2603F]"
              />
            </div>
          </div>

          <div className="flex items-center gap-2.5 pt-1">
            <Button type="submit" loading={saving}>
              Lưu vào sổ tay
            </Button>
            <Button type="button" variant="ghost" onClick={() => setEditingId(null)}>
              Hủy
            </Button>
          </div>
        </form>
      )}

      {loading ? (
        <p className="text-xs text-stone-400 py-6 text-center">Đang tải sổ tay hành khách...</p>
      ) : items.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-[#e7e0d3] bg-[#FBF8F2]/60 p-8 text-center space-y-2">
          <p className="text-sm font-semibold text-stone-700">Sổ tay hành khách chưa có dữ liệu</p>
          <p className="text-xs text-stone-500">
            Hãy thêm thông tin gia đình tại đây hoặc tích chọn lưu tự động khi đặt tour.
          </p>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {items.map((sp) => (
            <div
              key={sp.id}
              className="rounded-2xl border border-[#e7e0d3] bg-[#FBF8F2]/70 p-4 flex items-start justify-between gap-3"
            >
              <div className="space-y-1 text-xs">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="text-sm font-extrabold text-stone-900">{sp.fullName}</span>
                  {sp.relationship && (
                    <span className="bg-[#0D2B2B] text-[#D4A24C] text-[10px] font-bold px-2 py-0.5 rounded-full">
                      {sp.relationship}
                    </span>
                  )}
                  <span className="bg-white border border-[#e7e0d3] text-stone-600 text-[10px] font-semibold px-2 py-0.5 rounded-full">
                    {PASSENGER_TYPE_LABEL[sp.passengerType] || sp.passengerType}
                  </span>
                </div>

                <p className="text-stone-500">
                  {sp.gender === "FEMALE" ? "Nữ" : sp.gender === "OTHER" ? "Khác" : "Nam"}
                  {sp.dateOfBirth ? ` · Sinh ngày ${formatDate(sp.dateOfBirth)}` : ""}
                  {sp.nationality ? ` · ${sp.nationality}` : ""}
                </p>

                {sp.idCardNumber && (
                  <p className="font-mono text-[11px] text-stone-600">
                    CCCD/Passport: <strong>{sp.idCardNumber}</strong>
                  </p>
                )}
              </div>

              <div className="flex items-center gap-1 shrink-0">
                <button
                  type="button"
                  onClick={() => startEdit(sp)}
                  className="p-2 rounded-lg text-stone-500 hover:text-[#0D2B2B] hover:bg-white transition-colors"
                  title="Chỉnh sửa"
                >
                  <Edit3 size={15} />
                </button>
                <button
                  type="button"
                  onClick={() => handleDelete(sp.id, sp.fullName)}
                  className="p-2 rounded-lg text-stone-500 hover:text-rose-600 hover:bg-white transition-colors"
                  title="Xóa"
                >
                  <Trash2 size={15} />
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </section>
  );
}
