package com.travel.payment.client.impl;

import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import com.travel.payment.config.VnPayProperties;
import com.travel.payment.entity.Payment;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VnPayGatewayClientImplTest {

    @Test
    void refund_inDevProfileWithoutUrl_returnsMockSuccess() {
        VnPayProperties props = new VnPayProperties();
        props.setRefundApiUrl("");
        MockEnvironment env = new MockEnvironment().withProperty("spring.profiles.active", "dev");
        env.setActiveProfiles("dev");

        VnPayGatewayClientImpl client = new VnPayGatewayClientImpl(props, env, RestClient.builder());
        Payment payment = Payment.builder()
                .id(UUID.randomUUID())
                .bookingId(UUID.randomUUID())
                .amount(new BigDecimal("1500000.00"))
                .build();

        assertThat(client.refund(payment, null, "Test dev refund")).isEqualTo("00");
    }

    @Test
    void refund_inProdProfileWithoutUrl_returnsPendingManual() {
        VnPayProperties props = new VnPayProperties();
        props.setRefundApiUrl("");
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        VnPayGatewayClientImpl client = new VnPayGatewayClientImpl(props, env, RestClient.builder());
        Payment payment = Payment.builder()
                .id(UUID.randomUUID())
                .bookingId(UUID.randomUUID())
                .amount(new BigDecimal("1500000.00"))
                .build();

        assertThat(client.refund(payment, null, "Prod refund")).isEqualTo(VnPayGatewayClientImpl.CODE_PENDING_MANUAL);
    }

    @Test
    void bookingServiceClient_missingAuthContext_throwsUnauthorizedInsteadOfAdminFallback() {
        BookingServiceClientImpl client = new BookingServiceClientImpl(
                RestClient.builder(), "http://localhost:8083", "test-secret");

        assertThatThrownBy(() -> client.getBookingById(UUID.randomUUID(), null, null, null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }
}
