package com.travel.booking.dto.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentProcessedEvent(
        UUID bookingId,
        UUID paymentId,
        BigDecimal amount,
        String paymentMethod,
        String status
) {}
