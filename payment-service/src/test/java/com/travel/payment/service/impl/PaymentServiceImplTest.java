package com.travel.payment.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import com.travel.common.security.context.UserContext;
import com.travel.payment.client.BookingServiceClient;
import com.travel.payment.client.PaymentGatewayClient;
import com.travel.payment.client.dto.BookingSummaryDto;
import com.travel.payment.config.VnPayProperties;
import com.travel.payment.constant.PaymentMethod;
import com.travel.payment.constant.PaymentStatus;
import com.travel.payment.dto.CreatePaymentUrlRequest;
import com.travel.payment.dto.RefundPaymentRequest;
import com.travel.payment.entity.OutboxEventEntity;
import com.travel.payment.entity.Payment;
import com.travel.payment.entity.PaymentTransaction;
import com.travel.payment.mapper.PaymentMapper;
import com.travel.payment.repository.OutboxEventRepository;
import com.travel.payment.repository.PaymentRepository;
import com.travel.payment.repository.PaymentTransactionRepository;
import com.travel.payment.service.PaymentVerificationDomainService;
import com.travel.payment.viewmodel.PaymentUrlVm;
import com.travel.payment.viewmodel.PaymentVm;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentTransactionRepository paymentTransactionRepository;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private PaymentVerificationDomainService verificationDomainService;

    @Mock
    private BookingServiceClient bookingServiceClient;

    @Mock
    private PaymentGatewayClient paymentGatewayClient;

    @Mock
    private VnPayProperties vnPayProperties;

    @Mock
    private PaymentMapper paymentMapper;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @Mock
    private HttpServletRequest httpRequest;

    @InjectMocks
    private PaymentServiceImpl paymentService;

    private UUID bookingId;
    private UUID paymentId;
    private UUID userId;
    private Payment payment;
    private PaymentTransaction transaction;

    @BeforeEach
    void setUp() {
        UserContext.clear();
        bookingId = UUID.randomUUID();
        paymentId = UUID.randomUUID();
        userId = UUID.randomUUID();

        payment = Payment.builder()
                .id(paymentId)
                .bookingId(bookingId)
                .userId(userId)
                .amount(new BigDecimal("1000000.00"))
                .paymentMethod(PaymentMethod.VNPAY)
                .status(PaymentStatus.PENDING)
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();

        transaction = PaymentTransaction.builder()
                .id(UUID.randomUUID())
                .payment(payment)
                .txnRef("VNP123456789")
                .transactionType("PAYMENT")
                .amount(new BigDecimal("1000000.00"))
                .build();
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    @DisplayName("createPaymentUrl - Khởi tạo liên kết VNPAY thành công, đối soát giá từ booking-service và có vnp_ExpireDate")
    void createPaymentUrl_Success() {
        UserContext.setUserId(userId.toString());
        UserContext.setUserRoles("ROLE_TOURIST");

        CreatePaymentUrlRequest request = CreatePaymentUrlRequest.builder()
                .bookingId(bookingId)
                .paymentMethod(PaymentMethod.VNPAY)
                .build();

        BookingSummaryDto bookingSummary = new BookingSummaryDto(
                bookingId, "BK20261202-TEST0001", userId, new BigDecimal("1000000.00"), "PAYMENT_PENDING");

        when(vnPayProperties.getTmnCode()).thenReturn("TRAVEL01");
        when(vnPayProperties.getHashSecret()).thenReturn("SECRETKEY1234567890");
        when(bookingServiceClient.getBookingById(eq(bookingId), any(), any(), any())).thenReturn(bookingSummary);
        when(paymentRepository.findByBookingIdForUpdate(bookingId)).thenReturn(Optional.of(payment));
        when(paymentRepository.save(any(Payment.class))).thenReturn(payment);
        when(vnPayProperties.getVersion()).thenReturn("2.1.0");
        when(vnPayProperties.getCommand()).thenReturn("pay");
        when(vnPayProperties.getCurrCode()).thenReturn("VND");
        when(vnPayProperties.getLocale()).thenReturn("vn");
        when(vnPayProperties.getReturnUrl()).thenReturn("http://localhost:8080/api/v1/payments/vnpay-return");
        when(vnPayProperties.getPayUrl()).thenReturn("https://sandbox.vnpayment.vn/pay");
        when(httpRequest.getRemoteAddr()).thenReturn("127.0.0.1");

        PaymentUrlVm result = paymentService.createPaymentUrl(request, httpRequest);

        assertThat(result).isNotNull();
        assertThat(result.bookingId()).isEqualTo(bookingId);
        assertThat(result.paymentUrl()).contains("https://sandbox.vnpayment.vn/pay");
        assertThat(result.paymentUrl()).contains("vnp_Amount=100000000");
        assertThat(result.paymentUrl()).contains("vnp_ExpireDate=");
        assertThat(result.paymentUrl()).contains("vnp_SecureHash=");

        verify(paymentRepository, times(2)).save(any(Payment.class));
    }

    @Test
    @DisplayName("createPaymentUrl - Từ chối phương thức chưa hỗ trợ (MOMO/STRIPE) với HTTP 400")
    void createPaymentUrl_UnsupportedMethod_ThrowsBadRequest() {
        CreatePaymentUrlRequest request = CreatePaymentUrlRequest.builder()
                .bookingId(bookingId)
                .paymentMethod(PaymentMethod.MOMO)
                .build();

        assertThatThrownBy(() -> paymentService.createPaymentUrl(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.BAD_REQUEST);
    }

    @Test
    @DisplayName("processVnPayCallback - Thành công khi đồng thời vnp_ResponseCode=00 & vnp_TransactionStatus=00")
    void processVnPayCallback_Success() {
        Map<String, String> queryParams = new HashMap<>();
        queryParams.put("vnp_TmnCode", "TRAVEL01");
        queryParams.put("vnp_TxnRef", "VNP123456789");
        queryParams.put("vnp_Amount", "100000000");
        queryParams.put("vnp_ResponseCode", "00");
        queryParams.put("vnp_TransactionStatus", "00");
        queryParams.put("vnp_TransactionNo", "14567890");
        queryParams.put("vnp_PayDate", "20261202163000");
        queryParams.put("vnp_SecureHash", "VALIDHASH");

        when(vnPayProperties.getHashSecret()).thenReturn("SECRETKEY123");
        when(vnPayProperties.getTmnCode()).thenReturn("TRAVEL01");
        when(verificationDomainService.verifyVnPaySignature(any(), anyString())).thenReturn(true);
        when(paymentTransactionRepository.findByTxnRef("VNP123456789")).thenReturn(Optional.of(transaction));
        when(paymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));
        when(verificationDomainService.verifyPaymentAmount(new BigDecimal("1000000.00"), new BigDecimal("1000000.00")))
                .thenReturn(true);

        Map<String, String> response = paymentService.processVnPayCallback(queryParams);

        assertThat(response.get("RspCode")).isEqualTo("00");
        assertThat(response.get("Message")).isEqualTo("Confirm Success");
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(transaction.getGatewayTransactionNo()).isEqualTo("14567890");

        verify(outboxEventRepository, times(1)).save(any(OutboxEventEntity.class));
        verify(paymentRepository, times(1)).save(payment);
    }

    @Test
    @DisplayName("processVnPayCallback - Sai số tiền trả RspCode = 04 và không đổi trạng thái")
    void processVnPayCallback_AmountMismatch_Returns04() {
        Map<String, String> queryParams = new HashMap<>();
        queryParams.put("vnp_TmnCode", "TRAVEL01");
        queryParams.put("vnp_TxnRef", "VNP123456789");
        queryParams.put("vnp_Amount", "50000000");
        queryParams.put("vnp_ResponseCode", "00");
        queryParams.put("vnp_TransactionStatus", "00");
        queryParams.put("vnp_SecureHash", "VALIDHASH");

        when(vnPayProperties.getHashSecret()).thenReturn("SECRETKEY123");
        when(vnPayProperties.getTmnCode()).thenReturn("TRAVEL01");
        when(verificationDomainService.verifyVnPaySignature(any(), anyString())).thenReturn(true);
        when(paymentTransactionRepository.findByTxnRef("VNP123456789")).thenReturn(Optional.of(transaction));
        when(paymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));
        when(verificationDomainService.verifyPaymentAmount(new BigDecimal("1000000.00"), new BigDecimal("500000.00")))
                .thenReturn(false);

        Map<String, String> response = paymentService.processVnPayCallback(queryParams);

        assertThat(response.get("RspCode")).isEqualTo("04");
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(outboxEventRepository, never()).save(any());
    }

    @Test
    @DisplayName("processVnPayCallback - Thất bại do chữ ký HASH giả mạo (RspCode = 97)")
    void processVnPayCallback_InvalidSignature_Returns97() {
        Map<String, String> queryParams = Map.of("vnp_SecureHash", "INVALID");
        when(vnPayProperties.getHashSecret()).thenReturn("SECRETKEY123");
        when(verificationDomainService.verifyVnPaySignature(any(), anyString())).thenReturn(false);

        Map<String, String> response = paymentService.processVnPayCallback(queryParams);

        assertThat(response.get("RspCode")).isEqualTo("97");
        assertThat(response.get("Message")).isEqualTo("Invalid Checksum");
        verify(paymentRepository, never()).save(any());
        verify(outboxEventRepository, never()).save(any());
    }

    @Test
    @DisplayName("processVnPayCallback - Thất bại do không tìm thấy đơn hàng (RspCode = 01)")
    void processVnPayCallback_OrderNotFound_Returns01() {
        Map<String, String> queryParams = Map.of("vnp_TmnCode", "TRAVEL01", "vnp_TxnRef", "VNP_NOT_FOUND", "vnp_SecureHash", "VALID");
        when(vnPayProperties.getHashSecret()).thenReturn("SECRETKEY123");
        when(vnPayProperties.getTmnCode()).thenReturn("TRAVEL01");
        when(verificationDomainService.verifyVnPaySignature(any(), anyString())).thenReturn(true);
        when(paymentTransactionRepository.findByTxnRef("VNP_NOT_FOUND")).thenReturn(Optional.empty());

        Map<String, String> response = paymentService.processVnPayCallback(queryParams);

        assertThat(response.get("RspCode")).isEqualTo("01");
        assertThat(response.get("Message")).isEqualTo("Order Not Found");
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("processVnPayCallback - Idempotent: Đơn đã xác nhận thành công trước đó (RspCode = 02)")
    void processVnPayCallback_AlreadyConfirmed_Returns02() {
        payment.setStatus(PaymentStatus.SUCCESS);
        Map<String, String> queryParams = Map.of(
                "vnp_TmnCode", "TRAVEL01",
                "vnp_TxnRef", "VNP123456789",
                "vnp_Amount", "100000000",
                "vnp_SecureHash", "VALID");

        when(vnPayProperties.getHashSecret()).thenReturn("SECRETKEY123");
        when(vnPayProperties.getTmnCode()).thenReturn("TRAVEL01");
        when(verificationDomainService.verifyVnPaySignature(any(), anyString())).thenReturn(true);
        when(paymentTransactionRepository.findByTxnRef("VNP123456789")).thenReturn(Optional.of(transaction));
        when(paymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));
        when(verificationDomainService.verifyPaymentAmount(new BigDecimal("1000000.00"), new BigDecimal("1000000.00")))
                .thenReturn(true);

        Map<String, String> response = paymentService.processVnPayCallback(queryParams);

        assertThat(response.get("RspCode")).isEqualTo("02");
        assertThat(response.get("Message")).isEqualTo("Order already confirmed");
        verify(outboxEventRepository, never()).save(any());
    }

    @Test
    @DisplayName("getPaymentByBookingId - Thành công khi tìm thấy thông tin thanh toán")
    void getPaymentByBookingId_Success() {
        UserContext.setUserId(userId.toString());
        UserContext.setUserRoles("ROLE_TOURIST");

        PaymentVm expectedVm = PaymentVm.builder()
                .id(paymentId)
                .bookingId(bookingId)
                .amount(new BigDecimal("1000000.00"))
                .paymentMethod(PaymentMethod.VNPAY)
                .status(PaymentStatus.PENDING)
                .build();

        when(paymentRepository.findByBookingId(bookingId)).thenReturn(Optional.of(payment));
        when(paymentMapper.toPaymentVm(payment)).thenReturn(expectedVm);

        PaymentVm result = paymentService.getPaymentByBookingId(bookingId);

        assertThat(result).isNotNull();
        assertThat(result.bookingId()).isEqualTo(bookingId);
    }

    @Test
    @DisplayName("getPaymentByBookingId - Thất bại ném NOT_FOUND khi không tìm thấy đơn")
    void getPaymentByBookingId_NotFound_ThrowsException() {
        when(paymentRepository.findByBookingId(bookingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.getPaymentByBookingId(bookingId))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("refundPayment - Thành công khi đơn ở trạng thái SUCCESS, gọi gateway và phát PaymentRefundedEvent")
    void refundPayment_Success() {
        payment.setStatus(PaymentStatus.SUCCESS);
        RefundPaymentRequest request = RefundPaymentRequest.builder().reason("Khách đổi lịch").build();

        PaymentVm refundedVm = PaymentVm.builder()
                .id(paymentId)
                .status(PaymentStatus.REFUNDED)
                .build();

        when(paymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));
        when(paymentTransactionRepository.findByPaymentIdOrderByCreatedAtDesc(paymentId)).thenReturn(List.of(transaction));
        when(paymentGatewayClient.refund(payment, transaction, "Khách đổi lịch")).thenReturn("00");
        when(paymentRepository.save(any(Payment.class))).thenReturn(payment);
        when(paymentMapper.toPaymentVm(payment)).thenReturn(refundedVm);

        PaymentVm result = paymentService.refundPayment(paymentId, request);

        assertThat(result.status()).isEqualTo(PaymentStatus.REFUNDED);
        verify(paymentGatewayClient, times(1)).refund(payment, transaction, "Khách đổi lịch");
        verify(outboxEventRepository, times(1)).save(any(OutboxEventEntity.class));
        // Pha 1 lưu REFUND_PENDING (giải phóng lock trước HTTP), Pha 2 lưu REFUNDED
        verify(paymentRepository, times(2)).save(payment);
    }

    @Test
    @DisplayName("refundPayment - Giữ trạng thái REFUND_PENDING khi cổng thanh toán trả PENDING_MANUAL ở prod")
    void refundPayment_PendingManual_KeepsRefundPending() {
        payment.setStatus(PaymentStatus.SUCCESS);
        RefundPaymentRequest request = RefundPaymentRequest.builder().reason("Hoàn thủ công prod").build();

        PaymentVm pendingVm = PaymentVm.builder()
                .id(paymentId)
                .status(PaymentStatus.REFUND_PENDING)
                .build();

        when(paymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));
        when(paymentTransactionRepository.findByPaymentIdOrderByCreatedAtDesc(paymentId)).thenReturn(List.of(transaction));
        when(paymentGatewayClient.refund(payment, transaction, "Hoàn thủ công prod")).thenReturn("PENDING_MANUAL");
        when(paymentRepository.save(any(Payment.class))).thenReturn(payment);
        when(paymentMapper.toPaymentVm(payment)).thenReturn(pendingVm);

        PaymentVm result = paymentService.refundPayment(paymentId, request);

        assertThat(result.status()).isEqualTo(PaymentStatus.REFUND_PENDING);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUND_PENDING);
        verify(outboxEventRepository, never()).save(any(OutboxEventEntity.class));
        verify(paymentRepository, times(2)).save(payment);
    }

    @Test
    @DisplayName("refundPayment - Thất bại ném BAD_REQUEST khi đơn chưa ở trạng thái SUCCESS")
    void refundPayment_NotSuccessStatus_ThrowsException() {
        payment.setStatus(PaymentStatus.PENDING);
        RefundPaymentRequest request = RefundPaymentRequest.builder().reason("Khách đổi lịch").build();

        when(paymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> paymentService.refundPayment(paymentId, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.BAD_REQUEST);

        verify(paymentRepository, never()).save(any());
    }
}
