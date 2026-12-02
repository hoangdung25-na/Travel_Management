package com.travel.common.kafka.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingCancelledEvent(
        String eventId,
        String eventType,
        OffsetDateTime occurredAt,
        UUID bookingId,
        String bookingCode,
        UUID userId,
        UUID scheduleId,
        int requestedSeats,
        String reason
) {
    public static final String TYPE = "BookingCancelledEvent";

    public static BookingCancelledEvent of(
            UUID bookingId,
            String bookingCode,
            UUID userId,
            UUID scheduleId,
            int requestedSeats,
            String reason
    ) {
        return new BookingCancelledEvent(
                UUID.randomUUID().toString(),
                TYPE,
                OffsetDateTime.now(),
                bookingId,
                bookingCode,
                userId,
                scheduleId,
                requestedSeats,
                reason
        );
    }
}
