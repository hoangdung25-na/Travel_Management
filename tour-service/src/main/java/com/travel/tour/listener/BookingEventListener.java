package com.travel.tour.listener;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.common.core.exception.BusinessException;
import com.travel.tour.constant.OutboxStatus;
import com.travel.tour.dto.event.BookingCancelledEvent;
import com.travel.tour.dto.event.BookingCreatedEvent;
import com.travel.tour.entity.OutboxEventEntity;
import com.travel.tour.repository.OutboxEventRepository;
import com.travel.tour.service.SeatAllocationDomainService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class BookingEventListener {

    private final SeatAllocationDomainService seatAllocationDomainService;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = "${app.kafka.topics.booking-events:booking.events}", groupId = "${spring.kafka.consumer.group-id:tour-service-group}")
    @Transactional
    public void handleBookingEvents(String messagePayload) {
        log.info("Nhận được tin nhắn từ Kafka booking-events: {}", messagePayload);

        JsonNode rootNode;
        try {
            rootNode = objectMapper.readTree(messagePayload);
        } catch (Exception e) {
            log.error("Lỗi đọc cấu trúc JSON từ booking-events: {}", e.getMessage(), e);
            return;
        }

        String eventType = rootNode.has("eventType") ? rootNode.get("eventType").asText() : "";
        String status = rootNode.has("status") ? rootNode.get("status").asText() : "";

        if ("BookingCancelledEvent".equals(eventType) || "CANCELLED".equalsIgnoreCase(status)) {
            processBookingCancelled(messagePayload);
        } else {
            processBookingCreated(messagePayload);
        }
    }

    private void processBookingCreated(String messagePayload) {
        BookingCreatedEvent event;
        try {
            event = objectMapper.readValue(messagePayload, BookingCreatedEvent.class);
        } catch (Exception e) {
            log.error("Lỗi giải mã bản tin BookingCreatedEvent: {}", e.getMessage(), e);
            return;
        }

        UUID scheduleId = event.resolveScheduleId();
        int requestedSeats = event.resolveRequestedSeats();
        if (scheduleId == null) {
            log.warn("Bỏ qua BookingCreatedEvent của Booking {} do thiếu scheduleId", event.getBookingId());
            return;
        }

        try {
            // 1. Trừ/giữ chỗ nguyên tố dưới CSDL (có Pessimistic Lock)
            seatAllocationDomainService.reserveSeats(scheduleId, requestedSeats);

            // 2. Ghi TourSeatsReservedEvent vào outbox
            Map<String, Object> reservedPayload = new HashMap<>();
            reservedPayload.put("eventType", "TourSeatsReservedEvent");
            reservedPayload.put("bookingId", event.getBookingId());
            reservedPayload.put("scheduleId", scheduleId);
            reservedPayload.put("requestedSeats", requestedSeats);
            reservedPayload.put("totalPrice", event.resolveTotalPrice());

            saveOutbox("TourSchedule", scheduleId.toString(), "TourSeatsReservedEvent", reservedPayload);
            log.info("Giữ {} chỗ thành công cho Booking ID: {} trên Schedule ID: {}", requestedSeats, event.getBookingId(), scheduleId);

        } catch (BusinessException ex) {
            log.warn("Giữ chỗ thất bại cho Booking ID: {}. Lý do: {}", event.getBookingId(), ex.getMessage());

            Map<String, Object> failedPayload = new HashMap<>();
            failedPayload.put("eventType", "TourSeatsReservationFailedEvent");
            failedPayload.put("bookingId", event.getBookingId());
            failedPayload.put("scheduleId", scheduleId);
            failedPayload.put("requestedSeats", requestedSeats);
            failedPayload.put("reason", ex.getMessage());

            saveOutbox("TourSchedule", scheduleId.toString(), "TourSeatsReservationFailedEvent", failedPayload);
        } catch (Exception ex) {
            log.error("Lỗi không xác định khi xử lý giữ chỗ Booking ID {}: {}", event.getBookingId(), ex.getMessage(), ex);

            Map<String, Object> failedPayload = new HashMap<>();
            failedPayload.put("eventType", "TourSeatsReservationFailedEvent");
            failedPayload.put("bookingId", event.getBookingId());
            failedPayload.put("scheduleId", scheduleId);
            failedPayload.put("requestedSeats", requestedSeats);
            failedPayload.put("reason", "Lỗi hệ thống khi giữ chỗ: " + ex.getMessage());

            saveOutbox("TourSchedule", scheduleId.toString(), "TourSeatsReservationFailedEvent", failedPayload);
        }
    }

    private void processBookingCancelled(String messagePayload) {
        BookingCancelledEvent event;
        try {
            event = objectMapper.readValue(messagePayload, BookingCancelledEvent.class);
        } catch (Exception e) {
            log.error("Lỗi giải mã bản tin BookingCancelledEvent: {}", e.getMessage(), e);
            return;
        }

        UUID scheduleId = event.resolveScheduleId();
        int releasedSeats = event.resolveRequestedSeats();
        if (scheduleId == null) {
            log.warn("Bỏ qua BookingCancelledEvent của Booking {} do thiếu scheduleId", event.getBookingId());
            return;
        }

        try {
            seatAllocationDomainService.releaseSeats(scheduleId, releasedSeats);
            log.info("Đã hoàn trả {} chỗ thành công cho Schedule ID: {} (Booking hủy: {})",
                    releasedSeats, scheduleId, event.getBookingId());
        } catch (Exception ex) {
            log.error("Lỗi khi hoàn trả chỗ cho Schedule ID {} (Booking {}): {}",
                    scheduleId, event.getBookingId(), ex.getMessage(), ex);
        }
    }

    private void saveOutbox(String aggregateType, String aggregateId, String eventType, Object payloadObj) {
        try {
            String payloadJson = objectMapper.writeValueAsString(payloadObj);
            OutboxEventEntity outboxEvent = OutboxEventEntity.builder()
                    .aggregateType(aggregateType)
                    .aggregateId(aggregateId)
                    .eventType(eventType)
                    .payload(payloadJson)
                    .status(OutboxStatus.PENDING)
                    .build();
            outboxEventRepository.save(outboxEvent);
        } catch (Exception e) {
            log.error("Lỗi đóng gói JSON Outbox Event: {}", e.getMessage(), e);
        }
    }
}
