package com.travel.ai.controller;

import com.travel.ai.config.AiDataInitializer;
import com.travel.ai.config.SecurityConfig;
import com.travel.ai.dto.AiChatResponse;
import com.travel.ai.service.AiRecommendationService;
import com.travel.ai.service.ConversationMemoryService;
import com.travel.ai.service.TourSyncService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AiRecommendationController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AiRecommendationControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AiRecommendationService aiRecommendationService;

    @MockBean
    private AiDataInitializer aiDataInitializer;

    @MockBean
    private TourSyncService tourSyncService;

    @MockBean
    private ConversationMemoryService conversationMemoryService;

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
    void chat_public_returns200() throws Exception {
        when(aiRecommendationService.chat(any(), any())).thenReturn(
                AiChatResponse.builder().conversationId(UUID.randomUUID().toString()).reply("Xin chào").build());
        mockMvc.perform(post("/api/v1/ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Tìm tour Đà Nẵng\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void syncFromTourService_asTourist_returns403() throws Exception {
        mockMvc.perform(signed(post("/api/v1/ai/sync-from-tour-service"), UUID.randomUUID(), "ROLE_TOURIST", "t@example.com"))
                .andExpect(status().isForbidden());
    }

    @Test
    void syncFromTourService_asAdmin_returns200() throws Exception {
        when(tourSyncService.syncAllToursFromTourService()).thenReturn(5);
        mockMvc.perform(signed(post("/api/v1/ai/sync-from-tour-service"), UUID.randomUUID(), "ROLE_ADMIN", "admin@example.com"))
                .andExpect(status().isOk());
    }
}
