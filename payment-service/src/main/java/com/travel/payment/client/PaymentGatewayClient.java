package com.travel.payment.client;

import com.travel.payment.entity.Payment;
import com.travel.payment.entity.PaymentTransaction;

public interface PaymentGatewayClient {
    /**
     * Gửi yêu cầu hoàn tiền sang cổng thanh toán (VNPay Refund API hoặc Mock Adapter ở môi trường local/test).
     *
     * @return Mã phản hồi từ cổng thanh toán ("00" nếu thành công).
     */
    String refund(Payment payment, PaymentTransaction originalTransaction, String reason);
}
