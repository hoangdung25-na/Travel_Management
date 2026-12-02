package com.travel.booking.dto.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TourSeatsReservationFailedEvent(
        UUID bookingId,
        UUID scheduleId,
        int requestedSeats,
        String reason
) {}
