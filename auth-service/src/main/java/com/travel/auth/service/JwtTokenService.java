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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
public class JwtTokenService {

    @Value("${app.security.jwt.issuer:travel-auth-service}")
    private String issuer;

    @Value("${app.security.jwt.access-ttl-seconds:900}")
    private long accessTtlSeconds;

    @Value("${app.security.google.client-id:}")
    private String googleClientId;

    private RSAKey rsaJwk;
    private volatile JwtDecoder googleJwtDecoder;

    @PostConstruct
    public void init() {
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
            kpg.initialize(2048);
            KeyPair kp = kpg.generateKeyPair();
            this.rsaJwk = new RSAKey.Builder((RSAPublicKey) kp.getPublic())
                    .privateKey((RSAPrivateKey) kp.getPrivate())
                    .keyID("travel-auth-" + UUID.randomUUID().toString().substring(0, 8))
                    .algorithm(JWSAlgorithm.RS256)
                    .build();
            log.info("Initialized RS256 signing keypair (kid={})", rsaJwk.getKeyID());
        } catch (Exception e) {
            throw new IllegalStateException("Không thể khởi tạo khóa RSA cho JWT", e);
        }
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
            signedJWT.sign(new RSASSASigner(rsaJwk.toRSAPrivateKey()));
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
        return new JWKSet(rsaJwk.toPublicJWK()).toJSONObject();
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
