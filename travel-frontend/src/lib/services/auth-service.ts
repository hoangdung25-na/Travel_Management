import { apiClient, unwrap } from "../api-client";
import {
  AuthTokenVm,
  LoginRequest,
  RefreshTokenRequest,
  RegisterRequest,
  SavedPassengerRequest,
  SavedPassengerVm,
  UpdateProfileRequest,
  UserProfileVm,
  UserVm,
  ApiResponse,
} from "../types";

export const authService = {
  login: (payload: LoginRequest): Promise<AuthTokenVm> =>
    unwrap<AuthTokenVm>(
      apiClient.post<ApiResponse<AuthTokenVm>>("/api/v1/auth/login", payload)
    ),

  register: (payload: RegisterRequest): Promise<UserVm> =>
    unwrap<UserVm>(
      apiClient.post<ApiResponse<UserVm>>("/api/v1/auth/register", payload)
    ),

  loginWithGoogle: (payload: { idToken: string }): Promise<AuthTokenVm> =>
    unwrap<AuthTokenVm>(
      apiClient.post<ApiResponse<AuthTokenVm>>("/api/v1/auth/google", payload)
    ),

  sendForgotPasswordOtp: (email: string): Promise<string> =>
    unwrap<string>(
      apiClient.post<ApiResponse<string>>("/api/v1/auth/forgot-password/send-otp", { email })
    ),

  verifyForgotPasswordOtp: (
    email: string,
    otp: string
  ): Promise<{ valid: boolean; resetToken: string }> =>
    unwrap<{ valid: boolean; resetToken: string }>(
      apiClient.post<ApiResponse<{ valid: boolean; resetToken: string }>>(
        "/api/v1/auth/forgot-password/verify-otp",
        { email, otp }
      )
    ),

  resetPassword: (payload: {
    email: string;
    resetToken: string;
    newPassword: string;
  }): Promise<string> =>
    unwrap<string>(
      apiClient.post<ApiResponse<string>>("/api/v1/auth/forgot-password/reset", payload)
    ),

  refreshToken: (payload: RefreshTokenRequest): Promise<AuthTokenVm> =>
    unwrap<AuthTokenVm>(
      apiClient.post<ApiResponse<AuthTokenVm>>("/api/v1/auth/refresh-token", payload)
    ),

  logout: (refreshToken?: string): Promise<string> =>
    unwrap<string>(
      apiClient.post<ApiResponse<string>>("/api/v1/auth/logout", {
        refreshToken: refreshToken ?? "",
      })
    ),

  getProfile: (): Promise<UserProfileVm> =>
    unwrap<UserProfileVm>(
      apiClient.get<ApiResponse<UserProfileVm>>("/api/v1/auth/me")
    ),

  updateProfile: (payload: UpdateProfileRequest): Promise<UserProfileVm> =>
    unwrap<UserProfileVm>(
      apiClient.put<ApiResponse<UserProfileVm>>("/api/v1/auth/me", payload)
    ),

  uploadAvatar: (file: File): Promise<UserProfileVm> => {
    const form = new FormData();
    form.append("file", file);
    return unwrap<UserProfileVm>(
      apiClient.post<ApiResponse<UserProfileVm>>("/api/v1/auth/me/avatar", form, {
        headers: { "Content-Type": "multipart/form-data" },
      })
    );
  },

  updateUserStatus: (userId: string, status: "PENDING_APPROVAL" | "ACTIVE" | "BLOCKED"): Promise<UserVm> =>
    unwrap<UserVm>(
      apiClient.put<ApiResponse<UserVm>>(
        `/api/v1/auth/admin/users/${userId}/status`,
        null,
        { params: { status } }
      )
    ),

  getSavedPassengers: (): Promise<SavedPassengerVm[]> =>
    unwrap<SavedPassengerVm[]>(
      apiClient.get<ApiResponse<SavedPassengerVm[]>>("/api/v1/auth/me/saved-passengers")
    ),

  createSavedPassenger: (payload: SavedPassengerRequest): Promise<SavedPassengerVm> =>
    unwrap<SavedPassengerVm>(
      apiClient.post<ApiResponse<SavedPassengerVm>>("/api/v1/auth/me/saved-passengers", payload)
    ),

  updateSavedPassenger: (id: string, payload: SavedPassengerRequest): Promise<SavedPassengerVm> =>
    unwrap<SavedPassengerVm>(
      apiClient.put<ApiResponse<SavedPassengerVm>>(`/api/v1/auth/me/saved-passengers/${id}`, payload)
    ),

  deleteSavedPassenger: (id: string): Promise<string> =>
    unwrap<string>(
      apiClient.delete<ApiResponse<string>>(`/api/v1/auth/me/saved-passengers/${id}`)
    ),
};
