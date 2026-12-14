package com.travel.payment.client.impl;

import com.travel.payment.client.PaymentGatewayClient;
import com.travel.payment.config.VnPayProperties;
import com.travel.payment.entity.Payment;
import com.travel.payment.entity.PaymentTransaction;
import com.travel.payment.helper.VnPayUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Adapter hoàn tiền VNPAY theo chiến lược an toàn theo môi trường:
 * - Profile dev/local khi chưa cấu hình refund-api-url: Sandbox Mock trả "00" để test Saga E2E.
 * - Profile prod khi chưa cấu hình refund-api-url: trả "PENDING_MANUAL" (tuyệt đối không giả lập "00") để Admin hoàn thủ công.
 * - Khi đã cấu hình refund-api-url: gọi HTTP POST thật kèm chữ ký HMAC-SHA512 chuẩn VNPay Merchant Refund API.
 */
@Slf4j
@Component
public class VnPayGatewayClientImpl implements PaymentGatewayClient {

    public static final String CODE_SUCCESS = "00";
    public static final String CODE_PENDING_MANUAL = "PENDING_MANUAL";

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter VNPAY_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final VnPayProperties vnPayProperties;
    private final Environment environment;
    private final RestClient restClient;

    public VnPayGatewayClientImpl(
            VnPayProperties vnPayProperties,
            Environment environment,
            RestClient.Builder restClientBuilder) {
        this.vnPayProperties = vnPayProperties;
        this.environment = environment;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = restClientBuilder.requestFactory(factory).build();
    }

    @Override
    public String refund(Payment payment, PaymentTransaction originalTransaction, String reason) {
        String originalTxnRef = originalTransaction != null && originalTransaction.getTxnRef() != null
                ? originalTransaction.getTxnRef() : "N/A";
        String originalTxnNo = originalTransaction != null && originalTransaction.getGatewayTransactionNo() != null
                ? originalTransaction.getGatewayTransactionNo() : "";
        String refundApiUrl = vnPayProperties.getRefundApiUrl();
        boolean isProd = environment != null && environment.acceptsProfiles(Profiles.of("prod"));

        if (refundApiUrl == null || refundApiUrl.isBlank()) {
            if (isProd) {
                log.warn("[VNPay Refund PROD] Chưa cấu hình payment.vnpay.refund-api-url cho paymentId={}, bookingId={}. Chuyển sang PENDING_MANUAL để Admin hoàn thủ công.",
                        payment.getId(), payment.getBookingId());
                return CODE_PENDING_MANUAL;
            }
            log.info("[VNPay Refund Dev Mock] Hoàn tiền {} VND cho paymentId={}, bookingId={}, txnRef={}, txnNo={}, reason='{}'",
                    payment.getAmount(), payment.getId(), payment.getBookingId(), originalTxnRef, originalTxnNo, reason);
            return CODE_SUCCESS;
        }

        try {
            ZonedDateTime nowVn = ZonedDateTime.now(VN_ZONE);
            String requestId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            String version = vnPayProperties.getVersion() != null ? vnPayProperties.getVersion() : "2.1.0";
            String command = "refund";
            String tmnCode = vnPayProperties.getTmnCode() != null ? vnPayProperties.getTmnCode() : "";
            String transactionType = "02"; // 02: Hoàn toàn phần
            long amountInCents = payment.getAmount().multiply(BigDecimal.valueOf(100))
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValueExact();
            String amountStr = String.valueOf(amountInCents);
            String transactionDate = (originalTransaction != null && originalTransaction.getPayDate() != null
                    && !originalTransaction.getPayDate().isBlank())
                    ? originalTransaction.getPayDate()
                    : nowVn.format(VNPAY_DATE_FMT);
            String createBy = "system";
            String createDate = nowVn.format(VNPAY_DATE_FMT);
            String ipAddr = "127.0.0.1";
            String orderInfo = "Hoan tien don hang " + payment.getBookingId();

            // Chuỗi ký chuẩn VNPay Refund API v2.1.0 (phân tách bằng '|')
            String rawHashData = String.join("|",
                    requestId, version, command, tmnCode, transactionType,
                    originalTxnRef, amountStr, originalTxnNo, transactionDate,
                    createBy, createDate, ipAddr, orderInfo
            );
            String secureHash = VnPayUtils.hmacSHA512(vnPayProperties.getHashSecret(), rawHashData);

            Map<String, String> payload = new LinkedHashMap<>();
            payload.put("vnp_RequestId", requestId);
            payload.put("vnp_Version", version);
            payload.put("vnp_Command", command);
            payload.put("vnp_TmnCode", tmnCode);
            payload.put("vnp_TransactionType", transactionType);
            payload.put("vnp_TxnRef", originalTxnRef);
            payload.put("vnp_Amount", amountStr);
            payload.put("vnp_OrderInfo", orderInfo);
            if (!originalTxnNo.isBlank()) {
                payload.put("vnp_TransactionNo", originalTxnNo);
            }
            payload.put("vnp_TransactionDate", transactionDate);
            payload.put("vnp_CreateBy", createBy);
            payload.put("vnp_CreateDate", createDate);
            payload.put("vnp_IpAddr", ipAddr);
            payload.put("vnp_SecureHash", secureHash);

            Map<String, Object> response = restClient.post()
                    .uri(refundApiUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {});

            String responseCode = response != null && response.get("vnp_ResponseCode") != null
                    ? String.valueOf(response.get("vnp_ResponseCode"))
                    : "99";
            log.info("[VNPay Refund API] Phản hồi từ {} cho txnRef={}: vnp_ResponseCode={}",
                    refundApiUrl, originalTxnRef, responseCode);
            return responseCode;
        } catch (Exception ex) {
            log.error("[VNPay Refund API] Lỗi kết nối tới {} cho txnRef={}: {}",
                    refundApiUrl, originalTxnRef, ex.getMessage());
            return "99";
        }
    }
}
