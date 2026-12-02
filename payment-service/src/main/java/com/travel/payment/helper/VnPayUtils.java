package com.travel.payment.helper;

import jakarta.servlet.http.HttpServletRequest;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;

/**
 * Utility helper xử lý mã hóa HMAC-SHA512, tạo chuỗi ký UTF-8 và xác thực chữ ký VNPAY.
 */
public class VnPayUtils {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String DIGITS = "0123456789";

    private VnPayUtils() {
    }

    /**
     * Băm chuỗi dữ liệu với khóa bí mật secretKey bằng thuật toán HMAC-SHA512.
     * Ném IllegalStateException nếu có lỗi crypto (tuyệt đối không trả chuỗi rỗng "").
     */
    public static String hmacSHA512(final String key, final String data) {
        if (key == null || key.isBlank() || data == null) {
            throw new IllegalArgumentException("Key và Data không được null/rỗng khi băm HMACSHA512");
        }
        try {
            final Mac hmac512 = Mac.getInstance("HmacSHA512");
            final SecretKeySpec secretKey = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512");
            hmac512.init(secretKey);
            byte[] result = hmac512.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(2 * result.length);
            for (byte b : result) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("Lỗi tính toán HMAC-SHA512 cho VNPAY", ex);
        }
    }

    /**
     * So sánh 2 chuỗi chữ ký hex bằng hằng thời gian (constant-time) chống timing attack.
     */
    public static boolean constantTimeEquals(String expectedHex, String actualHex) {
        if (expectedHex == null || actualHex == null || expectedHex.isBlank() || actualHex.isBlank()) {
            return false;
        }
        byte[] a = expectedHex.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        byte[] b = actualHex.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    /**
     * Trích xuất địa chỉ IP của Client từ HTTP Request (hỗ trợ đọc qua Proxy / API Gateway).
     */
    public static String getIpAddress(HttpServletRequest request) {
        if (request == null) {
            return "127.0.0.1";
        }
        String ipAddress;
        try {
            ipAddress = request.getHeader("X-FORWARDED-FOR");
            if (ipAddress == null || ipAddress.isEmpty() || "unknown".equalsIgnoreCase(ipAddress)) {
                ipAddress = request.getHeader("Proxy-Client-IP");
            }
            if (ipAddress == null || ipAddress.isEmpty() || "unknown".equalsIgnoreCase(ipAddress)) {
                ipAddress = request.getHeader("WL-Proxy-Client-IP");
            }
            if (ipAddress == null || ipAddress.isEmpty() || "unknown".equalsIgnoreCase(ipAddress)) {
                ipAddress = request.getRemoteAddr();
                if ("0:0:0:0:0:0:0:1".equals(ipAddress) || "::1".equals(ipAddress)) {
                    ipAddress = "127.0.0.1";
                }
            }
            if (ipAddress != null && ipAddress.contains(",")) {
                ipAddress = ipAddress.split(",")[0].trim();
            }
        } catch (Exception e) {
            ipAddress = "127.0.0.1";
        }
        return (ipAddress == null || ipAddress.isBlank()) ? "127.0.0.1" : ipAddress;
    }

    /**
     * Sinh chuỗi số ngẫu nhiên an toàn bằng SecureRandom.
     */
    public static String getRandomNumber(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append(DIGITS.charAt(SECURE_RANDOM.nextInt(DIGITS.length())));
        }
        return sb.toString();
    }

    /**
     * Xây dựng chuỗi hashData chuẩn UTF-8 (đã sắp xếp alphabet, bỏ qua giá trị null/rỗng, không dư '&' ở cuối).
     */
    public static String buildHashData(Map<String, String> fields) {
        if (fields == null || fields.isEmpty()) {
            return "";
        }
        List<String> validKeys = fields.entrySet().stream()
                .filter(e -> e.getKey() != null && e.getValue() != null && !e.getValue().isEmpty())
                .map(Map.Entry::getKey)
                .sorted()
                .toList();

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < validKeys.size(); i++) {
            String key = validKeys.get(i);
            String val = fields.get(key);
            if (i > 0) {
                sb.append('&');
            }
            sb.append(key).append('=').append(URLEncoder.encode(val, StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    /**
     * Xây dựng chuỗi query string chuẩn UTF-8 đồng nhất với buildHashData (không dư '&' ở cuối).
     */
    public static String buildQueryString(Map<String, String> fields) {
        if (fields == null || fields.isEmpty()) {
            return "";
        }
        List<String> validKeys = fields.entrySet().stream()
                .filter(e -> e.getKey() != null && e.getValue() != null && !e.getValue().isEmpty())
                .map(Map.Entry::getKey)
                .sorted()
                .toList();

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < validKeys.size(); i++) {
            String key = validKeys.get(i);
            String val = fields.get(key);
            if (i > 0) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(key, StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(val, StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    /**
     * Sắp xếp các tham số theo thứ tự alphabet, ghép chuỗi UTF-8 không dư '&' và tạo mã HMAC-SHA512.
     */
    public static String hashAllFields(Map<String, String> fields, String secretKey) {
        return hmacSHA512(secretKey, buildHashData(fields));
    }
}
