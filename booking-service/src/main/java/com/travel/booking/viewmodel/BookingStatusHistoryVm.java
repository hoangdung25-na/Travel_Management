package com.travel.booking.viewmodel;

import com.travel.booking.constant.BookingStatus;
import lombok.Builder;

import java.time.OffsetDateTime;
import java.util.UUID;

@Builder
public record BookingStatusHistoryVm(
        UUID id,
        UUID bookingId,
        BookingStatus fromStatus,
        BookingStatus toStatus,
        UUID changedByUserId,
        String changedByRole,
        String reason,
        OffsetDateTime changedAt
) {
}
