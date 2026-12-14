package com.travel.booking.scheduler;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.booking.constant.BookingStatus;
import com.travel.booking.constant.OutboxStatus;
import com.travel.booking.entity.Booking;
import com.travel.booking.entity.BookingStatusHistory;
import com.travel.booking.entity.OutboxEventEntity;
import com.travel.booking.repository.BookingRepository;
import com.travel.booking.repository.BookingStatusHistoryRepository;
import com.travel.booking.repository.OutboxEventRepository;
import com.travel.booking.service.impl.BookingServiceImpl;
import com.travel.common.kafka.event.BookingCancelledEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

/**
 * Tự động quét và hủy các đơn PENDING / PAYMENT_PENDING đã quá hạn giữ chỗ (expires_at <= NOW()).
 * Sử dụng FOR UPDATE SKIP LOCKED + lặp batch theo TransactionTemplate ngắn để xử lý kịp lưu lượng cao
 * và chạy an toàn trên nhiều instance booking-service.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingExpiryScheduler {

    private static final int BATCH_SIZE = 50;
    private static final int MAX_BATCHES_PER_TICK = 20;
    private static final String TIMEOUT_REASON = "Hệ thống tự động hủy đơn do quá thời gian giữ chỗ thanh toán";

    private final BookingRepository bookingRepository;
    private final BookingStatusHistoryRepository bookingStatusHistoryRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private TransactionTemplate transactionTemplate;

    @Scheduled(fixedDelayString = "${app.booking.expiry-check-interval-ms:30000}")
    public void cancelExpiredBookings() {
        for (int batch = 0; batch < MAX_BATCHES_PER_TICK; batch++) {
            int processed = (transactionTemplate != null) ? runBatchInTx() : processSingleBatch();
            if (processed < BATCH_SIZE) {
                break;
            }
        }
    }

    private int runBatchInTx() {
        Integer count = transactionTemplate.execute(status -> processSingleBatch());
        return count != null ? count : 0;
    }

    int processSingleBatch() {
        List<Booking> expiredBookings = bookingRepository.lockExpiredBookings(BATCH_SIZE);
        if (expiredBookings.isEmpty()) {
            return 0;
        }

        log.info("BookingExpiryScheduler: phát hiện {} đơn đặt tour quá hạn giữ chỗ cần tự động hủy", expiredBookings.size());

        for (Booking booking : expiredBookings) {
            BookingStatus prevStatus = booking.getStatus();
            if (prevStatus != BookingStatus.PENDING && prevStatus != BookingStatus.PAYMENT_PENDING) {
                continue;
            }

            booking.setStatus(BookingStatus.CANCELLED);
            bookingRepository.save(booking);

            BookingStatusHistory history = BookingStatusHistory.builder()
                    .bookingId(booking.getId())
                    .fromStatus(prevStatus)
                    .toStatus(BookingStatus.CANCELLED)
                    .changedByUserId(null)
                    .changedByRole("SYSTEM_TIMEOUT")
                    .reason(TIMEOUT_REASON)
                    .build();
            bookingStatusHistoryRepository.save(history);

            int seatCount = BookingServiceImpl.countOccupiedSeatsFromEntities(booking.getPassengers());
            BookingCancelledEvent cancelEvent = BookingCancelledEvent.of(
                    booking.getId(),
                    booking.getBookingCode(),
                    booking.getUserId(),
                    booking.getTourScheduleId(),
                    seatCount,
                    TIMEOUT_REASON
            );

            try {
                String payloadJson = objectMapper.writeValueAsString(cancelEvent);
                OutboxEventEntity outbox = OutboxEventEntity.builder()
                        .aggregateType("Booking")
                        .aggregateId(booking.getId().toString())
                        .eventType(BookingCancelledEvent.TYPE)
                        .payload(payloadJson)
                        .status(OutboxStatus.PENDING)
                        .build();
                outboxEventRepository.save(outbox);
                log.info("Đã tự động hủy đơn quá hạn {} (ID: {}, {} -> CANCELLED) và ghi Outbox hoàn {} chỗ",
                        booking.getBookingCode(), booking.getId(), prevStatus, seatCount);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Lỗi serialize BookingCancelledEvent cho đơn quá hạn " + booking.getId(), e);
            }
        }
        return expiredBookings.size();
    }
}
