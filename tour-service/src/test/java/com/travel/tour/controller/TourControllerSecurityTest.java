package com.travel.tour.controller;

import com.travel.common.core.security.InternalSignatureUtils;
import com.travel.common.spring.exception.GlobalExceptionHandler;
import com.travel.tour.config.SecurityConfig;
import com.travel.tour.service.TourService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = TourController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class TourControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TourService tourService;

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
    void searchTours_public_returns200() throws Exception {
        when(tourService.searchTours(any())).thenReturn(Page.empty());
        mockMvc.perform(get("/api/v1/tours"))
                .andExpect(status().isOk());
    }

    @Test
    void guideAssignedSchedules_asTourist_returns403() throws Exception {
        mockMvc.perform(signed(get("/api/v1/tours/guide/assigned"), UUID.randomUUID(), "ROLE_TOURIST", "t@example.com"))
                .andExpect(status().isForbidden());
    }

    @Test
    void guideAssignedSchedules_asGuide_returns200() throws Exception {
        when(tourService.getAssignedSchedulesForGuide(any(), anyBoolean())).thenReturn(List.of());
        mockMvc.perform(signed(get("/api/v1/tours/guide/assigned"), UUID.randomUUID(), "ROLE_GUIDE", "g@example.com"))
                .andExpect(status().isOk());
    }

    @Test
    void assignGuide_asGuide_returns403() throws Exception {
        UUID tourId = UUID.randomUUID();
        UUID scheduleId = UUID.randomUUID();
        mockMvc.perform(signed(
                        patch("/api/v1/tours/" + tourId + "/schedules/" + scheduleId + "/guide")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"guideId\":\"" + UUID.randomUUID() + "\"}"),
                        UUID.randomUUID(), "ROLE_GUIDE", "g@example.com"))
                .andExpect(status().isForbidden());
    }
}
