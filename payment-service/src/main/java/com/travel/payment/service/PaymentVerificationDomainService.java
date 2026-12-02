package com.travel.payment.service;

import com.travel.payment.helper.VnPayUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * Domain Service: Kiểm tra tính toàn vẹn chữ ký số (constant-time) và đối soát số tiền giao dịch.
 */
@Service
@Slf4j
public class PaymentVerificationDomainService {

    /**
     * Xác thực chữ ký số HASH (vnp_SecureHash) từ Webhook Callback / Return URL VNPAY.
     */
    public boolean verifyVnPaySignature(Map<String, String> queryParams, String secretKey) {
        if (queryParams == null || secretKey == null || secretKey.isBlank()) {
            log.warn("Lỗi xác thực VNPAY: Thiếu tham số hoặc secretKey chưa cấu hình");
            return false;
        }

        String receivedHash = queryParams.get("vnp_SecureHash");
        if (receivedHash == null || receivedHash.isBlank()) {
            log.warn("Lỗi xác thực VNPAY: Thiếu vnp_SecureHash trong Query Parameters");
            return false;
        }

        Map<String, String> fields = new HashMap<>(queryParams);
        fields.remove("vnp_SecureHash");
        fields.remove("vnp_SecureHashType");

        String calculatedHash = VnPayUtils.hashAllFields(fields, secretKey);
        boolean isValid = VnPayUtils.constantTimeEquals(calculatedHash, receivedHash);
        if (!isValid) {
            log.warn("Lỗi xác thực chữ ký VNPAY: Checksum không khớp");
        }
        return isValid;
    }

    /**
     * Đối soát số tiền thanh toán nhận từ cổng thanh toán với số tiền thực tế của đơn hàng.
     */
    public boolean verifyPaymentAmount(BigDecimal expectedAmount, BigDecimal actualAmount) {
        if (expectedAmount == null || actualAmount == null) {
            return false;
        }
        return expectedAmount.compareTo(actualAmount) == 0;
    }
}
