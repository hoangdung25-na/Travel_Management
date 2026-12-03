package com.travel.booking.repository;

import com.travel.booking.entity.BookingPassenger;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BookingPassengerRepository extends JpaRepository<BookingPassenger, UUID> {

    // Tìm danh sách hành khách theo bookingId
    List<BookingPassenger> findByBookingId(UUID bookingId);

    @Query("SELECT p FROM BookingPassenger p JOIN FETCH p.booking WHERE p.id = :id")
    Optional<BookingPassenger> findByIdWithBooking(@Param("id") UUID id);
}
