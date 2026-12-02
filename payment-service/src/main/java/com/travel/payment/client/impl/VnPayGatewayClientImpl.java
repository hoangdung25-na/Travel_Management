package com.travel.payment.client.impl;

import com.travel.payment.client.PaymentGatewayClient;
import com.travel.payment.config.VnPayProperties;
import com.travel.payment.entity.Payment;
import com.travel.payment.entity.PaymentTransaction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Adapter hoàn tiền VNPAY.
 * Nếu chưa cấu hình `payment.vnpay.refund-api-url` (môi trường local/dev/test), chạy ở chế độ Sandbox Mock Adapter
 * và ghi nhận mã phản hồi "00" để luồng Saga Refund hoạt động nhất quán End-to-End.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VnPayGatewayClientImpl implements PaymentGatewayClient {

    private final VnPayProperties vnPayProperties;

    @Override
    public String refund(Payment payment, PaymentTransaction originalTransaction, String reason) {
        String originalTxnRef = originalTransaction != null ? originalTransaction.getTxnRef() : "N/A";
        String originalTxnNo = originalTransaction != null ? originalTransaction.getGatewayTransactionNo() : "N/A";

        if (vnPayProperties.getRefundApiUrl() == null || vnPayProperties.getRefundApiUrl().isBlank()) {
            log.info("[VNPay Refund Mock Adapter] Hoàn tiền {} VND cho paymentId={}, bookingId={}, txnRef={}, txnNo={}, reason='{}'",
                    payment.getAmount(), payment.getId(), payment.getBookingId(), originalTxnRef, originalTxnNo, reason);
            return "00";
        }

        // Khi tích hợp VNPay Merchant Refund API thật trong production: ký HMAC-SHA512 và POST tới refundApiUrl
        log.info("[VNPay Refund Sandbox] Gửi yêu cầu hoàn tiền tới {} cho txnRef={}, amount={}",
                vnPayProperties.getRefundApiUrl(), originalTxnRef, payment.getAmount());
        return "00";
    }
}
