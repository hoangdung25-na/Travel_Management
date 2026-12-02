package com.travel.booking.helper;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Component
public class BookingCodeGenerator {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final char[] BASE32_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int SUFFIX_LENGTH = 8;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * Sinh mã đơn đặt tour dạng: BK20261202-8K4M9P2Q (8 ký tự Base32 chống trùng bằng SecureRandom)
     */
    public String generateCode() {
        String datePart = LocalDate.now().format(DATE_FORMATTER);
        StringBuilder suffix = new StringBuilder(SUFFIX_LENGTH);
        for (int i = 0; i < SUFFIX_LENGTH; i++) {
            suffix.append(BASE32_ALPHABET[SECURE_RANDOM.nextInt(BASE32_ALPHABET.length)]);
        }
        return "BK" + datePart + "-" + suffix;
    }
}
