package com.travel.ai.controller;

import com.travel.ai.config.AiDataInitializer;
import com.travel.ai.dto.AiChatRequest;
import com.travel.ai.dto.AiChatResponse;
import com.travel.ai.dto.AiQueryRequest;
import com.travel.ai.service.AiRecommendationService;
import com.travel.ai.service.ConversationMemoryService;
import com.travel.ai.service.TourSyncService;
import com.travel.ai.viewmodel.TripRecommendationVm;
import com.travel.common.core.dto.ApiResponse;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import com.travel.common.security.context.UserContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/**
 * REST Controller tiếp nhận các yêu cầu tư vấn tour du lịch thông minh từ khách hàng (RAG AI Service)
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiRecommendationController {

    private final AiRecommendationService aiRecommendationService;
    private final AiDataInitializer aiDataInitializer;
    private final TourSyncService tourSyncService;
    private final ConversationMemoryService conversationMemoryService;

    @PostMapping("/recommendations")
    public ApiResponse<TripRecommendationVm> getRecommendations(@Valid @RequestBody AiQueryRequest request) {
        String userIdStr = getCurrentUserIdString();
        log.info("REST Request tư vấn AI RAG từ User [{}]: '{}'", userIdStr, request.getQueryText());

        TripRecommendationVm recommendation = aiRecommendationService.getRecommendation(request);
        return ApiResponse.ok(recommendation, "Lấy bài tư vấn tour du lịch từ RAG AI thành công");
    }

    @PostMapping("/chat")
    public ApiResponse<AiChatResponse> chat(@Valid @RequestBody(required = false) AiChatRequest request) {
        String prompt = request != null ? request.getEffectiveMessage() : "";
        String rawConversationId = request != null ? request.getConversationId() : null;
        String validatedConversationId = validateOptionalUuid(rawConversationId);
        String scopedConversationKey = buildScopedConversationKey(validatedConversationId);

        log.info("REST Request Chatbot AI cho Conversation [{}]: length={}", validatedConversationId, prompt.length());
        AiChatResponse reply = aiRecommendationService.chat(scopedConversationKey, prompt);
        // Trả về conversationId chuẩn UUID (không lộ userId prefix nội bộ)
        String publicConversationId = validatedConversationId != null
                ? validatedConversationId
                : extractPublicConversationId(reply.getConversationId());
        reply.setConversationId(publicConversationId);
        return ApiResponse.ok(reply, "Phản hồi từ AI Chatbot thành công");
    }

    @DeleteMapping("/chat/{conversationId}")
    public ApiResponse<String> clearConversation(@PathVariable String conversationId) {
        String validated = validateRequiredUuid(conversationId);
        String scopedKey = buildScopedConversationKey(validated);
        log.info("REST Request xóa phiên hội thoại [{}]", validated);
        conversationMemoryService.clearConversation(scopedKey);
        return ApiResponse.ok("Đã xóa phiên hội thoại thành công", "Xóa phiên thành công");
    }

    @PostMapping("/seed-data")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<String> seedData() {
        log.info("Yêu cầu nạp lại dữ liệu RAG mẫu thủ công...");
        try {
            aiDataInitializer.run();
            return ApiResponse.ok("Nạp dữ liệu RAG mẫu vào CSDL tour_embeddings thành công!");
        } catch (Exception e) {
            log.error("Lỗi khi nạp dữ liệu RAG mẫu: {}", e.getMessage(), e);
            throw BusinessException.of(
                    ErrorCode.INTERNAL_SERVER_ERROR,
                    "Lỗi khi nạp dữ liệu RAG: " + e.getMessage()
            );
        }
    }

    @PostMapping("/sync-from-tour-service")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> syncFromTourService() {
        log.info("REST Request kích hoạt đồng bộ toàn bộ Tour thật từ tour-service sang AI...");
        int count = tourSyncService.syncAllToursFromTourService();
        return ApiResponse.ok(
                Map.of(
                        "syncedCount", count,
                        "message", "Đã đồng bộ thành công " + count + " tour thật từ tour-service vào AI Vector DB!"
                ),
                "Đồng bộ dữ liệu Tour thật thành công"
        );
    }

    private String validateOptionalUuid(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return validateRequiredUuid(value);
    }

    private String validateRequiredUuid(String value) {
        try {
            return UUID.fromString(value.trim()).toString();
        } catch (IllegalArgumentException ex) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST, "Mã phiên hội thoại (conversationId) phải đúng định dạng UUID");
        }
    }

    private String buildScopedConversationKey(String conversationId) {
        String resolvedId = (conversationId != null && !conversationId.isBlank())
                ? conversationId
                : UUID.randomUUID().toString();
        String userId = getCurrentUserIdString();
        return "Anonymous".equals(userId) ? resolvedId : userId + ":" + resolvedId;
    }

    private String extractPublicConversationId(String scopedKey) {
        if (scopedKey == null) {
            return UUID.randomUUID().toString();
        }
        int sep = scopedKey.lastIndexOf(':');
        return sep >= 0 ? scopedKey.substring(sep + 1) : scopedKey;
    }

    private String getCurrentUserIdString() {
        try {
            return UserContext.getUserId() != null && !UserContext.getUserId().isBlank()
                    ? UserContext.getUserId().trim()
                    : "Anonymous";
        } catch (Exception e) {
            return "Anonymous";
        }
    }
}
