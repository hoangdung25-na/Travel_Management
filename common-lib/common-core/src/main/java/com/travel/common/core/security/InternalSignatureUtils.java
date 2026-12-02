package com.travel.common.core.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public final class InternalSignatureUtils {

    public static final String X_INTERNAL_SIGNATURE = "X-Internal-Signature";
    public static final String X_INTERNAL_TIMESTAMP = "X-Internal-Timestamp";
    public static final String DEFAULT_DEV_SECRET = "travel-internal-gateway-hmac-secret-dev-only-change-in-prod-32bytes";
    private static final long MAX_SKEW_MILLIS = 60_000L;

    private InternalSignatureUtils() {
    }

    public static String sign(String userId, String userRoles, String userEmail, String timestamp, String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("Internal HMAC secret must not be blank");
        }
        String payload = buildCanonicalPayload(userId, userRoles, userEmail, timestamp);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute internal HMAC signature", e);
        }
    }

    public static boolean verify(
            String userId,
            String userRoles,
            String userEmail,
            String timestamp,
            String signature,
            String secret
    ) {
        if (userId == null || userId.isBlank()
                || timestamp == null || timestamp.isBlank()
                || signature == null || signature.isBlank()
                || secret == null || secret.isBlank()) {
            return false;
        }
        long ts;
        try {
            ts = Long.parseLong(timestamp.trim());
        } catch (NumberFormatException ex) {
            return false;
        }
        if (Math.abs(System.currentTimeMillis() - ts) > MAX_SKEW_MILLIS) {
            return false;
        }
        String expected = sign(userId, userRoles, userEmail, timestamp.trim(), secret);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
    }

    private static String buildCanonicalPayload(String userId, String userRoles, String userEmail, String timestamp) {
        return (userId == null ? "" : userId.trim())
                + "|" + (userRoles == null ? "" : userRoles.trim())
                + "|" + (userEmail == null ? "" : userEmail.trim())
                + "|" + (timestamp == null ? "" : timestamp.trim());
    }
}
