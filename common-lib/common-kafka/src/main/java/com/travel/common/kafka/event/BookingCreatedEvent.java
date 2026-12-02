package com.travel.common.kafka.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingCreatedEvent(
        String eventId,
        String eventType,
        OffsetDateTime occurredAt,
        UUID bookingId,
        String bookingCode,
        UUID userId,
        UUID scheduleId,
        int requestedSeats,
        int passengerCount,
        BigDecimal totalAmount
) {
    public static final String TYPE = "BookingCreatedEvent";

    public static BookingCreatedEvent of(
            UUID bookingId,
            String bookingCode,
            UUID userId,
            UUID scheduleId,
            int requestedSeats,
            int passengerCount,
            BigDecimal totalAmount
    ) {
        return new BookingCreatedEvent(
                UUID.randomUUID().toString(),
                TYPE,
                OffsetDateTime.now(),
                bookingId,
                bookingCode,
                userId,
                scheduleId,
                requestedSeats,
                passengerCount,
                totalAmount
        );
    }
}
