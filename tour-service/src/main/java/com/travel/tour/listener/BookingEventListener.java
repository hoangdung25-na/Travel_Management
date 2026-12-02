package com.travel.tour.listener;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.kafka.event.TourSeatsReservationFailedEvent;
import com.travel.common.kafka.event.TourSeatsReservedEvent;
import com.travel.tour.constant.OutboxStatus;
import com.travel.tour.dto.event.BookingCancelledEvent;
import com.travel.tour.dto.event.BookingCreatedEvent;
import com.travel.tour.entity.OutboxEventEntity;
import com.travel.tour.repository.OutboxEventRepository;
import com.travel.tour.service.SeatAllocationDomainService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class BookingEventListener {

    private final SeatAllocationDomainService seatAllocationDomainService;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${app.kafka.topics.booking-events:booking.events}",
            groupId = "${spring.kafka.consumer.group-id:tour-service-group}"
    )
    @Transactional
    public void handleBookingEvents(
            String messagePayload,
            @Header(name = "event-type", required = false) String headerEventType
    ) {
        log.info("Nhận được tin nhắn từ Kafka booking.events (header event-type={}): {}", headerEventType, messagePayload);

        JsonNode rootNode;
        try {
            rootNode = objectMapper.readTree(messagePayload);
        } catch (Exception e) {
            throw new IllegalArgumentException("Payload JSON không hợp lệ từ booking.events: " + e.getMessage(), e);
        }

        String eventType = resolveEventType(rootNode, headerEventType);
        switch (eventType) {
            case "BookingCreatedEvent" -> processBookingCreated(messagePayload, rootNode);
            case "BookingCancelledEvent" -> processBookingCancelled(messagePayload);
            default -> log.warn("Bỏ qua sự kiện không hỗ trợ từ booking.events: eventType='{}'", eventType);
        }
    }

    /**
     * Overload tiện lợi cho unit test gọi trực tiếp không có Kafka header.
     */
    @Transactional
    public void handleBookingEvents(String messagePayload) {
        handleBookingEvents(messagePayload, null);
    }

    private String resolveEventType(JsonNode rootNode, String headerEventType) {
        if (rootNode.hasNonNull("eventType") && !rootNode.get("eventType").asText().isBlank()) {
            return rootNode.get("eventType").asText().trim();
        }
        if (headerEventType != null && !headerEventType.isBlank()) {
            return headerEventType.trim();
        }
        return "";
    }

    private void processBookingCreated(String messagePayload, JsonNode rootNode) {
        BookingCreatedEvent event;
        try {
            event = objectMapper.readValue(messagePayload, BookingCreatedEvent.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("Lỗi giải mã BookingCreatedEvent: " + e.getMessage(), e);
        }

        UUID bookingId = event.getBookingId();
        UUID scheduleId = event.resolveScheduleId();
        int requestedSeats = event.resolveRequestedSeats();
        UUID userId = rootNode.hasNonNull("userId") ? UUID.fromString(rootNode.get("userId").asText()) : null;

        if (bookingId == null || scheduleId == null) {
            log.warn("Bỏ qua BookingCreatedEvent thiếu bookingId={} hoặc scheduleId={}", bookingId, scheduleId);
            return;
        }

        try {
            // 1. Giữ chỗ nguyên tử có Idempotency theo bookingId + Pessimistic Lock trên schedule
            seatAllocationDomainService.reserveSeats(bookingId, scheduleId, requestedSeats);

            // 2. Ghi TourSeatsReservedEvent vào Outbox (partition key = bookingId)
            TourSeatsReservedEvent reservedEvent = TourSeatsReservedEvent.of(
                    bookingId,
                    userId,
                    scheduleId,
                    requestedSeats,
                    event.resolveTotalPrice()
            );
            saveOutbox("Booking", bookingId.toString(), TourSeatsReservedEvent.TYPE, reservedEvent);
            log.info("Giữ {} chỗ thành công cho Booking ID: {} trên Schedule ID: {}", requestedSeats, bookingId, scheduleId);

        } catch (BusinessException ex) {
            log.warn("Giữ chỗ thất bại cho Booking ID: {}. Lý do: {}", bookingId, ex.getMessage());

            TourSeatsReservationFailedEvent failedEvent = TourSeatsReservationFailedEvent.of(
                    bookingId,
                    scheduleId,
                    requestedSeats,
                    ex.getMessage()
            );
            saveOutbox("Booking", bookingId.toString(), TourSeatsReservationFailedEvent.TYPE, failedEvent);
        }
    }

    private void processBookingCancelled(String messagePayload) {
        BookingCancelledEvent event;
        try {
            event = objectMapper.readValue(messagePayload, BookingCancelledEvent.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("Lỗi giải mã BookingCancelledEvent: " + e.getMessage(), e);
        }

        UUID bookingId = event.getBookingId();
        UUID scheduleId = event.resolveScheduleId();
        int releasedSeats = event.resolveRequestedSeats();
        if (bookingId == null || scheduleId == null) {
            log.warn("Bỏ qua BookingCancelledEvent thiếu bookingId={} hoặc scheduleId={}", bookingId, scheduleId);
            return;
        }

        boolean released = seatAllocationDomainService.releaseSeats(bookingId, scheduleId, releasedSeats);
        if (released) {
            log.info("Đã hoàn trả {} chỗ thành công cho Schedule ID: {} (Booking hủy: {})",
                    releasedSeats, scheduleId, bookingId);
        } else {
            log.info("Không cần hoàn thêm chỗ cho Booking {} (đã hoàn trước đó hoặc chưa từng giữ chỗ)", bookingId);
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
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Lỗi đóng gói JSON Outbox Event " + eventType + ": " + e.getMessage(), e);
        }
    }
}
