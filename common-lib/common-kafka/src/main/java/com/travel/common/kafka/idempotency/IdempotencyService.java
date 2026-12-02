package com.travel.common.kafka.idempotency;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Dịch vụ chống xử lý trùng lặp (Idempotency) 2 pha bằng Redis cho Kafka Consumer.
 * Key format: idem:{consumerGroup}:{eventId}
 * Pha 1: SET NX = IN_PROGRESS (TTL 5 phút)
 * Pha 2: SET = COMPLETED (TTL 24 giờ) nếu thành công; DEL key nếu có ngoại lệ để Kafka retry lại.
 */
@Slf4j
@Service
public class IdempotencyService {
    private static final String KEY_PREFIX = "idem:";
    private static final String STATE_IN_PROGRESS = "IN_PROGRESS";
    private static final String STATE_COMPLETED = "COMPLETED";
    private static final Duration IN_PROGRESS_TTL = Duration.ofMinutes(5);
    private static final Duration COMPLETED_TTL = Duration.ofHours(24);

    private final StringRedisTemplate redisTemplate;

    public IdempotencyService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * Cố gắng giành quyền xử lý eventId cho một consumerGroup.
     *
     * @return true nếu giành được quyền (chưa từng xử lý), false nếu đã IN_PROGRESS hoặc COMPLETED.
     */
    public boolean tryAcquire(String consumerGroup, String eventId) {
        String key = buildKey(consumerGroup, eventId);
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, STATE_IN_PROGRESS, IN_PROGRESS_TTL);
        return Boolean.TRUE.equals(acquired);
    }

    public void markCompleted(String consumerGroup, String eventId) {
        String key = buildKey(consumerGroup, eventId);
        redisTemplate.opsForValue().set(key, STATE_COMPLETED, COMPLETED_TTL);
    }

    public void release(String consumerGroup, String eventId) {
        String key = buildKey(consumerGroup, eventId);
        redisTemplate.delete(key);
    }

    /**
     * Thực thi tác vụ consumer theo cơ chế Idempotent 2 pha.
     * Nếu action ném ngoại lệ, tự động xóa key để Kafka có thể retry hoặc đưa vào DLT.
     *
     * @return true nếu action được thực thi, false nếu event đã được xử lý trước đó.
     */
    public boolean executeIdempotent(String consumerGroup, String eventId, Runnable action) {
        if (!tryAcquire(consumerGroup, eventId)) {
            log.info("Bỏ qua event trùng lặp (Idempotency hit): group={}, eventId={}", consumerGroup, eventId);
            return false;
        }
        try {
            action.run();
            markCompleted(consumerGroup, eventId);
            return true;
        } catch (RuntimeException ex) {
            release(consumerGroup, eventId);
            throw ex;
        }
    }

    /**
     * @deprecated Dùng {@link #tryAcquire(String, String)} / {@link #executeIdempotent(String, String, Runnable)}.
     */
    @Deprecated
    public boolean isProcessed(String eventId) {
        return !tryAcquire("default", eventId);
    }

    private String buildKey(String consumerGroup, String eventId) {
        if (consumerGroup == null || consumerGroup.isBlank()) {
            throw new IllegalArgumentException("consumerGroup không được null hoặc rỗng");
        }
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("eventId không được null hoặc rỗng");
        }
        return KEY_PREFIX + consumerGroup.trim() + ":" + eventId.trim();
    }
}
