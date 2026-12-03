package com.travel.payment.controller;

import com.travel.common.core.security.InternalSignatureUtils;
import com.travel.common.spring.exception.GlobalExceptionHandler;
import com.travel.payment.config.SecurityConfig;
import com.travel.payment.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = PaymentController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class PaymentControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PaymentService paymentService;

    private MockHttpServletRequestBuilder signed(MockHttpServletRequestBuilder req, UUID userId, String roles, String email) {
        String ts = String.valueOf(System.currentTimeMillis());
        String sig = InternalSignatureUtils.sign(userId.toString(), roles, email, ts, InternalSignatureUtils.DEFAULT_DEV_SECRET);
        return req.header("X-User-Id", userId.toString())
                .header("X-User-Roles", roles)
                .header("X-User-Email", email)
                .header(InternalSignatureUtils.X_INTERNAL_TIMESTAMP, ts)
                .header(InternalSignatureUtils.X_INTERNAL_SIGNATURE, sig);
    }

    @Test
    void createPaymentUrl_unauthenticated_returns401() throws Exception {
        mockMvc.perform(post("/api/v1/payments/create-url")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + UUID.randomUUID() + "\",\"paymentMethod\":\"VNPAY\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void vnpayIpn_public_returns200() throws Exception {
        when(paymentService.processVnPayCallback(anyMap())).thenReturn(Map.of("RspCode", "97", "Message", "Invalid signature"));
        mockMvc.perform(get("/api/v1/payments/vnpay-ipn").param("vnp_TxnRef", "REF123"))
                .andExpect(status().isOk());
    }

    @Test
    void refundPayment_asTourist_returns403() throws Exception {
        mockMvc.perform(signed(
                        post("/api/v1/payments/" + UUID.randomUUID() + "/refund")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"Hủy tour\"}"),
                        UUID.randomUUID(), "ROLE_TOURIST", "t@example.com"))
                .andExpect(status().isForbidden());
    }
}
