package com.travel.booking.repository;

import com.travel.booking.entity.BookingStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface BookingStatusHistoryRepository extends JpaRepository<BookingStatusHistory, UUID> {

    List<BookingStatusHistory> findByBookingIdOrderByChangedAtAsc(UUID bookingId);

    List<BookingStatusHistory> findByBookingIdInOrderByChangedAtAsc(Collection<UUID> bookingIds);
}
