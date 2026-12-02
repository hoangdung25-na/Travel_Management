package com.travel.payment.listener;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.common.kafka.event.PaymentRefundRequestedEvent;
import com.travel.common.kafka.event.TourSeatsReservedEvent;
import com.travel.payment.constant.PaymentMethod;
import com.travel.payment.constant.PaymentStatus;
import com.travel.payment.entity.Payment;
import com.travel.payment.repository.PaymentRepository;
import com.travel.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kafka Event Listener tiêu thụ sự kiện Saga cho payment-service:
 * 1. TourSeatsReservedEvent (tour.seat.events): khởi tạo sẵn bản ghi Payment PENDING với số tiền & userId chuẩn.
 * 2. PaymentRefundRequestedEvent (payment.events): tự động hoàn tiền cho các giao dịch thanh toán về muộn.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentEventListener {

    private final ObjectMapper objectMapper;
    private final PaymentRepository paymentRepository;
    private final PaymentService paymentService;

    @KafkaListener(
            topics = "${app.kafka.topics.tour-seat-events:tour.seat.events}",
            groupId = "${spring.kafka.consumer.group-id:payment-service-group}"
    )
    @Transactional
    public void handleTourEvents(
            String messagePayload,
            @Header(name = "event-type", required = false) String headerEventType
    ) {
        log.info("Payment-service nhận sự kiện từ tour.seat.events (event-type={}): {}", headerEventType, messagePayload);
        try {
            JsonNode rootNode = objectMapper.readTree(messagePayload);
            String eventType = resolveEventType(rootNode, headerEventType);

            if (TourSeatsReservedEvent.TYPE.equals(eventType)) {
                TourSeatsReservedEvent event = objectMapper.readValue(messagePayload, TourSeatsReservedEvent.class);
                if (event.bookingId() != null && event.totalAmount() != null
                        && !paymentRepository.existsByBookingId(event.bookingId())) {
                    Payment preCreated = Payment.builder()
                            .bookingId(event.bookingId())
                            .userId(event.userId())
                            .amount(event.totalAmount())
                            .paymentMethod(PaymentMethod.VNPAY)
                            .status(PaymentStatus.PENDING)
                            .build();
                    paymentRepository.save(preCreated);
                    log.info("Đã khởi tạo sẵn bản ghi Payment PENDING cho bookingId={}, amount={}",
                            event.bookingId(), event.totalAmount());
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Lỗi xử lý sự kiện tour.seat.events tại payment-service: " + e.getMessage(), e);
        }
    }

    @KafkaListener(
            topics = "${app.kafka.topics.payment-events:payment.events}",
            groupId = "${spring.kafka.consumer.group-id:payment-service-group}"
    )
    @Transactional
    public void handlePaymentEvents(
            String messagePayload,
            @Header(name = "event-type", required = false) String headerEventType
    ) {
        try {
            JsonNode rootNode = objectMapper.readTree(messagePayload);
            String eventType = resolveEventType(rootNode, headerEventType);

            if (PaymentRefundRequestedEvent.TYPE.equals(eventType)) {
                PaymentRefundRequestedEvent event = objectMapper.readValue(messagePayload, PaymentRefundRequestedEvent.class);
                log.warn("Nhận PaymentRefundRequestedEvent cho bookingId={} -> tự động hoàn tiền", event.bookingId());
                if (event.bookingId() != null) {
                    paymentService.refundPaymentByBookingId(event.bookingId(), event.reason());
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Lỗi xử lý sự kiện payment.events tại payment-service: " + e.getMessage(), e);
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
}
