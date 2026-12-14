package com.travel.auth.service;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.travel.auth.entity.RoleEntity;
import com.travel.auth.entity.UserEntity;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
public class JwtTokenService {

    private static final String REDIS_JWKS_KEY = "auth:jwks:active-rsa-jwk";
    private static final Duration REDIS_JWKS_TTL = Duration.ofDays(30);

    @Value("${app.security.jwt.issuer:travel-auth-service}")
    private String issuer;

    @Value("${app.security.jwt.access-ttl-seconds:900}")
    private long accessTtlSeconds;

    @Value("${app.security.jwt.jwk-json:}")
    private String configuredJwkJson;

    @Value("${app.security.google.client-id:}")
    private String googleClientId;

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    private RSAKey rsaJwk;
    private RSASSASigner rsaSigner;
    private Map<String, Object> cachedPublicJwksJson;
    private volatile JwtDecoder googleJwtDecoder;

    @PostConstruct
    public void init() {
        try {
            this.rsaJwk = loadOrInitializeRsaKey();
            this.rsaSigner = new RSASSASigner(rsaJwk.toRSAPrivateKey());
            this.cachedPublicJwksJson = new JWKSet(rsaJwk.toPublicJWK()).toJSONObject();
        } catch (Exception e) {
            throw new IllegalStateException("Không thể khởi tạo khóa RSA cho JWT", e);
        }
    }

    private RSAKey loadOrInitializeRsaKey() throws Exception {
        // 1. Production / multi-replica: ưu tiên nạp RSA JWK cố định từ secret/env
        if (configuredJwkJson != null && !configuredJwkJson.isBlank()) {
            RSAKey parsed = RSAKey.parse(configuredJwkJson.trim());
            log.info("Loaded persistent RS256 signing keypair from config (kid={})", parsed.getKeyID());
            return parsed;
        }

        // 2. Dev / Docker Compose: chia sẻ 1 khóa RS256 bền vững qua Redis để restart hoặc scale nhiều instance không làm hỏng JWT đang hoạt động
        if (redisTemplate != null) {
            try {
                String existing = redisTemplate.opsForValue().get(REDIS_JWKS_KEY);
                if (existing != null && !existing.isBlank()) {
                    RSAKey parsed = RSAKey.parse(existing);
                    log.info("Loaded shared RS256 signing keypair from Redis (kid={})", parsed.getKeyID());
                    return parsed;
                }
                RSAKey generated = generateFreshRsaKey();
                Boolean stored = redisTemplate.opsForValue().setIfAbsent(
                        REDIS_JWKS_KEY, generated.toJSONString(), REDIS_JWKS_TTL);
                if (Boolean.TRUE.equals(stored)) {
                    log.info("Generated and persisted shared RS256 signing keypair in Redis (kid={})", generated.getKeyID());
                    return generated;
                }
                String raced = redisTemplate.opsForValue().get(REDIS_JWKS_KEY);
                if (raced != null && !raced.isBlank()) {
                    RSAKey parsed = RSAKey.parse(raced);
                    log.info("Loaded shared RS256 signing keypair from Redis after concurrent init (kid={})", parsed.getKeyID());
                    return parsed;
                }
            } catch (Exception redisEx) {
                log.warn("Không thể tải/lưu RSA keypair qua Redis, fallback sang in-memory: {}", redisEx.getMessage());
            }
        }

        // 3. Fallback in-memory (unit test / Redis chưa sẵn sàng)
        RSAKey fresh = generateFreshRsaKey();
        log.info("Initialized in-memory RS256 signing keypair (kid={})", fresh.getKeyID());
        return fresh;
    }

    private RSAKey generateFreshRsaKey() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();
        return new RSAKey.Builder((RSAPublicKey) kp.getPublic())
                .privateKey((RSAPrivateKey) kp.getPrivate())
                .keyID("travel-auth-" + UUID.randomUUID().toString().substring(0, 8))
                .algorithm(JWSAlgorithm.RS256)
                .build();
    }

    public String generateAccessToken(UserEntity user) {
        try {
            Instant now = Instant.now();
            List<String> roles = user.getRoles() == null
                    ? List.of("ROLE_TOURIST")
                    : user.getRoles().stream().map(r -> r.getCode().name()).sorted().toList();

            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(issuer)
                    .subject(user.getId().toString())
                    .jwtID(UUID.randomUUID().toString())
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plusSeconds(accessTtlSeconds)))
                    .claim("email", user.getEmail())
                    .claim("roles", roles)
                    .build();

            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .keyID(rsaJwk.getKeyID())
                    .type(JOSEObjectType.JWT)
                    .build();

            SignedJWT signedJWT = new SignedJWT(header, claims);
            signedJWT.sign(rsaSigner);
            return signedJWT.serialize();
        } catch (Exception e) {
            log.error("Lỗi ký JWT cho user {}: {}", user.getId(), e.getMessage(), e);
            throw BusinessException.of(ErrorCode.INTERNAL_SERVER_ERROR, "Không thể khởi tạo phiên đăng nhập");
        }
    }

    public long getAccessTtlSeconds() {
        return accessTtlSeconds;
    }

    public Map<String, Object> getJwkSetJson() {
        return cachedPublicJwksJson;
    }

    public Jwt verifyGoogleIdToken(String idToken) {
        if (idToken == null || idToken.isBlank()) {
            throw BusinessException.of(ErrorCode.AUTH_TOKEN_INVALID, "Thiếu Google ID Token hợp lệ");
        }
        try {
            JwtDecoder decoder = getOrCreateGoogleDecoder();
            Jwt jwt = decoder.decode(idToken);
            String tokenIssuer = jwt.getIssuer() != null ? jwt.getIssuer().toString() : "";
            if (!"https://accounts.google.com".equals(tokenIssuer) && !"accounts.google.com".equals(tokenIssuer)) {
                throw BusinessException.of(ErrorCode.AUTH_TOKEN_INVALID, "Google ID Token không đúng nhà phát hành");
            }
            Boolean emailVerified = jwt.getClaim("email_verified");
            if (!Boolean.TRUE.equals(emailVerified)) {
                throw BusinessException.of(ErrorCode.AUTH_TOKEN_INVALID, "Email Google chưa được xác minh");
            }
            if (googleClientId != null && !googleClientId.isBlank()) {
                List<String> aud = jwt.getAudience();
                if (aud == null || !aud.contains(googleClientId)) {
                    throw BusinessException.of(ErrorCode.AUTH_TOKEN_INVALID, "Google ID Token không khớp ứng dụng");
                }
            }
            return jwt;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Xác thực Google ID Token thất bại: {}", ex.getMessage());
            throw BusinessException.of(ErrorCode.AUTH_TOKEN_INVALID, "Google ID Token không hợp lệ hoặc đã hết hạn");
        }
    }

    private JwtDecoder getOrCreateGoogleDecoder() {
        if (googleJwtDecoder == null) {
            synchronized (this) {
                if (googleJwtDecoder == null) {
                    googleJwtDecoder = NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build();
                }
            }
        }
        return googleJwtDecoder;
    }
}
