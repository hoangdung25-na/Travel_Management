package com.travel.common.kafka.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentProcessedEvent(
        String eventId,
        String eventType,
        OffsetDateTime occurredAt,
        UUID paymentId,
        UUID bookingId,
        BigDecimal amount,
        String paymentMethod
) {
    public static final String TYPE = "PaymentProcessedEvent";

    public static PaymentProcessedEvent of(
            UUID paymentId,
            UUID bookingId,
            BigDecimal amount,
            String paymentMethod
    ) {
        return new PaymentProcessedEvent(
                UUID.randomUUID().toString(),
                TYPE,
                OffsetDateTime.now(),
                paymentId,
                bookingId,
                amount,
                paymentMethod
        );
    }
}
