package com.travel.auth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.auth.viewmodel.AuthTokenVm;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class RefreshTokenStore {

    private static final String KEY_PREFIX = "auth:refresh:";
    private static final String GRACE_KEY_PREFIX = "auth:refresh:grace:";
    private static final String USER_TOKENS_PREFIX = "auth:user-refresh:";
    private static final Duration ROTATION_GRACE_TTL = Duration.ofSeconds(5);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${app.security.jwt.refresh-ttl-days:7}")
    private long refreshTtlDays = 7L;

    public String issue(UUID userId) {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String hash = sha256Hex(rawToken);
        Duration ttl = Duration.ofDays(refreshTtlDays);
        redisTemplate.opsForValue().set(KEY_PREFIX + hash, userId.toString(), ttl);
        // Reverse index: cho phép thu hồi toàn bộ phiên của user khi bị khóa hoặc đổi mật khẩu
        String userSetKey = USER_TOKENS_PREFIX + userId;
        redisTemplate.opsForSet().add(userSetKey, hash);
        redisTemplate.expire(userSetKey, ttl);
        return rawToken;
    }

    public UUID consume(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw BusinessException.of(ErrorCode.AUTH_TOKEN_INVALID, "Refresh token không hợp lệ");
        }
        String hash = sha256Hex(rawToken.trim());
        String key = KEY_PREFIX + hash;
        String userIdStr = redisTemplate.opsForValue().getAndDelete(key);
        if (userIdStr == null || userIdStr.isBlank()) {
            throw BusinessException.of(ErrorCode.AUTH_TOKEN_INVALID, "Refresh token không hợp lệ hoặc đã hết hạn");
        }
        redisTemplate.opsForSet().remove(USER_TOKENS_PREFIX + userIdStr, hash);
        return UUID.fromString(userIdStr);
    }

    /**
     * Thu hồi toàn bộ refresh token đang hoạt động của một người dùng (dùng khi khóa tài khoản hoặc đổi mật khẩu).
     */
    public void revokeAllForUser(UUID userId) {
        if (userId == null) {
            return;
        }
        String userSetKey = USER_TOKENS_PREFIX + userId;
        java.util.Set<String> hashes = redisTemplate.opsForSet().members(userSetKey);
        if (hashes != null && !hashes.isEmpty()) {
            java.util.List<String> keysToDelete = new java.util.ArrayList<>(hashes.size() * 2 + 1);
            for (String hash : hashes) {
                keysToDelete.add(KEY_PREFIX + hash);
                keysToDelete.add(GRACE_KEY_PREFIX + hash);
            }
            keysToDelete.add(userSetKey);
            redisTemplate.delete(keysToDelete);
        } else {
            redisTemplate.delete(userSetKey);
        }
    }

    /**
     * Trả về cặp token vừa xoay vòng trong cửa sổ 5 giây nếu có request đồng thời (ví dụ: Next.js proxy.ts + Axios client)
     * cùng gửi 1 refresh token cũ. Tránh lỗi 401 giả (false-positive logout) khi xoay vòng token.
     */
    public Optional<AuthTokenVm> getGraceRotatedPair(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        try {
            String json = redisTemplate.opsForValue().get(GRACE_KEY_PREFIX + sha256Hex(rawToken.trim()));
            if (json == null || json.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(json, AuthTokenVm.class));
        } catch (Exception ex) {
            log.warn("Không thể đọc grace cache cho refresh token: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public void cacheGraceRotatedPair(String oldRawToken, AuthTokenVm newPair) {
        if (oldRawToken == null || oldRawToken.isBlank() || newPair == null) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(newPair);
            redisTemplate.opsForValue().set(
                    GRACE_KEY_PREFIX + sha256Hex(oldRawToken.trim()),
                    json,
                    ROTATION_GRACE_TTL
            );
        } catch (Exception ex) {
            log.warn("Không thể ghi grace cache cho refresh token: {}", ex.getMessage());
        }
    }

    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String hash = sha256Hex(rawToken.trim());
        redisTemplate.delete(KEY_PREFIX + hash);
        redisTemplate.delete(GRACE_KEY_PREFIX + hash);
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
