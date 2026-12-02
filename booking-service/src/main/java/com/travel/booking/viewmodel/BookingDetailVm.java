package com.travel.booking.viewmodel;

import com.travel.booking.constant.BookingStatus;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Builder
public record BookingDetailVm(
        UUID bookingId,
        String bookingCode,
        UUID userId,
        UUID tourScheduleId,
        UUID tourId,
        String tourCode,
        String tourTitle,
        String departureLocation,
        String transportation,
        OffsetDateTime departureTime,
        OffsetDateTime arrivalTime,
        String hotelName,
        Integer hotelStarRating,
        String pickupLocation,
        String dropoffLocation,
        String contactName,
        String contactPhone,
        String contactEmail,
        String contactGender,
        String note,
        BigDecimal totalAmount,
        BookingStatus status,
        List<BookingPassengerVm> passengers,
        List<BookingStatusHistoryVm> statusHistory,
        OffsetDateTime expiresAt,
        OffsetDateTime serverTime,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public BookingDetailVm(
            UUID bookingId,
            String bookingCode,
            UUID userId,
            UUID tourScheduleId,
            BigDecimal totalAmount,
            BookingStatus status,
            List<BookingPassengerVm> passengers,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
        this(bookingId, bookingCode, userId, tourScheduleId, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, totalAmount, status, passengers, List.of(), null, OffsetDateTime.now(), createdAt, updatedAt);
    }
}
