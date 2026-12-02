package com.travel.payment.controller;

import com.travel.common.core.dto.ApiResponse;
import com.travel.payment.dto.CreatePaymentUrlRequest;
import com.travel.payment.dto.RefundPaymentRequest;
import com.travel.payment.service.PaymentService;
import com.travel.payment.viewmodel.PaymentUrlVm;
import com.travel.payment.viewmodel.PaymentVm;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

/**
 * REST Controller cho Payment Service
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    /**
     * API Khởi tạo liên kết thanh toán VNPAY (không nhận amount từ client)
     */
    @PostMapping("/create-url")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasAnyRole('TOURIST', 'GUIDE', 'ADMIN')")
    public ApiResponse<PaymentUrlVm> createPaymentUrl(
            @Valid @RequestBody CreatePaymentUrlRequest request,
            HttpServletRequest httpRequest) {
        log.info("REST request tạo liên kết thanh toán cho bookingId: {}", request.bookingId());
        PaymentUrlVm paymentUrlVm = paymentService.createPaymentUrl(request, httpRequest);
        return ApiResponse.ok(paymentUrlVm, "Khởi tạo liên kết thanh toán thành công");
    }

    /**
     * API Webhook IPN chính thức nhận từ VNPAY Server-to-Server (GET/POST)
     */
    @GetMapping({"/vnpay-ipn", "/vnpay-callback"})
    public Map<String, String> processVnPayIpnGet(@RequestParam Map<String, String> queryParams) {
        log.info("REST request IPN (GET) từ VNPAY: txnRef={}", queryParams.get("vnp_TxnRef"));
        return paymentService.processVnPayCallback(queryParams);
    }

    @PostMapping({"/vnpay-ipn", "/vnpay-callback"})
    public Map<String, String> processVnPayIpnPost(@RequestParam Map<String, String> queryParams) {
        log.info("REST request IPN (POST) từ VNPAY: txnRef={}", queryParams.get("vnp_TxnRef"));
        return paymentService.processVnPayCallback(queryParams);
    }

    /**
     * Return URL dành cho trình duyệt sau khi khách hoàn tất/hủy trên cổng VNPAY.
     * Read-only: chỉ verify chữ ký và HTTP 302 Redirect về trang /payment/result của Frontend.
     */
    @GetMapping("/vnpay-return")
    public ResponseEntity<Void> processVnPayReturn(@RequestParam Map<String, String> queryParams) {
        log.info("REST request Return URL từ VNPAY: txnRef={}, code={}",
                queryParams.get("vnp_TxnRef"), queryParams.get("vnp_ResponseCode"));
        String redirectUrl = paymentService.buildVnPayReturnRedirectUrl(queryParams);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, URI.create(redirectUrl).toString())
                .build();
    }

    /**
     * API Xem thông tin thanh toán theo Mã đơn hàng (bookingId)
     */
    @GetMapping("/booking/{bookingId}")
    @PreAuthorize("hasAnyRole('TOURIST', 'GUIDE', 'ADMIN')")
    public ApiResponse<PaymentVm> getPaymentByBookingId(@PathVariable UUID bookingId) {
        log.info("REST request lấy thông tin thanh toán cho bookingId: {}", bookingId);
        PaymentVm paymentVm = paymentService.getPaymentByBookingId(bookingId);
        return ApiResponse.ok(paymentVm, "Lấy thông tin thanh toán thành công");
    }

    /**
     * API Hoàn tiền giao dịch (Chỉ dành cho ADMIN)
     */
    @PostMapping("/{id}/refund")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PaymentVm> refundPayment(
            @PathVariable UUID id,
            @Valid @RequestBody RefundPaymentRequest request) {
        log.info("REST request hoàn tiền cho paymentId: {}, lý do: {}", id, request.reason());
        PaymentVm paymentVm = paymentService.refundPayment(id, request);
        return ApiResponse.ok(paymentVm, "Xử lý hoàn tiền giao dịch thành công");
    }
}
