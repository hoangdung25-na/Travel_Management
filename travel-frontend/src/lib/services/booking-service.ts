import { apiClient, unwrap } from "../api-client";
import {
  ApiResponse,
  BookingDetailVm,
  BookingStatusHistoryVm,
  BookingVm,
  CancelBookingRequest,
  CheckInPassengerRequest,
  CreateBookingRequest,
  GuidePassengerVm,
  PageResponse,
} from "../types";

function notifyBookingsChanged() {
  if (typeof window !== "undefined") {
    window.dispatchEvent(new Event("tm:bookings-changed"));
  }
}

export const bookingService = {
  create: async (payload: CreateBookingRequest): Promise<BookingVm> => {
    const result = await unwrap<BookingVm>(
      apiClient.post<ApiResponse<BookingVm>>("/api/v1/bookings", payload)
    );
    notifyBookingsChanged();
    return result;
  },

  cancel: async (id: string, payload: CancelBookingRequest): Promise<BookingVm> => {
    const result = await unwrap<BookingVm>(
      apiClient.post<ApiResponse<BookingVm>>(`/api/v1/bookings/${id}/cancel`, payload)
    );
    notifyBookingsChanged();
    return result;
  },

  getById: (id: string): Promise<BookingDetailVm> =>
    unwrap<BookingDetailVm>(
      apiClient.get<ApiResponse<BookingDetailVm>>(`/api/v1/bookings/${id}`)
    ),

  getHistory: (id: string): Promise<BookingStatusHistoryVm[]> =>
    unwrap<BookingStatusHistoryVm[]>(
      apiClient.get<ApiResponse<BookingStatusHistoryVm[]>>(`/api/v1/bookings/${id}/history`)
    ),

  getMyBookings: (page = 0, size = 10): Promise<PageResponse<BookingVm>> =>
    unwrap<PageResponse<BookingVm>>(
      apiClient.get<ApiResponse<PageResponse<BookingVm>>>("/api/v1/bookings/my-bookings", {
        params: { page, size },
      })
    ),

  getAllBookings: (params?: {
    page?: number;
    size?: number;
    keyword?: string;
    status?: string;
  }): Promise<PageResponse<BookingDetailVm>> =>
    unwrap<PageResponse<BookingDetailVm>>(
      apiClient.get<ApiResponse<PageResponse<BookingDetailVm>>>("/api/v1/bookings/admin/all", {
        params: {
          page: params?.page ?? 0,
          size: params?.size ?? 10,
          keyword: params?.keyword?.trim() || undefined,
          status: params?.status || undefined,
        },
      })
    ),

  getGuideScheduleManifest: (scheduleId: string): Promise<GuidePassengerVm[]> =>
    unwrap<GuidePassengerVm[]>(
      apiClient.get<ApiResponse<GuidePassengerVm[]>>(
        `/api/v1/bookings/guide/schedule/${scheduleId}/manifest`
      )
    ),

  checkInPassenger: (payload: CheckInPassengerRequest): Promise<GuidePassengerVm> =>
    unwrap<GuidePassengerVm>(
      apiClient.post<ApiResponse<GuidePassengerVm>>("/api/v1/bookings/check-in", payload)
    ),
};
