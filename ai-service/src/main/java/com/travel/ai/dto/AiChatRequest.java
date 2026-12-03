package com.travel.ai.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload cho API trò chuyện 24/7 với Trợ lý AI (Multi-turn Chat)
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiChatRequest {

    /**
     * Mã định danh phiên hội thoại (UUID).
     * Nếu client không truyền, hệ thống sẽ tự động khởi tạo mới.
     */
    @Size(max = 64, message = "conversationId không hợp lệ")
    private String conversationId;

    /**
     * Nội dung câu hỏi của người dùng
     */
    @Size(max = 1000, message = "Nội dung câu hỏi tối đa 1000 ký tự")
    private String promptText;

    /**
     * Tên trường thay thế (hỗ trợ tương thích ngược với Frontend)
     */
    @Size(max = 1000, message = "Nội dung tin nhắn tối đa 1000 ký tự")
    private String message;

    public String getEffectiveMessage() {
        if (promptText != null && !promptText.isBlank()) {
            return promptText.trim();
        }
        if (message != null && !message.isBlank()) {
            return message.trim();
        }
        return "";
    }
}
