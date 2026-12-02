package com.travel.auth.controller;

import com.travel.auth.dto.SavedPassengerRequest;
import com.travel.auth.service.SavedPassengerService;
import com.travel.auth.viewmodel.SavedPassengerVm;
import com.travel.common.core.dto.ApiResponse;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.security.context.UserContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth/me/saved-passengers")
@RequiredArgsConstructor
@Slf4j
public class SavedPassengerController {

    private final SavedPassengerService savedPassengerService;

    @GetMapping
    public ApiResponse<List<SavedPassengerVm>> listSavedPassengers(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId) {
        UUID userId = requireAuthenticatedUserId(headerUserId);
        List<SavedPassengerVm> list = savedPassengerService.listByUser(userId);
        return ApiResponse.ok(list, "Lấy danh sách sổ tay hành khách thành công");
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SavedPassengerVm> createSavedPassenger(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @Valid @RequestBody SavedPassengerRequest request) {
        UUID userId = requireAuthenticatedUserId(headerUserId);
        SavedPassengerVm created = savedPassengerService.createOrUpsert(userId, request);
        return ApiResponse.ok(created, "Đã lưu hành khách vào sổ tay tài khoản");
    }

    @PutMapping("/{id}")
    public ApiResponse<SavedPassengerVm> updateSavedPassenger(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @PathVariable UUID id,
            @Valid @RequestBody SavedPassengerRequest request) {
        UUID userId = requireAuthenticatedUserId(headerUserId);
        SavedPassengerVm updated = savedPassengerService.update(userId, id, request);
        return ApiResponse.ok(updated, "Đã cập nhật thông tin hành khách trong sổ tay");
    }

    @DeleteMapping("/{id}")
    public ApiResponse<String> deleteSavedPassenger(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @PathVariable UUID id) {
        UUID userId = requireAuthenticatedUserId(headerUserId);
        savedPassengerService.delete(userId, id);
        return ApiResponse.ok("DELETED", "Đã xóa hành khách khỏi sổ tay");
    }

    private UUID requireAuthenticatedUserId(String headerUserId) {
        String raw = UserContext.getUserId() != null && !UserContext.getUserId().isBlank()
                ? UserContext.getUserId()
                : headerUserId;
        if (raw == null || raw.isBlank()) {
            throw BusinessException.unauthorized("Yêu cầu đăng nhập để truy cập sổ tay hành khách");
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw BusinessException.badRequest("Định dạng X-User-Id không hợp lệ");
        }
    }
}
