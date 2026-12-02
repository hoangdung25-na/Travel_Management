package com.travel.tour.repository;

import com.travel.tour.entity.SeatReservationEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface SeatReservationRepository extends JpaRepository<SeatReservationEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM SeatReservationEntity r WHERE r.bookingId = :bookingId")
    Optional<SeatReservationEntity> findByIdForUpdate(@Param("bookingId") UUID bookingId);
}
