package com.travel.common.kafka.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TourSeatsReservationFailedEvent(
        String eventId,
        String eventType,
        OffsetDateTime occurredAt,
        UUID bookingId,
        UUID scheduleId,
        int requestedSeats,
        String reason
) {
    public static final String TYPE = "TourSeatsReservationFailedEvent";

    public static TourSeatsReservationFailedEvent of(
            UUID bookingId,
            UUID scheduleId,
            int requestedSeats,
            String reason
    ) {
        return new TourSeatsReservationFailedEvent(
                UUID.randomUUID().toString(),
                TYPE,
                OffsetDateTime.now(),
                bookingId,
                scheduleId,
                requestedSeats,
                reason
        );
    }
}
