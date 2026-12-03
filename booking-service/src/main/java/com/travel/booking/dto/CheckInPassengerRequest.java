package com.travel.booking.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CheckInPassengerRequest(
        @NotNull(message = "Mã hành khách không được để trống")
        UUID passengerId,
        @NotNull(message = "Trạng thái điểm danh không được để trống")
        Boolean checkedIn
) {
}
