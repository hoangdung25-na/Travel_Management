package com.travel.booking.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TourScheduleResponse(
        UUID id,
        BigDecimal priceAdult,
        BigDecimal priceChild,
        Integer availableSeats,
        OffsetDateTime departureTime,
        OffsetDateTime arrivalTime,
        UUID tourId,
        String tourCode,
        String tourTitle,
        String departureLocation,
        String transportation,
        String hotelName,
        Integer hotelStarRating,
        String pickupLocation,
        String dropoffLocation,
        UUID assignedGuideId
) {
    public TourScheduleResponse(UUID id, BigDecimal priceAdult, BigDecimal priceChild, Integer availableSeats) {
        this(id, priceAdult, priceChild, availableSeats, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    public TourScheduleResponse(
            UUID id,
            BigDecimal priceAdult,
            BigDecimal priceChild,
            Integer availableSeats,
            OffsetDateTime departureTime,
            OffsetDateTime arrivalTime,
            UUID tourId,
            String tourCode,
            String tourTitle,
            String hotelName,
            Integer hotelStarRating,
            String pickupLocation,
            String dropoffLocation
    ) {
        this(id, priceAdult, priceChild, availableSeats, departureTime, arrivalTime, tourId, tourCode, tourTitle, null, null, hotelName, hotelStarRating, pickupLocation, dropoffLocation, null);
    }
}
