package com.travel.tour.viewmodel;

import com.travel.tour.constant.TourStatus;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Builder
public record TourVm(
        UUID tourId,
        String code,
        String title,
        BigDecimal minPrice,
        Integer availableSeats,
        TourStatus status,
        OffsetDateTime createdAt,
        String imageUrl,
        String destinationCity,
        String destinationCountry,
        String duration,
        String departureLocation,
        String transportation,
        String hotelName,
        Integer hotelStarRating,
        String pickupLocation,
        String dropoffLocation,
        List<OffsetDateTime> upcomingDepartureDates
) {
}
