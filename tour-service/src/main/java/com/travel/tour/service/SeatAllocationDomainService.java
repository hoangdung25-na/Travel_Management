package com.travel.tour.service;

import java.util.UUID;

public interface SeatAllocationDomainService {

    /**
     * Trừ/giữ chỗ nguyên tố có chống trùng lặp (Idempotent) theo bookingId.
     */
    boolean reserveSeats(UUID bookingId, UUID scheduleId, int requestedSeats);

    /**
     * Hoàn chỗ nguyên tố có chống trùng lặp (Idempotent) theo bookingId.
     * Chỉ cộng lại chỗ nếu bản ghi seat_reservations đang ở trạng thái RESERVED.
     */
    boolean releaseSeats(UUID bookingId, UUID scheduleId, int releasedSeats);

    /**
     * Trừ/giữ chỗ trực tiếp theo scheduleId (dùng cho internal/legacy test).
     */
    boolean reserveSeats(UUID scheduleId, int requestedSeats);

    /**
     * Hoàn chỗ trực tiếp theo scheduleId (dùng cho internal/legacy test).
     */
    void releaseSeats(UUID scheduleId, int releasedSeats);
}
