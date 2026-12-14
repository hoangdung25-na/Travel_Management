package com.travel.tour.publisher;

import com.travel.tour.constant.OutboxStatus;
import com.travel.tour.entity.OutboxEventEntity;
import com.travel.tour.repository.OutboxEventRepository;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherSchedulerTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @InjectMocks
    private OutboxPublisherScheduler scheduler;

    @Test
    void publishOutboxEvents_parallelBatchHandlesSuccessAndFailureIndependently() {
        OutboxEventEntity okEvent = OutboxEventEntity.builder()
                .id(UUID.randomUUID())
                .aggregateType("Tour")
                .aggregateId("tour-1")
                .eventType("TourUpdatedEvent")
                .payload("{\"id\":\"tour-1\"}")
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .build();

        OutboxEventEntity failEvent = OutboxEventEntity.builder()
                .id(UUID.randomUUID())
                .aggregateType("Tour")
                .aggregateId("tour-2")
                .eventType("TourSeatsReservedEvent")
                .payload("{\"id\":\"tour-2\"}")
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .build();

        when(outboxEventRepository.lockPendingBatch(50)).thenReturn(List.of(okEvent, failEvent));
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenAnswer(inv -> {
            ProducerRecord<String, String> rec = inv.getArgument(0);
            if ("tour-1".equals(rec.key())) {
                return CompletableFuture.completedFuture(mock(SendResult.class));
            }
            return CompletableFuture.failedFuture(new RuntimeException("Broker unavailable"));
        });

        scheduler.publishOutboxEvents();

        assertThat(okEvent.getStatus()).isEqualTo(OutboxStatus.PROCESSED);
        assertThat(okEvent.getProcessedAt()).isNotNull();
        assertThat(failEvent.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(failEvent.getRetryCount()).isEqualTo(1);
        assertThat(failEvent.getNextAttemptAt()).isNotNull();
        assertThat(failEvent.getLastError()).contains("Broker unavailable");
        verify(outboxEventRepository).saveAll(List.of(okEvent, failEvent));
    }
}
