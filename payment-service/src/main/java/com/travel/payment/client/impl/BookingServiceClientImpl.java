package com.travel.payment.client.impl;

import com.travel.common.core.dto.ApiResponse;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import com.travel.common.core.security.InternalSignatureUtils;
import com.travel.payment.client.BookingServiceClient;
import com.travel.payment.client.dto.BookingSummaryDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Slf4j
@Component
public class BookingServiceClientImpl implements BookingServiceClient {

    private final RestClient restClient;
    private final String internalSecret;

    public BookingServiceClientImpl(
            RestClient.Builder restClientBuilder,
            @Value("${app.services.booking-service-url:http://localhost:8083}") String bookingServiceUrl,
            @Value("${app.security.internal-secret:" + InternalSignatureUtils.DEFAULT_DEV_SECRET + "}") String internalSecret) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(3));

        this.restClient = restClientBuilder
                .baseUrl(bookingServiceUrl)
                .requestFactory(requestFactory)
                .build();
        this.internalSecret = internalSecret;
    }

    @Override
    public BookingSummaryDto getBookingById(UUID bookingId, String userId, String userRoles, String userEmail) {
        if (userId == null || userId.isBlank() || userRoles == null || userRoles.isBlank()) {
            throw BusinessException.of(ErrorCode.UNAUTHORIZED, "Thiếu ngữ cảnh xác thực người dùng khi đối soát đơn đặt tour");
        }
        String effectiveUserId = userId.trim();
        String effectiveRoles = userRoles.trim();
        String effectiveEmail = (userEmail != null) ? userEmail.trim() : "";
        String timestamp = String.valueOf(System.currentTimeMillis());
        String signature = InternalSignatureUtils.sign(effectiveUserId, effectiveRoles, effectiveEmail, timestamp, internalSecret);

        try {
            ApiResponse<BookingSummaryDto> response = restClient.get()
                    .uri("/api/v1/bookings/{id}", bookingId)
                    .header("X-User-Id", effectiveUserId)
                    .header("X-User-Roles", effectiveRoles)
                    .header("X-User-Email", effectiveEmail)
                    .header(InternalSignatureUtils.X_INTERNAL_TIMESTAMP, timestamp)
                    .header(InternalSignatureUtils.X_INTERNAL_SIGNATURE, signature)
                    .retrieve()
                    .body(new ParameterizedTypeReference<ApiResponse<BookingSummaryDto>>() {
                    });

            if (response != null && response.data() != null) {
                return response.data();
            }
            throw BusinessException.of(ErrorCode.BOOKING_NOT_FOUND, "Không tìm thấy đơn đặt tour ID: " + bookingId);
        } catch (BusinessException ex) {
            throw ex;
        } catch (HttpClientErrorException.Forbidden ex) {
            throw BusinessException.of(ErrorCode.FORBIDDEN, "Bạn không có quyền thanh toán đơn hàng này");
        } catch (HttpClientErrorException.NotFound ex) {
            throw BusinessException.of(ErrorCode.BOOKING_NOT_FOUND, "Không tìm thấy đơn đặt tour ID: " + bookingId);
        } catch (Exception ex) {
            log.error("Không kết nối được tới booking-service khi đối soát đơn {}: {}", bookingId, ex.getMessage());
            throw BusinessException.of(ErrorCode.SERVICE_UNAVAILABLE,
                    "Dịch vụ đơn hàng tạm thời gián đoạn, không thể đối soát số tiền thanh toán");
        }
    }
}
