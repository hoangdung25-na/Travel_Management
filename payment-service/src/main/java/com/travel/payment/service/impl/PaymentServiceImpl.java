package com.travel.payment.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import com.travel.common.kafka.event.PaymentFailedEvent;
import com.travel.common.kafka.event.PaymentProcessedEvent;
import com.travel.common.kafka.event.PaymentRefundedEvent;
import com.travel.common.security.context.UserContext;
import com.travel.payment.client.BookingServiceClient;
import com.travel.payment.client.PaymentGatewayClient;
import com.travel.payment.client.dto.BookingSummaryDto;
import com.travel.payment.config.VnPayProperties;
import com.travel.payment.constant.OutboxStatus;
import com.travel.payment.constant.PaymentMethod;
import com.travel.payment.constant.PaymentStatus;
import com.travel.payment.dto.CreatePaymentUrlRequest;
import com.travel.payment.dto.RefundPaymentRequest;
import com.travel.payment.entity.OutboxEventEntity;
import com.travel.payment.entity.Payment;
import com.travel.payment.entity.PaymentTransaction;
import com.travel.payment.helper.VnPayUtils;
import com.travel.payment.mapper.PaymentMapper;
import com.travel.payment.repository.OutboxEventRepository;
import com.travel.payment.repository.PaymentRepository;
import com.travel.payment.repository.PaymentTransactionRepository;
import com.travel.payment.service.PaymentService;
import com.travel.payment.service.PaymentVerificationDomainService;
import com.travel.payment.viewmodel.PaymentUrlVm;
import com.travel.payment.viewmodel.PaymentVm;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Supplier;

/**
 * Implementation Service xử lý logic nghiệp vụ thanh toán chuẩn tài chính (VNPay + Transactional Outbox).
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter VNPAY_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final PaymentVerificationDomainService verificationDomainService;
    private final BookingServiceClient bookingServiceClient;
    private final PaymentGatewayClient paymentGatewayClient;
    private final VnPayProperties vnPayProperties;
    private final PaymentMapper paymentMapper;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private TransactionTemplate transactionTemplate;

    private <T> T executeInTx(Supplier<T> action) {
        if (transactionTemplate != null) {
            return transactionTemplate.execute(status -> action.get());
        }
        return action.get();
    }

    private String generateUniqueTxnRef(String prefix) {
        byte[] randomBytes = new byte[4];
        SECURE_RANDOM.nextBytes(randomBytes);
        StringBuilder hex = new StringBuilder(8);
        for (byte b : randomBytes) {
            hex.append(String.format("%02x", b & 0xff));
        }
        return prefix + System.currentTimeMillis() + hex.toString().toUpperCase(Locale.ROOT);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PaymentUrlVm createPaymentUrl(CreatePaymentUrlRequest request, HttpServletRequest httpRequest) {
        log.info("Khởi tạo liên kết thanh toán cho đơn hàng: bookingId={}, method={}",
                request.bookingId(), request.paymentMethod());

        if (request.paymentMethod() != PaymentMethod.VNPAY) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST, "Phương thức thanh toán chưa hỗ trợ, vui lòng chọn VNPAY");
        }

        if (vnPayProperties.getTmnCode() == null || vnPayProperties.getTmnCode().isBlank()
                || vnPayProperties.getHashSecret() == null || vnPayProperties.getHashSecret().isBlank()) {
            throw BusinessException.of(ErrorCode.SERVICE_UNAVAILABLE, "Cổng thanh toán VNPAY chưa được cấu hình khóa bí mật");
        }

        // 1. Đối soát số tiền, chủ sở hữu và trạng thái đơn hàng trực tiếp từ booking-service BÊN NGOÀI DB Transaction
        String currentUserId = UserContext.getUserId();
        String currentUserRoles = UserContext.getUserRoles();
        String currentUserEmail = UserContext.getUserEmail();

        BookingSummaryDto booking = bookingServiceClient.getBookingById(
                request.bookingId(), currentUserId, currentUserRoles, currentUserEmail);

        if (booking == null || booking.totalAmount() == null) {
            throw BusinessException.of(ErrorCode.BOOKING_NOT_FOUND,
                    "Không tìm thấy thông tin đơn đặt tour ID: " + request.bookingId());
        }

        if (!"PAYMENT_PENDING".equalsIgnoreCase(booking.status())) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST,
                    "Đơn đặt tour hiện không ở trạng thái chờ thanh toán (trạng thái hiện tại: " + booking.status() + ")");
        }

        if (!isCurrentUserAdmin() && currentUserId != null && booking.userId() != null
                && !currentUserId.equals(booking.userId().toString())) {
            throw BusinessException.of(ErrorCode.FORBIDDEN, "Bạn không có quyền thanh toán đơn hàng này");
        }

        BigDecimal expectedAmount = booking.totalAmount().setScale(2, RoundingMode.HALF_UP);
        String clientIp = VnPayUtils.getIpAddress(httpRequest);
        String txnRef = generateUniqueTxnRef("VNP");

        // 2. Xây dựng tham số VNPAY chuẩn múi giờ Asia/Ho_Chi_Minh (UTC+7)
        ZonedDateTime nowVn = ZonedDateTime.now(VN_ZONE);
        long amountInCents = expectedAmount.multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();

        Map<String, String> vnpParams = new HashMap<>();
        vnpParams.put("vnp_Version", vnPayProperties.getVersion());
        vnpParams.put("vnp_Command", vnPayProperties.getCommand());
        vnpParams.put("vnp_TmnCode", vnPayProperties.getTmnCode());
        vnpParams.put("vnp_Amount", String.valueOf(amountInCents));
        vnpParams.put("vnp_CurrCode", vnPayProperties.getCurrCode());
        vnpParams.put("vnp_TxnRef", txnRef);
        vnpParams.put("vnp_OrderInfo", "Thanh toan don hang " + request.bookingId());
        vnpParams.put("vnp_OrderType", "other");
        vnpParams.put("vnp_Locale", vnPayProperties.getLocale());
        vnpParams.put("vnp_ReturnUrl", vnPayProperties.getReturnUrl());
        vnpParams.put("vnp_IpAddr", clientIp);
        vnpParams.put("vnp_CreateDate", nowVn.format(VNPAY_DATE_FMT));
        vnpParams.put("vnp_ExpireDate", nowVn.plusMinutes(15).format(VNPAY_DATE_FMT));

        String hashData = VnPayUtils.buildHashData(vnpParams);
        String queryString = VnPayUtils.buildQueryString(vnpParams);
        String secureHash = VnPayUtils.hmacSHA512(vnPayProperties.getHashSecret(), hashData);
        String paymentUrl = vnPayProperties.getPayUrl() + "?" + queryString + "&vnp_SecureHash=" + secureHash;

        // 3. Ghi nhận Payment & PaymentTransaction trong DB Transaction ngắn
        Payment savedPayment = executeInTx(() -> {
            Payment payment = paymentRepository.findByBookingIdForUpdate(request.bookingId())
                    .orElseGet(() -> Payment.builder()
                            .bookingId(request.bookingId())
                            .userId(booking.userId())
                            .amount(expectedAmount)
                            .paymentMethod(PaymentMethod.VNPAY)
                            .status(PaymentStatus.PENDING)
                            .build());

            if (payment.getStatus() == PaymentStatus.SUCCESS
                    || payment.getStatus() == PaymentStatus.REFUNDED
                    || payment.getStatus() == PaymentStatus.REFUND_PENDING) {
                throw BusinessException.of(ErrorCode.BAD_REQUEST,
                        "Đơn hàng này đã hoàn tất thanh toán hoặc đang/đã được hoàn tiền");
            }

            payment.setUserId(booking.userId());
            payment.setAmount(expectedAmount);
            payment.setPaymentMethod(PaymentMethod.VNPAY);
            payment.setStatus(PaymentStatus.PENDING);
            payment = paymentRepository.save(payment);

            PaymentTransaction transaction = PaymentTransaction.builder()
                    .payment(payment)
                    .txnRef(txnRef)
                    .transactionType("PAYMENT")
                    .amount(expectedAmount)
                    .build();
            payment.addTransaction(transaction);
            return paymentRepository.save(payment);
        });

        return PaymentUrlVm.builder()
                .paymentId(savedPayment.getId())
                .bookingId(savedPayment.getBookingId())
                .amount(expectedAmount)
                .paymentUrl(paymentUrl)
                .build();
    }

    @Override
    @Transactional
    public Map<String, String> processVnPayCallback(Map<String, String> queryParams) {
        log.info("Tiếp nhận Webhook IPN từ VNPAY: txnRef={}, responseCode={}, transactionStatus={}",
                queryParams != null ? queryParams.get("vnp_TxnRef") : null,
                queryParams != null ? queryParams.get("vnp_ResponseCode") : null,
                queryParams != null ? queryParams.get("vnp_TransactionStatus") : null);

        Map<String, String> response = new HashMap<>();

        // 1. Xác thực chữ ký số HMAC-SHA512 (constant-time)
        boolean isValidSignature = verificationDomainService.verifyVnPaySignature(queryParams, vnPayProperties.getHashSecret());
        if (!isValidSignature) {
            response.put("RspCode", "97");
            response.put("Message", "Invalid Checksum");
            return response;
        }

        // 2. Xác thực mã merchant vnp_TmnCode
        String tmnCode = queryParams.get("vnp_TmnCode");
        if (vnPayProperties.getTmnCode() != null && !vnPayProperties.getTmnCode().isBlank()
                && !vnPayProperties.getTmnCode().equals(tmnCode)) {
            log.warn("IPN sai vnp_TmnCode: received={}", tmnCode);
            response.put("RspCode", "97");
            response.put("Message", "Invalid TmnCode");
            return response;
        }

        String txnRef = queryParams.get("vnp_TxnRef");
        String responseCode = queryParams.get("vnp_ResponseCode");
        String transactionStatus = queryParams.get("vnp_TransactionStatus");
        String transactionNo = queryParams.get("vnp_TransactionNo");
        String payDate = queryParams.get("vnp_PayDate");

        // 3. Kiểm tra tồn tại mã giao dịch tham chiếu
        Optional<PaymentTransaction> transactionOpt = paymentTransactionRepository.findByTxnRef(txnRef);
        if (transactionOpt.isEmpty()) {
            response.put("RspCode", "01");
            response.put("Message", "Order Not Found");
            return response;
        }

        PaymentTransaction transaction = transactionOpt.get();

        // 4. Khóa bi quan PESSIMISTIC_WRITE trên Payment chống 2 IPN chạy đồng thời
        Payment payment = paymentRepository.findByIdForUpdate(transaction.getPayment().getId())
                .orElseThrow(() -> BusinessException.of(ErrorCode.PAYMENT_NOT_FOUND, "Không tìm thấy bản ghi thanh toán"));

        // 5. Đối soát số tiền vnp_Amount / 100 với số tiền gốc của đơn hàng
        BigDecimal actualAmountVnd = parseVnPayAmount(queryParams.get("vnp_Amount"));
        if (!verificationDomainService.verifyPaymentAmount(payment.getAmount(), actualAmountVnd)) {
            log.warn("IPN sai số tiền cho txnRef={}: expected={}, actual={}", txnRef, payment.getAmount(), actualAmountVnd);
            response.put("RspCode", "04");
            response.put("Message", "Invalid Amount");
            return response;
        }

        // 6. Idempotency: Nếu đơn đã SUCCESS hoặc REFUNDED thì không xử lý lại
        if (payment.getStatus() == PaymentStatus.SUCCESS || payment.getStatus() == PaymentStatus.REFUNDED) {
            response.put("RspCode", "02");
            response.put("Message", "Order already confirmed");
            return response;
        }

        // Lưu vết đối soát ngân hàng
        transaction.setGatewayResponseCode(responseCode);
        transaction.setGatewayTransactionNo(transactionNo);
        transaction.setPayDate(payDate);
        transaction.setRawResponse(queryParams.toString());

        // 7. Chỉ ghi nhận SUCCESS khi đồng thời vnp_ResponseCode == "00" VÀ vnp_TransactionStatus == "00"
        if ("00".equals(responseCode) && "00".equals(transactionStatus)) {
            payment.setStatus(PaymentStatus.SUCCESS);

            PaymentProcessedEvent eventPayload = PaymentProcessedEvent.of(
                    payment.getId(),
                    payment.getBookingId(),
                    payment.getAmount(),
                    PaymentMethod.VNPAY.name()
            );
            saveOutboxEvent(PaymentProcessedEvent.TYPE, payment.getBookingId().toString(), eventPayload);
            log.info("IPN thành công cho bookingId={}, paymentId={}, txnNo={}",
                    payment.getBookingId(), payment.getId(), transactionNo);
        } else {
            // Chỉ đánh dấu Payment.FAILED và phát PaymentFailedEvent nếu txnRef khớp giao dịch PAYMENT mới nhất
            boolean isLatestAttempt = isLatestPaymentTransaction(payment.getId(), txnRef);
            if (isLatestAttempt) {
                payment.setStatus(PaymentStatus.FAILED);
                String failReason = "VNPAY Transaction Failed (responseCode=" + responseCode
                        + ", transactionStatus=" + transactionStatus + ")";
                PaymentFailedEvent eventPayload = PaymentFailedEvent.of(
                        payment.getId(),
                        payment.getBookingId(),
                        failReason
                );
                saveOutboxEvent(PaymentFailedEvent.TYPE, payment.getBookingId().toString(), eventPayload);
                log.warn("IPN thất bại/khách hủy cho bookingId={}, code={}, txnStatus={}",
                        payment.getBookingId(), responseCode, transactionStatus);
            } else {
                log.info("Bỏ qua IPN thất bại của giao dịch cũ txnRef={} vì đã có giao dịch mới hơn", txnRef);
            }
        }

        paymentRepository.save(payment);
        response.put("RspCode", "00");
        response.put("Message", "Confirm Success");
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public String buildVnPayReturnRedirectUrl(Map<String, String> queryParams) {
        boolean validSignature = verificationDomainService.verifyVnPaySignature(queryParams, vnPayProperties.getHashSecret());
        String txnRef = queryParams != null ? queryParams.get("vnp_TxnRef") : null;
        String responseCode = queryParams != null ? queryParams.getOrDefault("vnp_ResponseCode", "99") : "99";

        String bookingIdStr = "";
        if (txnRef != null && !txnRef.isBlank()) {
            bookingIdStr = paymentTransactionRepository.findByTxnRef(txnRef)
                    .map(t -> t.getPayment().getBookingId().toString())
                    .orElse("");
        }

        String baseUrl = (vnPayProperties.getFrontendUrl() != null && !vnPayProperties.getFrontendUrl().isBlank())
                ? vnPayProperties.getFrontendUrl().replaceAll("/+$", "")
                : "http://localhost:3000";

        return baseUrl + "/payment/result?bookingId=" + URLEncoder.encode(bookingIdStr, StandardCharsets.UTF_8)
                + "&code=" + URLEncoder.encode(responseCode, StandardCharsets.UTF_8)
                + "&valid=" + validSignature;
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentVm getPaymentByBookingId(UUID bookingId) {
        Payment payment = paymentRepository.findByBookingId(bookingId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.NOT_FOUND,
                        "Không tìm thấy thông tin thanh toán cho bookingId: " + bookingId));

        String currentUserId = UserContext.getUserId();
        if (!isCurrentUserAdmin() && currentUserId != null && payment.getUserId() != null
                && !currentUserId.equals(payment.getUserId().toString())) {
            throw BusinessException.of(ErrorCode.FORBIDDEN, "Bạn không có quyền xem thông tin thanh toán của đơn hàng này");
        }

        return paymentMapper.toPaymentVm(payment);
    }

    private record RefundContext(Payment payment, PaymentTransaction originalTxn) {}

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PaymentVm refundPayment(UUID paymentId, RefundPaymentRequest request) {
        log.info("Yêu cầu hoàn tiền giao dịch: paymentId={}, reason={}", paymentId, request.reason());

        // Pha 1 (TX ngắn): khóa hàng, kiểm tra SUCCESS -> chuyển sang REFUND_PENDING để giải phóng DB lock trước khi gọi HTTP
        RefundContext ctx = executeInTx(() -> {
            Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                    .orElseThrow(() -> BusinessException.of(ErrorCode.NOT_FOUND,
                            "Không tìm thấy giao dịch thanh toán id: " + paymentId));

            if (payment.getStatus() != PaymentStatus.SUCCESS) {
                throw BusinessException.of(ErrorCode.BAD_REQUEST, "Chỉ giao dịch ở trạng thái SUCCESS mới được hoàn tiền");
            }

            PaymentTransaction originalTxn = paymentTransactionRepository.findByPaymentIdOrderByCreatedAtDesc(paymentId)
                    .stream()
                    .filter(t -> "PAYMENT".equalsIgnoreCase(t.getTransactionType()) || t.getTransactionType() == null)
                    .findFirst()
                    .orElse(null);

            payment.setStatus(PaymentStatus.REFUND_PENDING);
            Payment lockedPayment = paymentRepository.save(payment);
            return new RefundContext(lockedPayment, originalTxn);
        });

        // Gọi cổng thanh toán BÊN NGOÀI DB Transaction (không giữ khóa DB xuyên qua HTTP)
        String gatewayCode = paymentGatewayClient.refund(ctx.payment(), ctx.originalTxn(), request.reason());

        // Pha 2 (TX ngắn): ghi nhận kết quả hoàn tiền
        return executeInTx(() -> {
            Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                    .orElseThrow(() -> BusinessException.of(ErrorCode.NOT_FOUND,
                            "Không tìm thấy giao dịch thanh toán id: " + paymentId));

            String refundTxnRef = generateUniqueTxnRef("REF");
            PaymentTransaction refundTxn = PaymentTransaction.builder()
                    .payment(payment)
                    .txnRef(refundTxnRef)
                    .transactionType("REFUND")
                    .amount(payment.getAmount())
                    .gatewayResponseCode(gatewayCode)
                    .reason(request.reason())
                    .rawResponse("Refund gateway response: code=" + gatewayCode)
                    .build();
            payment.addTransaction(refundTxn);

            if ("00".equals(gatewayCode)) {
                payment.setStatus(PaymentStatus.REFUNDED);
                payment = paymentRepository.save(payment);

                PaymentRefundedEvent refundedEvent = PaymentRefundedEvent.of(
                        payment.getId(),
                        payment.getBookingId(),
                        payment.getAmount(),
                        request.reason()
                );
                saveOutboxEvent(PaymentRefundedEvent.TYPE, payment.getBookingId().toString(), refundedEvent);
                log.info("Hoàn tiền thành công cho paymentId={}, bookingId={}, đã ghi Outbox PaymentRefundedEvent",
                        paymentId, payment.getBookingId());
            } else {
                // Giữ REFUND_PENDING (VD: PENDING_MANUAL ở prod hoặc gateway lỗi tạm thời) để Admin đối soát thủ công
                payment.setStatus(PaymentStatus.REFUND_PENDING);
                payment = paymentRepository.save(payment);
                log.warn("Hoàn tiền chưa hoàn tất tự động (code={}) cho paymentId={}, giữ trạng thái REFUND_PENDING",
                        gatewayCode, paymentId);
            }

            return paymentMapper.toPaymentVm(payment);
        });
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void refundPaymentByBookingId(UUID bookingId, String reason) {
        UUID eligiblePaymentId = executeInTx(() -> {
            Optional<Payment> paymentOpt = paymentRepository.findByBookingIdForUpdate(bookingId);
            if (paymentOpt.isEmpty()) {
                log.warn("Không tìm thấy Payment cho bookingId={} khi xử lý PaymentRefundRequestedEvent", bookingId);
                return null;
            }
            Payment payment = paymentOpt.get();
            if (payment.getStatus() != PaymentStatus.SUCCESS) {
                log.info("Bỏ qua tự động hoàn tiền cho bookingId={} vì Payment đang ở trạng thái {}", bookingId, payment.getStatus());
                return null;
            }
            return payment.getId();
        });

        if (eligiblePaymentId != null) {
            refundPayment(eligiblePaymentId, RefundPaymentRequest.builder()
                    .reason(reason != null && !reason.isBlank() ? reason : "Tự động hoàn tiền do thanh toán về muộn")
                    .build());
        }
    }

    private BigDecimal parseVnPayAmount(String vnpAmountRaw) {
        if (vnpAmountRaw == null || vnpAmountRaw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(vnpAmountRaw.trim()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private boolean isLatestPaymentTransaction(UUID paymentId, String txnRef) {
        List<PaymentTransaction> txns = paymentTransactionRepository.findByPaymentIdOrderByCreatedAtDesc(paymentId);
        if (txns == null || txns.isEmpty()) {
            return true;
        }
        return txns.stream()
                .filter(t -> "PAYMENT".equalsIgnoreCase(t.getTransactionType()) || t.getTransactionType() == null)
                .findFirst()
                .map(t -> txnRef.equals(t.getTxnRef()))
                .orElse(true);
    }

    private boolean isCurrentUserAdmin() {
        String roles = UserContext.getUserRoles();
        if (roles == null || roles.isBlank()) {
            return false;
        }
        for (String role : roles.split(",")) {
            String trimmed = role.trim();
            if ("ROLE_ADMIN".equals(trimmed) || "ADMIN".equals(trimmed)) {
                return true;
            }
        }
        return false;
    }

    private void saveOutboxEvent(String eventType, String aggregateId, Object payloadObj) {
        try {
            String payloadJson = objectMapper.writeValueAsString(payloadObj);
            OutboxEventEntity outboxEvent = OutboxEventEntity.builder()
                    .aggregateType("PAYMENT")
                    .aggregateId(aggregateId)
                    .eventType(eventType)
                    .payload(payloadJson)
                    .status(OutboxStatus.PENDING)
                    .build();
            outboxEventRepository.save(outboxEvent);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Lỗi đóng gói JSON cho Outbox Event " + eventType + ": " + e.getMessage(), e);
        }
    }
}
