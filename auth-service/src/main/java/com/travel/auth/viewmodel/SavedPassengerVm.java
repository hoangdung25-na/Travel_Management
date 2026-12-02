package com.travel.auth.viewmodel;

import lombok.Builder;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Builder
public record SavedPassengerVm(
        UUID id,
        String fullName,
        String relationship,
        String passengerType,
        String gender,
        LocalDate dateOfBirth,
        String idCardNumber,
        String nationality,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
