package com.travel.payment.service;

import com.travel.payment.dto.CreatePaymentUrlRequest;
import com.travel.payment.dto.RefundPaymentRequest;
import com.travel.payment.viewmodel.PaymentUrlVm;
import com.travel.payment.viewmodel.PaymentVm;
import jakarta.servlet.http.HttpServletRequest;

import java.util.Map;
import java.util.UUID;

/**
 * Interface Service xử lý các nghiệp vụ thanh toán
 */
public interface PaymentService {

    PaymentUrlVm createPaymentUrl(CreatePaymentUrlRequest request, HttpServletRequest httpRequest);

    /**
     * Tiếp nhận và xử lý Webhook IPN từ Cổng thanh toán VNPAY (đổi trạng thái nghiệp vụ).
     */
    Map<String, String> processVnPayCallback(Map<String, String> queryParams);

    /**
     * Xác thực chữ ký Return URL (read-only, không đổi trạng thái DB) và trả về URL Frontend để HTTP 302 Redirect.
     */
    String buildVnPayReturnRedirectUrl(Map<String, String> queryParams);

    PaymentVm getPaymentByBookingId(UUID bookingId);

    PaymentVm refundPayment(UUID paymentId, RefundPaymentRequest request);

    /**
     * Tự động hoàn tiền theo bookingId khi nhận PaymentRefundRequestedEvent (thanh toán về muộn).
     */
    void refundPaymentByBookingId(UUID bookingId, String reason);
}
