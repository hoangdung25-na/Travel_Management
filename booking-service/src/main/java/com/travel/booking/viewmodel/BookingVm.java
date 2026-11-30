package com.travel.booking.viewmodel;

import com.travel.booking.constant.BookingStatus;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Builder
public record BookingVm(
        UUID bookingId,
        String bookingCode,
        UUID userId,
        UUID tourScheduleId,
        UUID tourId,
        String tourCode,
        String tourTitle,
        OffsetDateTime departureTime,
        OffsetDateTime arrivalTime,
        String hotelName,
        Integer hotelStarRating,
        String pickupLocation,
        String dropoffLocation,
        BigDecimal totalAmount,
        BookingStatus status,
        OffsetDateTime createdAt
) {
    public BookingVm(
            UUID bookingId,
            String bookingCode,
            UUID userId,
            UUID tourScheduleId,
            BigDecimal totalAmount,
            BookingStatus status,
            OffsetDateTime createdAt
    ) {
        this(bookingId, bookingCode, userId, tourScheduleId, null, null, null, null, null, null, null, null, null, totalAmount, status, createdAt);
    }
}
