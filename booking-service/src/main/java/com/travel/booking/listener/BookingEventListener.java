package com.travel.booking.listener;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.booking.constant.BookingStatus;
import com.travel.booking.constant.OutboxStatus;
import com.travel.booking.dto.event.PaymentFailedEvent;
import com.travel.booking.dto.event.PaymentProcessedEvent;
import com.travel.booking.dto.event.TourSeatsReservationFailedEvent;
import com.travel.booking.dto.event.TourSeatsReservedEvent;
import com.travel.booking.entity.Booking;
import com.travel.booking.entity.BookingStatusHistory;
import com.travel.booking.entity.OutboxEventEntity;
import com.travel.booking.repository.BookingRepository;
import com.travel.booking.repository.BookingStatusHistoryRepository;
import com.travel.booking.repository.OutboxEventRepository;
import com.travel.booking.service.BookingSagaStateDomainService;
import com.travel.booking.service.impl.BookingServiceImpl;
import com.travel.common.kafka.event.BookingCancelledEvent;
import com.travel.common.kafka.event.PaymentRefundRequestedEvent;
import com.travel.common.kafka.event.PaymentRefundedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class BookingEventListener {

    private final BookingRepository bookingRepository;
    private final BookingStatusHistoryRepository bookingStatusHistoryRepository;
    private final BookingSagaStateDomainService bookingSagaStateDomainService;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = "${app.kafka.topics.tour-seat-events:tour.seat.events}", groupId = "${spring.kafka.consumer.group-id:booking-service-group}")
    @Transactional
    public void handleTourEvents(
            String messagePayload,
            @Header(name = "event-type", required = false) String headerEventType) {
        log.info("Nhận được tin nhắn từ Kafka tour.seat.events (header event-type={}): {}", headerEventType,
                messagePayload);
        JsonNode rootNode = parseJson(messagePayload, "tour.seat.events");
        String eventType = resolveEventType(rootNode, headerEventType);

        switch (eventType) {
            case "TourSeatsReservedEvent" -> {
                TourSeatsReservedEvent event = readValue(messagePayload, TourSeatsReservedEvent.class);
                processTourSeatsReserved(event);
            }
            case "TourSeatsReservationFailedEvent" -> {
                TourSeatsReservationFailedEvent event = readValue(messagePayload,
                        TourSeatsReservationFailedEvent.class);
                processTourSeatsReservationFailed(event);
            }
            case "TourUpdatedEvent", "TourDeletedEvent" ->
                log.debug("Bỏ qua sự kiện catalog {} trên tour.seat.events", eventType);
            default ->
                log.warn("Bỏ qua sự kiện không hỗ trợ trên tour.seat.events: eventType='{}'", eventType);
        }
    }

    @KafkaListener(topics = "${app.kafka.topics.payment-events:payment.events}", groupId = "${spring.kafka.consumer.group-id:booking-service-group}")
    @Transactional
    public void handlePaymentEvents(
            String messagePayload,
            @Header(name = "event-type", required = false) String headerEventType) {
        log.info("Nhận được tin nhắn từ Kafka payment.events (header event-type={}): {}", headerEventType,
                messagePayload);
        JsonNode rootNode = parseJson(messagePayload, "payment.events");
        String eventType = resolveEventType(rootNode, headerEventType);

        switch (eventType) {
            case "PaymentProcessedEvent" -> {
                PaymentProcessedEvent event = readValue(messagePayload, PaymentProcessedEvent.class);
                processPaymentProcessed(event);
            }
            case "PaymentFailedEvent" -> {
                PaymentFailedEvent event = readValue(messagePayload, PaymentFailedEvent.class);
                processPaymentFailed(event);
            }
            case "PaymentRefundedEvent" -> {
                PaymentRefundedEvent event = readValue(messagePayload, PaymentRefundedEvent.class);
                processPaymentRefunded(event);
            }
            case "PaymentRefundRequestedEvent" ->
                log.debug("Bỏ qua PaymentRefundRequestedEvent do chính booking-service phát ra");
            default ->
                log.warn("Bỏ qua sự kiện không hỗ trợ trên payment.events: eventType='{}'", eventType);
        }
    }

    private void processTourSeatsReserved(TourSeatsReservedEvent event) {
        Optional<Booking> optionalBooking = bookingRepository.findByIdWithPassengersForUpdate(event.bookingId());
        if (optionalBooking.isEmpty()) {
            log.warn("Không tìm thấy Booking ID: {} để chuyển trạng thái PAYMENT_PENDING", event.bookingId());
            return;
        }

        Booking booking = optionalBooking.get();
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            // Race condition: Khách/hệ thống đã hủy đơn trong lúc tour-service đang giữ chỗ
            // -> phát bù BookingCancelledEvent để nhả chỗ!
            int seatsToRelease = event.requestedSeats() > 0
                    ? event.requestedSeats()
                    : BookingServiceImpl.countOccupiedSeatsFromEntities(booking.getPassengers());
            BookingCancelledEvent compensatingEvent = BookingCancelledEvent.of(
                    booking.getId(),
                    booking.getBookingCode(),
                    booking.getUserId(),
                    booking.getTourScheduleId(),
                    seatsToRelease,
                    "Phát bù hoàn chỗ do đơn đã bị hủy trước khi nhận TourSeatsReservedEvent");
            saveOutbox("Booking", booking.getId().toString(), BookingCancelledEvent.TYPE, compensatingEvent);
            log.warn(
                    "Saga Race Compensation: Nhận TourSeatsReservedEvent cho Booking {} đã CANCELLED -> phát bù BookingCancelledEvent hoàn {} chỗ",
                    booking.getId(), seatsToRelease);
            return;
        }

        if (booking.getStatus() != BookingStatus.PENDING) {
            log.info("Bỏ qua TourSeatsReservedEvent vì Booking {} đã ở trạng thái {}", booking.getId(),
                    booking.getStatus());
            return;
        }

        BookingStatus prevStatus = booking.getStatus();
        bookingSagaStateDomainService.validateAndTransitionToSeatsReserved(booking);
        bookingRepository.save(booking);
        recordSystemStatusHistory(booking, prevStatus,
                "Hệ thống đã giữ chỗ thành công (" + event.requestedSeats() + " ghế), chờ khách thanh toán");
        log.info("Saga Update: Tour-service giữ chỗ thành công cho Booking ID: {}. Đã chuyển sang PAYMENT_PENDING",
                booking.getId());
    }

    private void processTourSeatsReservationFailed(TourSeatsReservationFailedEvent event) {
        Optional<Booking> optionalBooking = bookingRepository.findByIdForUpdate(event.bookingId());
        if (optionalBooking.isEmpty()) {
            log.warn("Không tìm thấy Booking ID: {} để chuyển trạng thái CANCELLED", event.bookingId());
            return;
        }

        Booking booking = optionalBooking.get();
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.CONFIRMED) {
            return;
        }

        BookingStatus prevStatus = booking.getStatus();
        bookingSagaStateDomainService.validateAndTransitionToCancelled(booking);
        bookingRepository.save(booking);
        recordSystemStatusHistory(booking, prevStatus, "Không thể giữ chỗ: " + event.reason());
        log.warn("Saga Update: Tour-service giữ chỗ thất bại cho Booking ID: {}. Lý do: {}. Đã chuyển sang CANCELLED",
                booking.getId(), event.reason());
    }

    private void processPaymentProcessed(PaymentProcessedEvent event) {
        Optional<Booking> optionalBooking = bookingRepository.findByIdForUpdate(event.bookingId());
        if (optionalBooking.isEmpty()) {
            log.warn("Không tìm thấy Booking ID: {} để xác nhận CONFIRMED", event.bookingId());
            return;
        }

        Booking booking = optionalBooking.get();
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            log.info("Idempotency: Booking {} đã CONFIRMED trước đó", booking.getId());
            return;
        }

        if (booking.getStatus() == BookingStatus.CANCELLED) {
            // Race condition: Thanh toán về muộn sau khi đơn đã quá hạn/hủy -> phát
            // PaymentRefundRequestedEvent
            PaymentRefundRequestedEvent refundRequest = PaymentRefundRequestedEvent.of(
                    event.paymentId(),
                    booking.getId(),
                    event.amount() != null ? event.amount() : booking.getTotalAmount(),
                    "Thanh toán về muộn sau khi đơn đặt tour đã bị hủy/hết hạn giữ chỗ");
            saveOutbox("Booking", booking.getId().toString(), PaymentRefundRequestedEvent.TYPE, refundRequest);
            log.warn(
                    "Saga Late Payment Compensation: Booking {} đã CANCELLED nhưng nhận PaymentProcessedEvent -> phát PaymentRefundRequestedEvent",
                    booking.getId());
            return;
        }

        BookingStatus prevStatus = booking.getStatus();
        bookingSagaStateDomainService.validateAndTransitionToConfirmed(booking);
        bookingRepository.save(booking);
        recordSystemStatusHistory(booking, prevStatus, "Thanh toán thành công, đã xác nhận chỗ và xuất vé điện tử");
        log.info("Saga Complete: Thanh toán thành công cho Booking ID: {}. Đã xác nhận CONFIRMED!", booking.getId());
    }

    private void processPaymentFailed(PaymentFailedEvent event) {
        Optional<Booking> optionalBooking = bookingRepository.findByIdWithPassengersForUpdate(event.bookingId());
        if (optionalBooking.isEmpty()) {
            log.warn("Không tìm thấy Booking ID: {} để hủy đơn", event.bookingId());
            return;
        }

        Booking booking = optionalBooking.get();
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.CONFIRMED) {
            return;
        }

        BookingStatus prevStatus = booking.getStatus();
        bookingSagaStateDomainService.validateAndTransitionToCancelled(booking);
        bookingRepository.save(booking);
        recordSystemStatusHistory(booking, prevStatus, "Thanh toán thất bại: " + event.reason());

        int seatCount = BookingServiceImpl.countOccupiedSeatsFromEntities(booking.getPassengers());
        BookingCancelledEvent cancelEvent = BookingCancelledEvent.of(
                booking.getId(),
                booking.getBookingCode(),
                booking.getUserId(),
                booking.getTourScheduleId(),
                seatCount,
                "Thanh toán thất bại: " + event.reason());
        saveOutbox("Booking", booking.getId().toString(), BookingCancelledEvent.TYPE, cancelEvent);
        log.warn("Saga Compensate: Thanh toán thất bại cho Booking ID: {}. Đã hủy đơn và ghi Outbox hoàn {} chỗ",
                booking.getId(), seatCount);
    }

    private void processPaymentRefunded(PaymentRefundedEvent event) {
        Optional<Booking> optionalBooking = bookingRepository.findByIdWithPassengersForUpdate(event.bookingId());
        if (optionalBooking.isEmpty()) {
            log.warn("Không tìm thấy Booking ID: {} để đồng bộ hoàn tiền", event.bookingId());
            return;
        }

        Booking booking = optionalBooking.get();
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return;
        }

        BookingStatus prevStatus = booking.getStatus();
        bookingSagaStateDomainService.validateAndTransitionToCancelledByAdmin(booking);
        bookingRepository.save(booking);
        recordSystemStatusHistory(booking, prevStatus,
                "Đã hoàn tiền giao dịch: " + (event.reason() != null ? event.reason() : "Hoàn tiền bởi hệ thống"));

        int seatCount = BookingServiceImpl.countOccupiedSeatsFromEntities(booking.getPassengers());
        BookingCancelledEvent cancelEvent = BookingCancelledEvent.of(
                booking.getId(),
                booking.getBookingCode(),
                booking.getUserId(),
                booking.getTourScheduleId(),
                seatCount,
                "Hoàn tiền đơn hàng: " + event.reason());
        saveOutbox("Booking", booking.getId().toString(), BookingCancelledEvent.TYPE, cancelEvent);
        log.info("Saga Refund Sync: Booking {} đã chuyển CANCELLED sau hoàn tiền và phát Outbox hoàn {} chỗ",
                booking.getId(), seatCount);
    }

    private JsonNode parseJson(String messagePayload, String topic) {
        try {
            return objectMapper.readTree(messagePayload);
        } catch (Exception e) {
            throw new IllegalArgumentException("Payload JSON không hợp lệ từ " + topic + ": " + e.getMessage(), e);
        }
    }

    private <T> T readValue(String payload, Class<T> clazz) {
        try {
            return objectMapper.readValue(payload, clazz);
        } catch (Exception e) {
            throw new IllegalArgumentException("Lỗi giải mã " + clazz.getSimpleName() + ": " + e.getMessage(), e);
        }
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

    private void recordSystemStatusHistory(Booking booking, BookingStatus prevStatus, String reason) {
        if (booking.getId() == null || prevStatus == booking.getStatus()) {
            return;
        }
        BookingStatusHistory history = BookingStatusHistory.builder()
                .bookingId(booking.getId())
                .fromStatus(prevStatus)
                .toStatus(booking.getStatus())
                .changedByUserId(null)
                .changedByRole("SYSTEM_SAGA")
                .reason(reason)
                .build();
        bookingStatusHistoryRepository.save(history);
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
