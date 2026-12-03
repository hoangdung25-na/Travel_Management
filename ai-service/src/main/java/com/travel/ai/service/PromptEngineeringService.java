package com.travel.ai.service;

import com.travel.ai.dto.AiQueryRequest;
import com.travel.ai.dto.ChatMessageDto;
import com.travel.ai.dto.RetrievedChunkDto;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

/**
 * Service dựng Prompt Template chống ảo giác và chống Prompt Injection (tách
 * SystemMessage / UserMessage / AssistantMessage)
 */
public interface PromptEngineeringService {

    String buildPrompt(AiQueryRequest request, List<RetrievedChunkDto> chunks, String outputFormatInstructions);

    String buildChatPrompt(String userQuery, List<RetrievedChunkDto> chunks);

    String buildChatPrompt(String userQuery, List<RetrievedChunkDto> chunks, List<ChatMessageDto> history);

    /**
     * Xây dựng Prompt đa vai trò (SystemMessage + UserMessage) cho API
     * /recommendations chống Prompt Injection
     */
    Prompt buildRecommendationMessages(AiQueryRequest request, List<RetrievedChunkDto> chunks,
            String outputFormatInstructions);

    /**
     * Xây dựng Prompt đa vai trò (SystemMessage + lịch sử User/AssistantMessage +
     * UserMessage hiện tại) cho Chatbot
     */
    Prompt buildChatMessages(String userQuery, List<RetrievedChunkDto> chunks, List<ChatMessageDto> history);
}
