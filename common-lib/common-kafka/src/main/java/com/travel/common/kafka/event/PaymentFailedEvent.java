package com.travel.common.kafka.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentFailedEvent(
        String eventId,
        String eventType,
        OffsetDateTime occurredAt,
        UUID paymentId,
        UUID bookingId,
        String reason
) {
    public static final String TYPE = "PaymentFailedEvent";

    public static PaymentFailedEvent of(UUID paymentId, UUID bookingId, String reason) {
        return new PaymentFailedEvent(
                UUID.randomUUID().toString(),
                TYPE,
                OffsetDateTime.now(),
                paymentId,
                bookingId,
                reason
        );
    }
}
