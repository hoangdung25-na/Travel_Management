package com.travel.booking.controller;

import com.travel.booking.config.SecurityConfig;
import com.travel.booking.service.BookingService;
import com.travel.booking.viewmodel.GuidePassengerVm;
import com.travel.common.core.security.InternalSignatureUtils;
import com.travel.common.spring.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = BookingController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class BookingControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BookingService bookingService;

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
    void myBookings_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/bookings/my-bookings"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminAllBookings_asTourist_returns403() throws Exception {
        mockMvc.perform(signed(get("/api/v1/bookings/admin/all"), UUID.randomUUID(), "ROLE_TOURIST", "t@example.com"))
                .andExpect(status().isForbidden());
    }

    @Test
    void checkIn_asTourist_returns403() throws Exception {
        mockMvc.perform(signed(
                        post("/api/v1/bookings/check-in")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"passengerId\":\"" + UUID.randomUUID() + "\",\"checkedIn\":true}"),
                        UUID.randomUUID(), "ROLE_TOURIST", "t@example.com"))
                .andExpect(status().isForbidden());
    }

    @Test
    void checkIn_asGuide_returns200() throws Exception {
        when(bookingService.checkInPassenger(any(), any())).thenReturn(
                GuidePassengerVm.builder().passengerId(UUID.randomUUID()).checkedIn(true).build());
        mockMvc.perform(signed(
                        post("/api/v1/bookings/check-in")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"passengerId\":\"" + UUID.randomUUID() + "\",\"checkedIn\":true}"),
                        UUID.randomUUID(), "ROLE_GUIDE", "g@example.com"))
                .andExpect(status().isOk());
    }
}
