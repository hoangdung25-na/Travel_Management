package com.travel.common.kafka.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TourSeatsReservedEvent(
        String eventId,
        String eventType,
        OffsetDateTime occurredAt,
        UUID bookingId,
        UUID userId,
        UUID scheduleId,
        int requestedSeats,
        BigDecimal totalAmount
) {
    public static final String TYPE = "TourSeatsReservedEvent";

    public static TourSeatsReservedEvent of(
            UUID bookingId,
            UUID userId,
            UUID scheduleId,
            int requestedSeats,
            BigDecimal totalAmount
    ) {
        return new TourSeatsReservedEvent(
                UUID.randomUUID().toString(),
                TYPE,
                OffsetDateTime.now(),
                bookingId,
                userId,
                scheduleId,
                requestedSeats,
                totalAmount
        );
    }
}
