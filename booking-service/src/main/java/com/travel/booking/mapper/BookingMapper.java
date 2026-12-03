package com.travel.booking.mapper;

import com.travel.booking.entity.Booking;
import com.travel.booking.entity.BookingPassenger;
import com.travel.booking.entity.BookingStatusHistory;
import com.travel.booking.viewmodel.BookingDetailVm;
import com.travel.booking.viewmodel.BookingPassengerVm;
import com.travel.booking.viewmodel.BookingStatusHistoryVm;
import com.travel.booking.viewmodel.BookingVm;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.time.OffsetDateTime;
import java.util.List;

@Mapper(componentModel = "spring")
public interface BookingMapper {

    @Mapping(target = "bookingId", source = "id")
    @Mapping(target = "passengerCount", expression = "java(booking.getPassengers() != null ? booking.getPassengers().size() : 0)")
    @Mapping(target = "serverTime", expression = "java(java.time.OffsetDateTime.now())")
    BookingVm toBookingVm(Booking booking);

    @Mapping(target = "bookingId", source = "id")
    @Mapping(target = "statusHistory", ignore = true)
    @Mapping(target = "serverTime", expression = "java(java.time.OffsetDateTime.now())")
    BookingDetailVm toBookingDetailVm(Booking booking);

    BookingPassengerVm toPassengerVm(BookingPassenger passenger);

    BookingStatusHistoryVm toStatusHistoryVm(BookingStatusHistory history);

    List<BookingStatusHistoryVm> toStatusHistoryVmList(List<BookingStatusHistory> historyList);

    default BookingDetailVm toBookingDetailVmWithHistory(Booking booking, List<BookingStatusHistory> historyList) {
        BookingDetailVm base = toBookingDetailVm(booking);
        if (base == null) {
            return null;
        }
        List<BookingStatusHistoryVm> mappedHistory = historyList == null
                ? List.of()
                : toStatusHistoryVmList(historyList);
        return BookingDetailVm.builder()
                .bookingId(base.bookingId())
                .bookingCode(base.bookingCode())
                .userId(base.userId())
                .tourScheduleId(base.tourScheduleId())
                .tourId(base.tourId())
                .tourCode(base.tourCode())
                .tourTitle(base.tourTitle())
                .departureLocation(base.departureLocation())
                .transportation(base.transportation())
                .departureTime(base.departureTime())
                .arrivalTime(base.arrivalTime())
                .hotelName(base.hotelName())
                .hotelStarRating(base.hotelStarRating())
                .pickupLocation(base.pickupLocation())
                .dropoffLocation(base.dropoffLocation())
                .contactName(base.contactName())
                .contactPhone(base.contactPhone())
                .contactEmail(base.contactEmail())
                .contactGender(base.contactGender())
                .note(base.note())
                .totalAmount(base.totalAmount())
                .status(base.status())
                .passengers(base.passengers())
                .statusHistory(mappedHistory)
                .expiresAt(base.expiresAt())
                .serverTime(OffsetDateTime.now())
                .createdAt(base.createdAt())
                .updatedAt(base.updatedAt())
                .build();
    }
}
