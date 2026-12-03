import { apiClient, unwrap } from "../api-client";
import {
  ApiResponse,
  CreateDestinationRequest,
  CreateScheduleRequest,
  CreateTourRequest,
  DestinationVm,
  PageResponse,
  TourDetailVm,
  TourScheduleVm,
  TourSearchCriteria,
  TourVm,
  UpdateDestinationRequest,
  UpdateScheduleRequest,
  UpdateTourRequest,
} from "../types";

export const tourService = {
  search: (criteria: TourSearchCriteria, signal?: AbortSignal): Promise<PageResponse<TourVm>> =>
    unwrap<PageResponse<TourVm>>(
      apiClient.get<ApiResponse<PageResponse<TourVm>>>("/api/v1/tours", {
        params: criteria,
        signal,
      })
    ),

  getById: (id: string): Promise<TourDetailVm> =>
    unwrap<TourDetailVm>(
      apiClient.get<ApiResponse<TourDetailVm>>(`/api/v1/tours/${id}`)
    ),

  create: (payload: CreateTourRequest): Promise<TourDetailVm> =>
    unwrap<TourDetailVm>(
      apiClient.post<ApiResponse<TourDetailVm>>("/api/v1/tours", payload)
    ),

  update: (id: string, payload: UpdateTourRequest): Promise<TourDetailVm> =>
    unwrap<TourDetailVm>(
      apiClient.put<ApiResponse<TourDetailVm>>(`/api/v1/tours/${id}`, payload)
    ),

  delete: (id: string): Promise<void> =>
    unwrap<void>(apiClient.delete<ApiResponse<void>>(`/api/v1/tours/${id}`)),

  addSchedule: (tourId: string, payload: CreateScheduleRequest): Promise<TourScheduleVm> =>
    unwrap<TourScheduleVm>(
      apiClient.post<ApiResponse<TourScheduleVm>>(
        `/api/v1/tours/${tourId}/schedules`,
        payload
      )
    ),

  updateSchedule: (
    tourId: string,
    scheduleId: string,
    payload: UpdateScheduleRequest
  ): Promise<TourScheduleVm> =>
    unwrap<TourScheduleVm>(
      apiClient.put<ApiResponse<TourScheduleVm>>(
        `/api/v1/tours/${tourId}/schedules/${scheduleId}`,
        payload
      )
    ),

  deleteSchedule: (tourId: string, scheduleId: string): Promise<void> =>
    unwrap<void>(
      apiClient.delete<ApiResponse<void>>(
        `/api/v1/tours/${tourId}/schedules/${scheduleId}`
      )
    ),

  assignGuide: (tourId: string, scheduleId: string, guideId: string | null): Promise<TourScheduleVm> =>
    unwrap<TourScheduleVm>(
      apiClient.patch<ApiResponse<TourScheduleVm>>(
        `/api/v1/tours/${tourId}/schedules/${scheduleId}/guide`,
        { guideId }
      )
    ),

  getAssignedSchedulesForGuide: (guideId?: string): Promise<TourScheduleVm[]> =>
    unwrap<TourScheduleVm[]>(
      apiClient.get<ApiResponse<TourScheduleVm[]>>("/api/v1/tours/guide/assigned", {
        params: guideId ? { guideId } : undefined,
      })
    ),

  listDestinations: (): Promise<DestinationVm[]> =>
    unwrap<DestinationVm[]>(
      apiClient.get<ApiResponse<DestinationVm[]>>("/api/v1/destinations")
    ),

  createDestination: (payload: CreateDestinationRequest): Promise<DestinationVm> =>
    unwrap<DestinationVm>(
      apiClient.post<ApiResponse<DestinationVm>>("/api/v1/destinations", payload)
    ),

  updateDestination: (id: string, payload: UpdateDestinationRequest): Promise<DestinationVm> =>
    unwrap<DestinationVm>(
      apiClient.put<ApiResponse<DestinationVm>>(`/api/v1/destinations/${id}`, payload)
    ),

  deleteDestination: (id: string): Promise<void> =>
    unwrap<void>(
      apiClient.delete<ApiResponse<void>>(`/api/v1/destinations/${id}`)
    ),
};
