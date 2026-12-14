package com.travel.tour.publisher;

import com.travel.tour.constant.OutboxStatus;
import com.travel.tour.entity.OutboxEventEntity;
import com.travel.tour.repository.OutboxEventRepository;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxPublisherScheduler {

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Value("${app.kafka.topics.tour-seat-events:tour.seat.events}")
    private String tourSeatEventsTopic = "tour.seat.events";

    @Value("${app.kafka.topics.tour-catalog-events:tour.catalog.events}")
    private String tourCatalogEventsTopic = "tour.catalog.events";

    private static final int BATCH_SIZE = 50;
    private static final int MAX_RETRIES = 10;
    private static final long SEND_TIMEOUT_SECONDS = 5L;

    private record PendingDispatch(OutboxEventEntity event, String topic, CompletableFuture<?> future) {}

    @Scheduled(fixedDelay = 2000)
    @Transactional
    public void publishOutboxEvents() {
        List<OutboxEventEntity> pendingEvents = outboxEventRepository.lockPendingBatch(BATCH_SIZE);
        if (pendingEvents.isEmpty()) {
            return;
        }

        log.info("Outbox Poller (tour-service): khóa được {} bản tin PENDING để gửi song song sang Kafka", pendingEvents.size());

        List<PendingDispatch> dispatches = new ArrayList<>(pendingEvents.size());
        for (OutboxEventEntity event : pendingEvents) {
            String targetTopic = resolveTopic(event.getEventType());
            try {
                ProducerRecord<String, String> record = new ProducerRecord<>(
                        targetTopic,
                        event.getAggregateId(),
                        event.getPayload()
                );
                record.headers().add(new RecordHeader("event-type", event.getEventType().getBytes(StandardCharsets.UTF_8)));
                CompletableFuture<?> future = kafkaTemplate.send(record);
                dispatches.add(new PendingDispatch(event, targetTopic, future));
            } catch (Exception ex) {
                dispatches.add(new PendingDispatch(event, targetTopic, CompletableFuture.failedFuture(ex)));
            }
        }

        // Chờ toàn bộ batch ACK song song tối đa 5s thay vì chờ tuần tự 50 * 5s = 250s
        try {
            CompletableFuture.allOf(dispatches.stream().map(PendingDispatch::future).toArray(CompletableFuture[]::new))
                    .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // Lỗi từng bản ghi được xử lý độc lập ở vòng lặp bên dưới
        }

        OffsetDateTime now = OffsetDateTime.now();
        for (PendingDispatch dispatch : dispatches) {
            OutboxEventEntity event = dispatch.event();
            CompletableFuture<?> future = dispatch.future();
            if (future.isDone() && !future.isCompletedExceptionally() && !future.isCancelled()) {
                event.setStatus(OutboxStatus.PROCESSED);
                event.setProcessedAt(now);
                event.setLastError(null);
                log.info("Đã gửi thành công Outbox Event ID: {} (Type: {}) sang topic '{}'",
                        event.getId(), event.getEventType(), dispatch.topic());
            } else {
                String errMsg = extractErrorMessage(future);
                int nextRetry = (event.getRetryCount() != null ? event.getRetryCount() : 0) + 1;
                event.setRetryCount(nextRetry);
                event.setLastError(truncateError(errMsg));

                if (nextRetry >= MAX_RETRIES) {
                    event.setStatus(OutboxStatus.FAILED);
                    log.error("Outbox Event ID {} vượt quá {} lần thử lại -> chuyển FAILED. Lỗi: {}",
                            event.getId(), MAX_RETRIES, errMsg);
                } else {
                    long backoffSeconds = Math.min(300L, 1L << Math.min(nextRetry, 8));
                    event.setNextAttemptAt(now.plusSeconds(backoffSeconds));
                    log.warn("Lỗi gửi Outbox Event ID {} (lần {}/{}). Sẽ thử lại sau {}s. Lỗi: {}",
                            event.getId(), nextRetry, MAX_RETRIES, backoffSeconds, errMsg);
                }
            }
        }
        outboxEventRepository.saveAll(pendingEvents);
    }

    private String extractErrorMessage(CompletableFuture<?> future) {
        if (!future.isDone()) {
            return "Kafka send timed out after " + SEND_TIMEOUT_SECONDS + "s";
        }
        try {
            future.getNow(null);
            return "Unknown Kafka error";
        } catch (Exception ex) {
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            return cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName();
        }
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void cleanupProcessedOutboxEvents() {
        OffsetDateTime cutoff = OffsetDateTime.now().minusDays(7);
        int deleted = outboxEventRepository.deleteByStatusAndProcessedAtBefore(OutboxStatus.PROCESSED, cutoff);
        if (deleted > 0) {
            log.info("Đã dọn dẹp {} bản ghi Outbox PROCESSED cũ hơn 7 ngày tại tour-service", deleted);
        }
    }

    private String resolveTopic(String eventType) {
        if ("TourUpdatedEvent".equals(eventType) || "TourDeletedEvent".equals(eventType)) {
            return tourCatalogEventsTopic;
        }
        return tourSeatEventsTopic;
    }

    private String truncateError(String message) {
        if (message == null) return null;
        return message.length() <= 1000 ? message : message.substring(0, 1000);
    }
}
