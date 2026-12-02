package com.travel.booking.publisher;

import com.travel.booking.constant.OutboxStatus;
import com.travel.booking.entity.OutboxEventEntity;
import com.travel.booking.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxPublisherScheduler {

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Value("${app.kafka.topics.booking-events:booking.events}")
    private String bookingEventsTopic;

    @Value("${app.kafka.topics.payment-events:payment.events}")
    private String paymentEventsTopic;

    private static final int BATCH_SIZE = 50;
    private static final int MAX_RETRIES = 10;
    private static final long SEND_TIMEOUT_SECONDS = 5L;

    @Scheduled(fixedDelay = 2000)
    @Transactional
    public void publishOutboxEvents() {
        List<OutboxEventEntity> pendingEvents = outboxEventRepository.lockPendingBatch(BATCH_SIZE);
        if (pendingEvents.isEmpty()) {
            return;
        }

        log.info("Outbox Poller (booking-service): khóa được {} bản tin PENDING để gửi Kafka", pendingEvents.size());

        for (OutboxEventEntity event : pendingEvents) {
            String targetTopic = resolveTopic(event.getEventType());
            try {
                ProducerRecord<String, String> record = new ProducerRecord<>(
                        targetTopic,
                        event.getAggregateId(),
                        event.getPayload()
                );
                record.headers().add(new RecordHeader("event-type", event.getEventType().getBytes(StandardCharsets.UTF_8)));

                // Chờ Kafka broker xác nhận ghi đĩa (ACK) đồng bộ trong 5s rồi mới đánh dấu PROCESSED
                kafkaTemplate.send(record).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);

                event.setStatus(OutboxStatus.PROCESSED);
                event.setProcessedAt(OffsetDateTime.now());
                event.setLastError(null);
                outboxEventRepository.save(event);
                log.info("Đã gửi thành công Outbox Event ID: {} (Type: {}) sang topic '{}'",
                        event.getId(), event.getEventType(), targetTopic);
            } catch (Exception e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                int nextRetry = (event.getRetryCount() != null ? event.getRetryCount() : 0) + 1;
                event.setRetryCount(nextRetry);
                event.setLastError(truncateError(e.getMessage()));

                if (nextRetry >= MAX_RETRIES) {
                    event.setStatus(OutboxStatus.FAILED);
                    log.error("Outbox Event ID {} vượt quá {} lần thử lại -> chuyển FAILED. Lỗi: {}",
                            event.getId(), MAX_RETRIES, e.getMessage());
                } else {
                    long backoffSeconds = Math.min(300L, 1L << Math.min(nextRetry, 8));
                    event.setNextAttemptAt(OffsetDateTime.now().plusSeconds(backoffSeconds));
                    log.warn("Lỗi gửi Outbox Event ID {} (lần {}/{}). Sẽ thử lại sau {}s. Lỗi: {}",
                            event.getId(), nextRetry, MAX_RETRIES, backoffSeconds, e.getMessage());
                }
                outboxEventRepository.save(event);
            }
        }
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void cleanupProcessedOutboxEvents() {
        OffsetDateTime cutoff = OffsetDateTime.now().minusDays(7);
        int deleted = outboxEventRepository.deleteByStatusAndProcessedAtBefore(OutboxStatus.PROCESSED, cutoff);
        if (deleted > 0) {
            log.info("Đã dọn dẹp {} bản ghi Outbox PROCESSED cũ hơn 7 ngày tại booking-service", deleted);
        }
    }

    private String resolveTopic(String eventType) {
        if ("PaymentRefundRequestedEvent".equals(eventType)) {
            return paymentEventsTopic;
        }
        return bookingEventsTopic;
    }

    private String truncateError(String message) {
        if (message == null) return null;
        return message.length() <= 1000 ? message : message.substring(0, 1000);
    }
}
