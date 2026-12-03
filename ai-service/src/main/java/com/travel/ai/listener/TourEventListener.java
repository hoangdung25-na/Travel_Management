package com.travel.ai.listener;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.ai.dto.event.TourUpdatedEvent;
import com.travel.ai.service.TourIngestionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Kafka Listener tiêu thụ các sự kiện danh mục Tour (TourUpdatedEvent, TourDeletedEvent)
 * từ topic 'tour.catalog.events' để tự động đồng bộ Vector DB & xóa cache.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TourEventListener {

    private final TourIngestionService tourIngestionService;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${app.kafka.topics.tour-catalog-events:tour.catalog.events}",
            groupId = "${spring.kafka.consumer.group-id:ai-service-group}"
    )
    public void handleTourCatalogEvent(
            @Payload String messagePayload,
            @Header(name = "event-type", required = false) String headerEventType) {
        log.info("Nhận tin nhắn Kafka từ topic 'tour.catalog.events' (header event-type={})", headerEventType);

        try {
            JsonNode root = objectMapper.readTree(messagePayload);
            String eventType = resolveEventType(root, headerEventType);

            if ("TourDeletedEvent".equals(eventType)) {
                String tourIdStr = root.path("tourId").asText(null);
                if (tourIdStr == null || tourIdStr.isBlank()) {
                    log.warn("Bản tin TourDeletedEvent thiếu tourId, bỏ qua.");
                    return;
                }
                UUID tourId = UUID.fromString(tourIdStr);
                tourIngestionService.deleteTourEmbeddings(tourId);
                log.info("Xử lý thành công TourDeletedEvent cho Tour ID: {}", tourId);
                return;
            }

            if ("TourUpdatedEvent".equals(eventType) || eventType == null) {
                TourUpdatedEvent event = objectMapper.treeToValue(root, TourUpdatedEvent.class);
                if (event.getTourId() == null) {
                    log.warn("Bản tin TourUpdatedEvent không có tourId, bỏ qua.");
                    return;
                }
                tourIngestionService.processTourUpdate(event);
                log.info("Xử lý thành công TourUpdatedEvent cho Tour ID: {}", event.getTourId());
                return;
            }

            log.warn("Bỏ qua sự kiện không hỗ trợ trên topic tour.catalog.events: eventType={}", eventType);
        } catch (Exception e) {
            log.error("Lỗi khi xử lý bản tin trên topic tour.catalog.events: {}", e.getMessage(), e);
            throw new RuntimeException("Lỗi đồng bộ sự kiện tour catalog sang AI Service", e);
        }
    }

    private String resolveEventType(JsonNode root, String headerEventType) {
        if (headerEventType != null && !headerEventType.isBlank()) {
            return headerEventType.trim();
        }
        String bodyType = root.path("eventType").asText(null);
        return (bodyType != null && !bodyType.isBlank()) ? bodyType.trim() : null;
    }
}
