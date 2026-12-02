package com.travel.common.kafka.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TourUpdatedEvent(
        String eventId,
        String eventType,
        OffsetDateTime occurredAt,
        UUID tourId,
        String code,
        String title,
        String description,
        String destination,
        String departureLocation,
        String transportation,
        String hotelName,
        Integer hotelStarRating,
        String pickupLocation,
        String dropoffLocation,
        BigDecimal minPrice,
        BigDecimal priceChild,
        Integer durationDays,
        List<Map<String, Object>> itineraries
) {
    public static final String TYPE = "TourUpdatedEvent";
}
