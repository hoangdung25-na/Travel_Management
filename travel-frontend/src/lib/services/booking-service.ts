import { apiClient, unwrap } from "../api-client";
import {
  ApiResponse,
  BookingDetailVm,
  BookingStatusHistoryVm,
  CancelBookingRequest,
  CreateBookingRequest,
  PageResponse,
} from "../types";

export const bookingService = {
  create: (payload: CreateBookingRequest, userId?: string): Promise<BookingDetailVm> => {
    void userId;
    return unwrap<BookingDetailVm>(
      apiClient.post<ApiResponse<BookingDetailVm>>("/api/v1/bookings", payload)
    );
  },

  cancel: (id: string, payload: CancelBookingRequest): Promise<BookingDetailVm> =>
    unwrap<BookingDetailVm>(
      apiClient.post<ApiResponse<BookingDetailVm>>(`/api/v1/bookings/${id}/cancel`, payload)
    ),

  getById: (id: string): Promise<BookingDetailVm> =>
    unwrap<BookingDetailVm>(
      apiClient.get<ApiResponse<BookingDetailVm>>(`/api/v1/bookings/${id}`)
    ),

  getHistory: (id: string): Promise<BookingStatusHistoryVm[]> =>
    unwrap<BookingStatusHistoryVm[]>(
      apiClient.get<ApiResponse<BookingStatusHistoryVm[]>>(`/api/v1/bookings/${id}/history`)
    ),

  getMyBookings: (userId?: string, page = 0, size = 10): Promise<PageResponse<BookingDetailVm>> => {
    void userId;
    return unwrap<PageResponse<BookingDetailVm>>(
      apiClient.get<ApiResponse<PageResponse<BookingDetailVm>>>("/api/v1/bookings/my-bookings", {
        params: { page, size },
      })
    );
  },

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
};
