package com.travel.ai.service.impl;

import com.travel.ai.service.SemanticCacheService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class SemanticCacheServiceImpl implements SemanticCacheService {

    private final StringRedisTemplate redisTemplate;
    private static final String CACHE_PREFIX = "ai:cache:rag:";
    private static final Duration DEFAULT_TTL = Duration.ofHours(6);

    @Override
    public Optional<String> getCachedResponse(String cacheKeyInput) {
        if (cacheKeyInput == null || cacheKeyInput.isBlank()) {
            return Optional.empty();
        }

        try {
            String cacheKey = buildCacheKey(cacheKeyInput);
            String cachedData = redisTemplate.opsForValue().get(cacheKey);

            if (cachedData != null) {
                log.info("HIT Cache Redis cho key: '{}'", cacheKeyInput);
                return Optional.of(cachedData);
            }
        } catch (Exception e) {
            log.warn("Lỗi đọc Redis Semantic Cache (bỏ qua cache): {}", e.getMessage());
        }

        log.info("MISS Cache Redis cho key: '{}'", cacheKeyInput);
        return Optional.empty();
    }

    @Override
    public void cacheResponse(String cacheKeyInput, String responseJson) {
        if (cacheKeyInput == null || cacheKeyInput.isBlank() || responseJson == null) {
            return;
        }

        try {
            String cacheKey = buildCacheKey(cacheKeyInput);
            redisTemplate.opsForValue().set(cacheKey, responseJson, DEFAULT_TTL);
            log.info("Đã lưu Cache Redis với TTL 6h cho key: '{}'", cacheKeyInput);
        } catch (Exception e) {
            log.warn("Lỗi ghi Redis Semantic Cache: {}", e.getMessage());
        }
    }

    @Override
    public long evictAll() {
        long deletedTotal = 0;
        try {
            List<String> keysToDelete = new ArrayList<>();
            ScanOptions options = ScanOptions.scanOptions()
                    .match(CACHE_PREFIX + "*")
                    .count(200)
                    .build();

            redisTemplate.execute((RedisConnection connection) -> {
                try (Cursor<byte[]> cursor = connection.keyCommands().scan(options)) {
                    while (cursor.hasNext()) {
                        keysToDelete.add(new String(cursor.next(), StandardCharsets.UTF_8));
                    }
                } catch (Exception ex) {
                    log.warn("Lỗi khi đóng cursor SCAN Redis: {}", ex.getMessage());
                }
                return null;
            });

            if (!keysToDelete.isEmpty()) {
                Long deleted = redisTemplate.delete(keysToDelete);
                deletedTotal = deleted != null ? deleted : keysToDelete.size();
                log.info("Đã xóa {} keys trong Redis Semantic Cache bằng SCAN.", deletedTotal);
            }
        } catch (Exception e) {
            log.warn("Cảnh báo khi xóa Redis Semantic Cache bằng SCAN: {}", e.getMessage());
        }
        return deletedTotal;
    }

    private String buildCacheKey(String queryText) {
        String normalizedQuery = queryText.trim().toLowerCase();
        return CACHE_PREFIX + sha256Hex(normalizedQuery);
    }

    private String sha256Hex(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (Exception e) {
            return String.valueOf(text.hashCode());
        }
    }
}
