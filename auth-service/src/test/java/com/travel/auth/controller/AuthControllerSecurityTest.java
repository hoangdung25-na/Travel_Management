package com.travel.auth.controller;

import com.travel.auth.config.SecurityConfig;
import com.travel.auth.service.AuthService;
import com.travel.common.core.security.InternalSignatureUtils;
import com.travel.common.spring.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuthController.class, AdminAuthController.class})
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AuthControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthService authService;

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
    void getProfile_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminUsers_spoofedHeaderWithoutValidSignature_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/admin/users")
                        .header("X-User-Id", UUID.randomUUID().toString())
                        .header("X-User-Roles", "ROLE_ADMIN")
                        .header("X-User-Email", "attacker@evil.com")
                        .header(InternalSignatureUtils.X_INTERNAL_TIMESTAMP, String.valueOf(System.currentTimeMillis()))
                        .header(InternalSignatureUtils.X_INTERNAL_SIGNATURE, "deadbeef"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminUsers_asTourist_returns403() throws Exception {
        mockMvc.perform(signed(get("/api/v1/auth/admin/users"), UUID.randomUUID(), "ROLE_TOURIST", "t@example.com"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminUsers_asAdmin_returns200() throws Exception {
        when(authService.getAllUsers(any(), any(), any(), any())).thenReturn(Page.empty());
        mockMvc.perform(signed(get("/api/v1/auth/admin/users"), UUID.randomUUID(), "ROLE_ADMIN", "admin@example.com"))
                .andExpect(status().isOk());
    }
}
