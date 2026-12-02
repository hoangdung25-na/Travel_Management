package com.travel.common.kafka.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentRefundedEvent(
        String eventId,
        String eventType,
        OffsetDateTime occurredAt,
        UUID paymentId,
        UUID bookingId,
        BigDecimal refundAmount,
        String reason
) {
    public static final String TYPE = "PaymentRefundedEvent";

    public static PaymentRefundedEvent of(
            UUID paymentId,
            UUID bookingId,
            BigDecimal refundAmount,
            String reason
    ) {
        return new PaymentRefundedEvent(
                UUID.randomUUID().toString(),
                TYPE,
                OffsetDateTime.now(),
                paymentId,
                bookingId,
                refundAmount,
                reason
        );
    }
}
