package com.travel.tour.service.impl;

import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import com.travel.tour.constant.SeatReservationStatus;
import com.travel.tour.constant.TourStatus;
import com.travel.tour.entity.SeatReservationEntity;
import com.travel.tour.entity.TourScheduleEntity;
import com.travel.tour.repository.SeatReservationRepository;
import com.travel.tour.repository.TourScheduleRepository;
import com.travel.tour.service.SeatAllocationDomainService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class SeatAllocationDomainServiceImpl implements SeatAllocationDomainService {

    private final TourScheduleRepository tourScheduleRepository;
    private final SeatReservationRepository seatReservationRepository;

    @Override
    @Transactional
    public boolean reserveSeats(UUID bookingId, UUID scheduleId, int requestedSeats) {
        if (bookingId == null) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST, "bookingId không được để trống");
        }
        validatePositiveSeats(requestedSeats);

        Optional<SeatReservationEntity> existingOpt = seatReservationRepository.findByIdForUpdate(bookingId);
        if (existingOpt.isPresent()) {
            SeatReservationEntity existing = existingOpt.get();
            if (existing.getStatus() == SeatReservationStatus.RESERVED) {
                log.info("Idempotency hit: Booking {} đã được giữ {} chỗ trên Schedule {} trước đó",
                        bookingId, existing.getSeats(), existing.getScheduleId());
                return true;
            }
            throw BusinessException.of(ErrorCode.BOOKING_CANCELLED,
                    "Đơn hàng " + bookingId + " đã bị hủy trước khi giữ chỗ");
        }

        TourScheduleEntity schedule = lockAndValidateScheduleForReservation(scheduleId, requestedSeats);
        schedule.setAvailableSeats(schedule.getAvailableSeats() - requestedSeats);
        tourScheduleRepository.save(schedule);

        SeatReservationEntity reservation = SeatReservationEntity.builder()
                .bookingId(bookingId)
                .scheduleId(scheduleId)
                .seats(requestedSeats)
                .status(SeatReservationStatus.RESERVED)
                .build();
        seatReservationRepository.save(reservation);

        log.info("Giữ {} chỗ thành công cho Booking {} trên Schedule {}. Chỗ còn lại: {}",
                requestedSeats, bookingId, scheduleId, schedule.getAvailableSeats());
        return true;
    }

    @Override
    @Transactional
    public boolean releaseSeats(UUID bookingId, UUID scheduleId, int releasedSeats) {
        if (bookingId == null) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST, "bookingId không được để trống");
        }

        Optional<SeatReservationEntity> existingOpt = seatReservationRepository.findByIdForUpdate(bookingId);
        if (existingOpt.isEmpty()) {
            // Đơn bị hủy trước khi kịp giữ chỗ (hoặc giữ chỗ thất bại): đánh dấu RELEASED với 0 ghế để chặn event đến muộn
            if (scheduleId != null) {
                seatReservationRepository.save(SeatReservationEntity.builder()
                        .bookingId(bookingId)
                        .scheduleId(scheduleId)
                        .seats(0)
                        .status(SeatReservationStatus.RELEASED)
                        .build());
            }
            log.info("Booking {} chưa từng giữ chỗ thành công -> không cộng thêm chỗ vào Schedule {}", bookingId, scheduleId);
            return false;
        }

        SeatReservationEntity reservation = existingOpt.get();
        if (reservation.getStatus() == SeatReservationStatus.RELEASED) {
            log.info("Idempotency hit: Booking {} đã được hoàn chỗ trước đó -> bỏ qua", bookingId);
            return false;
        }

        int seatsToRestore = reservation.getSeats() > 0 ? reservation.getSeats() : Math.max(0, releasedSeats);
        if (seatsToRestore > 0) {
            TourScheduleEntity schedule = tourScheduleRepository.findByIdWithLock(reservation.getScheduleId())
                    .orElseThrow(() -> BusinessException.of(ErrorCode.TOUR_SCHEDULE_NOT_FOUND,
                            "Không tìm thấy lịch khởi hành với ID: " + reservation.getScheduleId()));

            int newAvailableSeats = Math.min(schedule.getTotalSeats(), schedule.getAvailableSeats() + seatsToRestore);
            schedule.setAvailableSeats(newAvailableSeats);
            tourScheduleRepository.save(schedule);
            log.info("Hoàn {} chỗ thành công cho Schedule {} (Booking {}). Chỗ còn lại: {}",
                    seatsToRestore, reservation.getScheduleId(), bookingId, newAvailableSeats);
        }

        reservation.setStatus(SeatReservationStatus.RELEASED);
        seatReservationRepository.save(reservation);
        return true;
    }

    @Override
    @Transactional
    public boolean reserveSeats(UUID scheduleId, int requestedSeats) {
        log.info("Thực hiện giữ chỗ cho Lịch trình ID: {}, số chỗ yêu cầu: {}", scheduleId, requestedSeats);
        validatePositiveSeats(requestedSeats);

        TourScheduleEntity schedule = lockAndValidateScheduleForReservation(scheduleId, requestedSeats);
        schedule.setAvailableSeats(schedule.getAvailableSeats() - requestedSeats);
        tourScheduleRepository.save(schedule);
        log.info("Giữ chỗ thành công. Số chỗ còn lại của Lịch trình ID {}: {}", scheduleId, schedule.getAvailableSeats());
        return true;
    }

    @Override
    @Transactional
    public void releaseSeats(UUID scheduleId, int releasedSeats) {
        log.info("Thực hiện hoàn chỗ cho Lịch trình ID: {}, số lượng hoàn: {}", scheduleId, releasedSeats);
        validatePositiveSeats(releasedSeats);

        TourScheduleEntity schedule = tourScheduleRepository.findByIdWithLock(scheduleId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.TOUR_SCHEDULE_NOT_FOUND,
                        "Không tìm thấy lịch khởi hành với ID: " + scheduleId));

        int newAvailableSeats = Math.min(schedule.getTotalSeats(), schedule.getAvailableSeats() + releasedSeats);
        schedule.setAvailableSeats(newAvailableSeats);
        tourScheduleRepository.save(schedule);
        log.info("Hoàn chỗ thành công. Số chỗ còn lại của Lịch trình ID {}: {}", scheduleId, schedule.getAvailableSeats());
    }

    private TourScheduleEntity lockAndValidateScheduleForReservation(UUID scheduleId, int requestedSeats) {
        TourScheduleEntity schedule = tourScheduleRepository.findByIdWithLock(scheduleId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.TOUR_SCHEDULE_NOT_FOUND,
                        "Không tìm thấy lịch khởi hành với ID: " + scheduleId));

        if (schedule.getTour() == null || schedule.getTour().getStatus() != TourStatus.PUBLISHED) {
            throw BusinessException.of(ErrorCode.TOUR_NOT_PUBLISHED, "Chuyến đi này hiện không mở bán.");
        }

        if (schedule.getDepartureTime() != null && !schedule.getDepartureTime().isAfter(OffsetDateTime.now())) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST, "Lịch khởi hành đã qua thời gian xuất phát, không thể giữ chỗ.");
        }

        if (schedule.getAvailableSeats() < requestedSeats) {
            throw BusinessException.of(ErrorCode.TOUR_SEATS_INSUFFICIENT,
                    String.format("Không đủ chỗ trống. Số chỗ còn lại: %d, Số chỗ yêu cầu: %d",
                            schedule.getAvailableSeats(), requestedSeats));
        }

        return schedule;
    }

    private void validatePositiveSeats(int seats) {
        if (seats <= 0) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST, "Số chỗ yêu cầu phải lớn hơn 0");
        }
    }
}
