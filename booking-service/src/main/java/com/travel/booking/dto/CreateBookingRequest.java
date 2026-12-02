package com.travel.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.util.List;
import java.util.UUID;

@Builder
public record CreateBookingRequest(
        @NotNull(message = "ID Lịch khởi hành không được để trống") UUID tourScheduleId,

        @NotEmpty(message = "Danh sách hành khách không được để trống") @Valid List<PassengerRequest> passengers,

        @Size(max = 500, message = "Điểm đón không vượt quá 500 ký tự") String pickupLocation,

        @Size(max = 100, message = "Họ tên người liên hệ không vượt quá 100 ký tự") String contactName,

        @Pattern(regexp = "^$|^(\\+?84|0)[0-9]{8,10}$", message = "Số điện thoại liên hệ không hợp lệ") String contactPhone,

        @Email(message = "Email liên hệ không đúng định dạng") @Size(max = 150, message = "Email liên hệ không vượt quá 150 ký tự") String contactEmail,

        @Size(max = 10, message = "Giới tính người liên hệ không vượt quá 10 ký tự") String contactGender,

        @Size(max = 500, message = "Ghi chú không vượt quá 500 ký tự") String note) {
    public CreateBookingRequest(UUID tourScheduleId, List<PassengerRequest> passengers) {
        this(tourScheduleId, passengers, null, null, null, null, null, null);
    }

    public CreateBookingRequest(UUID tourScheduleId, List<PassengerRequest> passengers, String pickupLocation) {
        this(tourScheduleId, passengers, pickupLocation, null, null, null, null, null);
    }
}
