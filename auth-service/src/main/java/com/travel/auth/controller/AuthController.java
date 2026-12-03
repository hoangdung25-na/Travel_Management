package com.travel.auth.controller;

import com.travel.auth.dto.LoginRequest;
import com.travel.auth.dto.RefreshTokenRequest;
import com.travel.auth.dto.RegisterRequest;
import com.travel.auth.dto.UpdateProfileRequest;
import com.travel.auth.service.AuthService;
import com.travel.auth.viewmodel.AuthTokenVm;
import com.travel.auth.viewmodel.UserProfileVm;
import com.travel.auth.viewmodel.UserVm;
import com.travel.common.core.dto.ApiResponse;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.security.context.UserContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import java.util.UUID;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UserVm> register(@Valid @RequestBody RegisterRequest request) {
        log.info("Received registration request for email: {}", request.getEmail());
        UserVm userVm = authService.register(request);
        return ApiResponse.ok(userVm, "Đăng ký tài khoản thành công");
    }

    @PostMapping("/login")
    public ApiResponse<AuthTokenVm> login(@Valid @RequestBody LoginRequest request) {
        log.info("Received login request for username: {}", request.getUsername());
        AuthTokenVm tokenVm = authService.login(request);
        return ApiResponse.ok(tokenVm, "Đăng nhập thành công");
    }

    @PostMapping("/google")
    public ApiResponse<AuthTokenVm> loginWithGoogle(@Valid @RequestBody com.travel.auth.dto.GoogleLoginRequest request) {
        log.info("Received Google ID Token login request");
        AuthTokenVm tokenVm = authService.loginWithGoogle(request);
        return ApiResponse.ok(tokenVm, "Đăng nhập Google thành công");
    }

    @PostMapping("/forgot-password/send-otp")
    public ApiResponse<String> sendForgotPasswordOtp(@Valid @RequestBody com.travel.auth.dto.ForgotPasswordSendOtpRequest request) {
        log.info("Received forgot password request for email: {}", request.getEmail());
        authService.sendForgotPasswordOtp(request.getEmail());
        return ApiResponse.ok("Nếu email tồn tại trong hệ thống, mã OTP đã được gửi đến hòm thư của bạn.", "Gửi yêu cầu OTP thành công");
    }

    @PostMapping("/forgot-password/verify-otp")
    public ApiResponse<java.util.Map<String, Object>> verifyForgotPasswordOtp(@Valid @RequestBody com.travel.auth.dto.ForgotPasswordVerifyOtpRequest request) {
        log.info("Received verify OTP request for email: {}", request.getEmail());
        String resetToken = authService.verifyForgotPasswordOtp(request.getEmail(), request.getOtp());
        return ApiResponse.ok(java.util.Map.of("valid", true, "resetToken", resetToken), "Mã OTP hợp lệ");
    }

    @PostMapping("/forgot-password/reset")
    public ApiResponse<String> resetPassword(@Valid @RequestBody com.travel.auth.dto.ResetPasswordRequest request) {
        log.info("Received reset password request for email: {}", request.getEmail());
        authService.resetPassword(request);
        return ApiResponse.ok("Cập nhật mật khẩu thành công. Vui lòng đăng nhập lại.", "Đặt lại mật khẩu thành công");
    }

    @PostMapping("/refresh-token")
    public ApiResponse<AuthTokenVm> refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        log.info("Received refresh token request");
        AuthTokenVm tokenVm = authService.refreshToken(request);
        return ApiResponse.ok(tokenVm, "Làm mới token thành công");
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestBody(required = false) RefreshTokenRequest request) {
        if (request != null && request.getRefreshToken() != null) {
            authService.logout(request.getRefreshToken());
        }
        return ApiResponse.ok(null, "Đăng xuất thành công");
    }

    @GetMapping("/me")
    public ApiResponse<UserProfileVm> getProfile() {
        UUID userId = requireAuthenticatedUserId();
        UserProfileVm profileVm = authService.getProfile(userId);
        return ApiResponse.ok(profileVm, "Lấy thông tin hồ sơ người dùng thành công");
    }

    @PutMapping(value = "/me", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<UserProfileVm> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        UUID userId = requireAuthenticatedUserId();
        UserProfileVm profileVm = authService.updateProfile(userId, request);
        return ApiResponse.ok(profileVm, "Cập nhật hồ sơ thành công");
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<UserProfileVm> uploadAvatar(@RequestParam("file") MultipartFile file) {
        UUID userId = requireAuthenticatedUserId();
        UserProfileVm profileVm = authService.uploadAvatar(userId, file);
        return ApiResponse.ok(profileVm, "Cập nhật ảnh đại diện thành công");
    }

    private UUID requireAuthenticatedUserId() {
        String userIdStr = UserContext.getUserId();
        if (userIdStr == null || userIdStr.isBlank()) {
            throw BusinessException.unauthorized("Yêu cầu đăng nhập để thực hiện thao tác này");
        }
        try {
            return UUID.fromString(userIdStr.trim());
        } catch (IllegalArgumentException e) {
            throw BusinessException.badRequest("Định dạng mã người dùng không hợp lệ");
        }
    }
}
