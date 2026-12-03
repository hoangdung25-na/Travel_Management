package com.travel.tour.controller;

import com.travel.common.core.dto.ApiResponse;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import com.travel.common.security.context.UserContext;
import com.travel.tour.dto.AssignGuideRequest;
import com.travel.tour.dto.CreateScheduleRequest;
import com.travel.tour.dto.CreateTourRequest;
import com.travel.tour.dto.TourSearchCriteria;
import com.travel.tour.dto.UpdateScheduleRequest;
import com.travel.tour.dto.UpdateTourRequest;
import com.travel.tour.service.TourService;
import com.travel.tour.viewmodel.TourDetailVm;
import com.travel.tour.viewmodel.TourScheduleVm;
import com.travel.tour.viewmodel.TourVm;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tours")
@RequiredArgsConstructor
@Slf4j
public class TourController {

    private final TourService tourService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<TourDetailVm> createTour(@Valid @RequestBody CreateTourRequest request) {
        log.info("REST request tạo mới Tour mã: {}", request.code());
        TourDetailVm tourDetailVm = tourService.createTour(request);
        return ApiResponse.ok(tourDetailVm, "Tạo mới Tour thành công");
    }

    @GetMapping
    public ApiResponse<Page<TourVm>> searchTours(@Valid TourSearchCriteria criteria) {
        log.info("REST request tìm kiếm Tour từ khóa: '{}'", criteria.keyword());
        Page<TourVm> page = tourService.searchTours(criteria);
        return ApiResponse.ok(page, "Lấy danh sách Tour thành công");
    }

    @GetMapping("/{id}")
    public ApiResponse<TourDetailVm> getTourById(@PathVariable String id) {
        log.info("REST request lấy chi tiết Tour ID/Code: {}", id);
        TourDetailVm tourDetailVm = tourService.getTourById(id);
        return ApiResponse.ok(tourDetailVm, "Lấy chi tiết Tour thành công");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<TourDetailVm> updateTour(@PathVariable UUID id, @Valid @RequestBody UpdateTourRequest request) {
        log.info("REST request cập nhật Tour ID: {}", id);
        TourDetailVm tourDetailVm = tourService.updateTour(id, request);
        return ApiResponse.ok(tourDetailVm, "Cập nhật Tour thành công");
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> deleteTour(@PathVariable UUID id) {
        log.info("REST request xóa Tour ID: {}", id);
        tourService.deleteTour(id);
        return ApiResponse.ok(null, "Xóa Tour thành công");
    }

    @PostMapping("/{id}/schedules")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<TourScheduleVm> addSchedule(@PathVariable UUID id, @Valid @RequestBody CreateScheduleRequest request) {
        log.info("REST request thêm lịch khởi hành cho Tour ID: {}", id);
        TourScheduleVm scheduleVm = tourService.addSchedule(id, request);
        return ApiResponse.ok(scheduleVm, "Thêm lịch khởi hành thành công");
    }

    @PutMapping("/{id}/schedules/{scheduleId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<TourScheduleVm> updateSchedule(
            @PathVariable UUID id,
            @PathVariable UUID scheduleId,
            @Valid @RequestBody UpdateScheduleRequest request) {
        log.info("REST request cập nhật lịch khởi hành ID: {} cho Tour ID: {}", scheduleId, id);
        TourScheduleVm scheduleVm = tourService.updateSchedule(id, scheduleId, request);
        return ApiResponse.ok(scheduleVm, "Cập nhật lịch khởi hành thành công");
    }

    @DeleteMapping("/{id}/schedules/{scheduleId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> deleteSchedule(@PathVariable UUID id, @PathVariable UUID scheduleId) {
        log.info("REST request xóa lịch khởi hành ID: {} của Tour ID: {}", scheduleId, id);
        tourService.deleteSchedule(id, scheduleId);
        return ApiResponse.ok(null, "Xóa lịch khởi hành thành công");
    }

    @GetMapping("/schedules/{scheduleId}")
    public ApiResponse<TourScheduleVm> getScheduleById(@PathVariable UUID scheduleId) {
        log.info("REST request lấy chi tiết lịch khởi hành ID: {}", scheduleId);
        TourScheduleVm scheduleVm = tourService.getScheduleById(scheduleId);
        return ApiResponse.ok(scheduleVm, "Lấy chi tiết lịch khởi hành thành công");
    }

    @PatchMapping("/{id}/schedules/{scheduleId}/guide")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<TourScheduleVm> assignGuide(
            @PathVariable UUID id,
            @PathVariable UUID scheduleId,
            @RequestBody AssignGuideRequest request) {
        log.info("REST request phân công HDV {} cho lịch {}", request != null ? request.guideId() : null, scheduleId);
        TourScheduleVm scheduleVm = tourService.assignGuide(id, scheduleId, request != null ? request.guideId() : null);
        return ApiResponse.ok(scheduleVm, "Phân công hướng dẫn viên thành công");
    }

    @GetMapping("/guide/assigned")
    @PreAuthorize("hasAnyRole('GUIDE', 'ADMIN')")
    public ApiResponse<java.util.List<TourScheduleVm>> getAssignedSchedules(
            @RequestParam(required = false) UUID guideId) {
        boolean isAdmin = hasAdminRole();
        UUID targetGuideId;
        if (isAdmin) {
            targetGuideId = guideId; // null => tất cả lịch đã phân công
        } else {
            String userIdStr = UserContext.getUserId();
            if (userIdStr == null || userIdStr.isBlank()) {
                throw BusinessException.of(ErrorCode.UNAUTHORIZED, "Thiếu thông tin người dùng xác thực");
            }
            try {
                targetGuideId = UUID.fromString(userIdStr.trim());
            } catch (IllegalArgumentException e) {
                throw BusinessException.of(ErrorCode.BAD_REQUEST, "Định dạng X-User-Id không hợp lệ");
            }
        }
        java.util.List<TourScheduleVm> schedules = tourService.getAssignedSchedulesForGuide(targetGuideId, isAdmin);
        return ApiResponse.ok(schedules, "Lấy danh sách lịch khởi hành được phân công thành công");
    }

    private boolean hasAdminRole() {
        String roles = UserContext.getUserRoles();
        if (roles == null || roles.isBlank()) {
            return false;
        }
        for (String role : roles.split(",")) {
            String trimmed = role.trim();
            if ("ADMIN".equalsIgnoreCase(trimmed) || "ROLE_ADMIN".equalsIgnoreCase(trimmed)) {
                return true;
            }
        }
        return false;
    }
}
