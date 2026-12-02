package com.travel.payment.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingSummaryDto(
        UUID bookingId,
        String bookingCode,
        UUID userId,
        BigDecimal totalAmount,
        String status
) {
}
