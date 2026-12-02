package com.travel.common.kafka.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentRefundRequestedEvent(
        String eventId,
        String eventType,
        OffsetDateTime occurredAt,
        UUID paymentId,
        UUID bookingId,
        BigDecimal amount,
        String reason
) {
    public static final String TYPE = "PaymentRefundRequestedEvent";

    public static PaymentRefundRequestedEvent of(
            UUID paymentId,
            UUID bookingId,
            BigDecimal amount,
            String reason
    ) {
        return new PaymentRefundRequestedEvent(
                UUID.randomUUID().toString(),
                TYPE,
                OffsetDateTime.now(),
                paymentId,
                bookingId,
                amount,
                reason
        );
    }
}
