package com.travel.payment.client;

import com.travel.payment.client.dto.BookingSummaryDto;

import java.util.UUID;

public interface BookingServiceClient {
    BookingSummaryDto getBookingById(UUID bookingId, String userId, String userRoles, String userEmail);
}
