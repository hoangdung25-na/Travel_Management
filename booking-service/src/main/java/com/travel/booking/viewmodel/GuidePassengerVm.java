package com.travel.booking.viewmodel;

import com.travel.booking.constant.BookingStatus;
import com.travel.booking.constant.PassengerType;
import lombok.Builder;

import java.time.LocalDate;
import java.util.UUID;

@Builder
public record GuidePassengerVm(
        UUID passengerId,
        UUID bookingId,
        String bookingCode,
        BookingStatus bookingStatus,
        String contactName,
        String contactPhone,
        String fullName,
        LocalDate dateOfBirth,
        PassengerType passengerType,
        String idCardNumber,
        String gender,
        String nationality,
        Boolean checkedIn
) {
}
