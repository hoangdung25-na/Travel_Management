import { apiClient, unwrap } from "../api-client";
import { UserVm, ApiResponse, PageResponse } from "../types";

export const adminService = {
  getUsers: (params?: {
    page?: number;
    size?: number;
    keyword?: string;
    role?: string;
    status?: string;
  }): Promise<PageResponse<UserVm>> =>
    unwrap<PageResponse<UserVm>>(
      apiClient.get<ApiResponse<PageResponse<UserVm>>>("/api/v1/auth/admin/users", {
        params: {
          page: params?.page ?? 0,
          size: params?.size ?? 10,
          keyword: params?.keyword?.trim() || undefined,
          role: params?.role || undefined,
          status: params?.status || undefined,
        },
      })
    ),

  approveGuide: (userId: string): Promise<UserVm> =>
    unwrap<UserVm>(
      apiClient.put<ApiResponse<UserVm>>(
        `/api/v1/auth/admin/users/${userId}/status`,
        null,
        { params: { status: "ACTIVE" } }
      )
    ),

  updateUser: (
    userId: string,
    payload: {
      fullName: string;
      phoneNumber?: string;
      status?: string;
      roles?: string[];
    }
  ): Promise<UserVm> =>
    unwrap<UserVm>(
      apiClient.put<ApiResponse<UserVm>>(`/api/v1/auth/admin/users/${userId}`, payload)
    ),

  deleteUser: (userId: string): Promise<void> =>
    unwrap<void>(
      apiClient.delete<ApiResponse<void>>(`/api/v1/auth/admin/users/${userId}`)
    ),
};
