package com.travel.auth.service;

import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RefreshTokenStore {

    private static final String KEY_PREFIX = "auth:refresh:";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final StringRedisTemplate redisTemplate;

    @Value("${app.security.jwt.refresh-ttl-days:7}")
    private long refreshTtlDays;

    public String issue(UUID userId) {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String key = KEY_PREFIX + sha256Hex(rawToken);
        redisTemplate.opsForValue().set(key, userId.toString(), Duration.ofDays(refreshTtlDays));
        return rawToken;
    }

    public UUID consume(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw BusinessException.of(ErrorCode.AUTH_TOKEN_INVALID, "Refresh token không hợp lệ");
        }
        String key = KEY_PREFIX + sha256Hex(rawToken.trim());
        String userIdStr = redisTemplate.opsForValue().getAndDelete(key);
        if (userIdStr == null || userIdStr.isBlank()) {
            throw BusinessException.of(ErrorCode.AUTH_TOKEN_INVALID, "Refresh token không hợp lệ hoặc đã hết hạn");
        }
        return UUID.fromString(userIdStr);
    }

    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        redisTemplate.delete(KEY_PREFIX + sha256Hex(rawToken.trim()));
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
