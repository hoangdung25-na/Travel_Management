package com.travel.common.kafka.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TourDeletedEvent(
        String eventId,
        String eventType,
        OffsetDateTime occurredAt,
        UUID tourId
) {
    public static final String TYPE = "TourDeletedEvent";

    public static TourDeletedEvent of(UUID tourId) {
        return new TourDeletedEvent(
                UUID.randomUUID().toString(),
                TYPE,
                OffsetDateTime.now(),
                tourId
        );
    }
}
