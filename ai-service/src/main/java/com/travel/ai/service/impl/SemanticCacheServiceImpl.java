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
    private static final String CACHE_VERSION_KEY = "ai:cache:rag:version";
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

    /**
     * Vô hiệu hóa Semantic Cache trong O(1) bằng cách tăng cache version key thay vì SCAN + DEL toàn bộ Redis.
     * Các key cũ sẽ tự hết hạn theo TTL mà không gây nghẽn Redis hay thundering herd.
     */
    @Override
    public long evictAll() {
        try {
            Long nextVersion = redisTemplate.opsForValue().increment(CACHE_VERSION_KEY);
            long version = nextVersion != null ? nextVersion : 1L;
            log.info("Đã vô hiệu hóa O(1) Redis Semantic Cache bằng cách tăng version -> v{}", version);
            return version;
        } catch (Exception e) {
            log.warn("Cảnh báo khi tăng version Redis Semantic Cache: {}", e.getMessage());
            return 0L;
        }
    }

    private String buildCacheKey(String queryText) {
        String version = "1";
        try {
            String current = redisTemplate.opsForValue().get(CACHE_VERSION_KEY);
            if (current != null && !current.isBlank()) {
                version = current.trim();
            }
        } catch (Exception ignored) {
        }
        String normalizedQuery = queryText.trim().toLowerCase();
        return CACHE_PREFIX + "v" + version + ":" + sha256Hex(normalizedQuery);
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
