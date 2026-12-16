package com.travel.ai.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.ai.constant.AiLexiconConstants;
import com.travel.ai.constant.ChunkType;
import com.travel.ai.dto.AiChatResponse;
import com.travel.ai.dto.AiQueryRequest;
import com.travel.ai.dto.ChatMessageDto;
import com.travel.ai.dto.RetrievedChunkDto;
import com.travel.ai.service.AiRecommendationService;
import com.travel.ai.service.ConversationMemoryService;
import com.travel.ai.service.PromptEngineeringService;
import com.travel.ai.service.SemanticCacheService;
import com.travel.ai.service.TourRetrievalService;
import com.travel.ai.viewmodel.DayItineraryVm;
import com.travel.ai.viewmodel.RecommendedTourVm;
import com.travel.ai.viewmodel.TripRecommendationVm;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiRecommendationServiceImpl implements AiRecommendationService {

    private static final long LLM_TIMEOUT_SECONDS = 20L;
    private static final Pattern LOCATION_CLEAN_PATTERN = Pattern.compile(
            "[^a-zA-Z0-9àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ" +
                    "ÀÁẠẢÃÂẦẤẬẨẪĂẰẮẶẲẴÈÉẸẺẼÊỀẾỆỂỄÌÍỊỈĨÒÓỌỎÕÔỒỐỘỔỖƠỜỚỢỞỠÙÚỤỦŨƯỪỨỰỬỮỲÝỴỶỸĐ\\s]");
    private static final Pattern PRICE_REGEX = Pattern.compile(
            "(?i)(?:giá|chi phí|tổng|từ)[\\s:]*([0-9][0-9.,]*)\\s*(?:vnđ|đ|vnd)?");

    private final TourRetrievalService tourRetrievalService;
    private final PromptEngineeringService promptEngineeringService;
    private final SemanticCacheService semanticCacheService;
    private final ConversationMemoryService conversationMemoryService;
    private final ChatModel chatModel;
    private final ObjectMapper objectMapper;

    // Virtual Thread Executor riêng cho LLM I/O, không chiếm dụng
    // ForkJoinPool.commonPool()
    private final ExecutorService llmExecutor = Executors.newVirtualThreadPerTaskExecutor();

    @PreDestroy
    public void shutdownExecutor() {
        llmExecutor.shutdownNow();
    }

    @Override
    public TripRecommendationVm getRecommendation(AiQueryRequest request) {
        log.info("Bắt đầu xử lý RAG AI Recommendation cho câu hỏi: '{}', dest: '{}', maxBudget: {}, topK: {}",
                request.getQueryText(), request.getDestination(), request.getMaxBudget(), request.getTopK());

        // 1. Composite Cache Key gồm đầy đủ query + destination + maxBudget + topK
        String compositeKey = buildRecommendationCacheKey(request);
        Optional<String> cachedJson = semanticCacheService.getCachedResponse(compositeKey);
        if (cachedJson.isPresent()) {
            try {
                TripRecommendationVm cachedVm = objectMapper.readValue(cachedJson.get(), TripRecommendationVm.class);
                cachedVm.setCached(true);
                log.info("Trả về kết quả từ Redis Semantic Cache thành công!");
                return cachedVm;
            } catch (Exception e) {
                log.warn("Lỗi parse JSON từ Cache Redis, chuyển sang xử lý RAG trực tiếp: {}", e.getMessage());
            }
        }

        // 2. PIPELINE 2: Retrieval & Hybrid Search
        List<RetrievedChunkDto> chunks = tourRetrievalService.retrieveRelevantChunks(request);

        if (chunks.isEmpty()) {
            log.info("Không tìm thấy Tour phù hợp trong Vector DB.");
            return TripRecommendationVm.builder()
                    .introduction(
                            "Rất tiếc, hiện tại hệ thống chưa tìm thấy tour du lịch phù hợp với yêu cầu của bạn. Bạn có thể thử thay đổi khoảng giá hoặc địa điểm tìm kiếm.")
                    .recommendedTours(Collections.emptyList())
                    .detailedItinerary(Collections.emptyList())
                    .cached(false)
                    .build();
        }

        TripRecommendationVm recommendation = null;
        boolean llmSucceeded = false;

        // 3. PIPELINE 3: Generation trên Virtual Thread riêng kèm hủy future khi
        // timeout 15s
        CompletableFuture<TripRecommendationVm> llmFuture = null;
        try {
            BeanOutputConverter<TripRecommendationVm> outputConverter = new BeanOutputConverter<>(
                    TripRecommendationVm.class);
            String formatInstructions = outputConverter.getFormat();
            Prompt structuredPrompt = promptEngineeringService.buildRecommendationMessages(request, chunks,
                    formatInstructions);
            final Prompt finalPrompt = structuredPrompt != null
                    ? structuredPrompt
                    : new Prompt(promptEngineeringService.buildPrompt(request, chunks, formatInstructions));

            llmFuture = CompletableFuture.supplyAsync(() -> {
                log.info("Đã tạo Prompt đa vai trò thành công. Gọi LLM Google Gemini / OpenAI...");
                String responseText = chatModel.call(finalPrompt).getResult().getOutput().getContent();
                return outputConverter.convert(responseText);
            }, llmExecutor);

            recommendation = llmFuture.get(LLM_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            llmSucceeded = recommendation != null;
        } catch (TimeoutException te) {
            if (llmFuture != null) {
                llmFuture.cancel(true);
            }
            log.warn("Timeout 15s khi gọi LLM cho /recommendations -> chuyển sang dữ liệu RAG Chunks cấu trúc.");
        } catch (Exception e) {
            if (llmFuture != null) {
                llmFuture.cancel(true);
            }
            log.warn("Lỗi khi gọi LLM cho /recommendations ({}) -> chuyển sang dữ liệu RAG Chunks cấu trúc.",
                    e.getMessage());
        }

        if (recommendation == null) {
            recommendation = buildStructuredRecommendationFromChunks(request, chunks);
        }
        recommendation.setCached(false);

        // 4. Chỉ lưu Cache Redis khi LLM trả về thành công (không cache câu trả lời
        // fallback lỗi)
        if (llmSucceeded) {
            try {
                String jsonStr = objectMapper.writeValueAsString(recommendation);
                semanticCacheService.cacheResponse(compositeKey, jsonStr);
            } catch (Exception e) {
                log.warn("Lỗi ghi Cache Redis: {}", e.getMessage());
            }
        }

        return recommendation;
    }

    static String buildRecommendationCacheKey(AiQueryRequest request) {
        String q = request.getQueryText() != null ? request.getQueryText().trim().toLowerCase() : "";
        String dest = request.getDestination() != null ? request.getDestination().trim().toLowerCase() : "";
        String budget = request.getMaxBudget() != null
                ? request.getMaxBudget().stripTrailingZeros().toPlainString()
                : "";
        int topK = (request.getTopK() != null && request.getTopK() > 0) ? request.getTopK() : 5;
        return "rec:q=" + q + "|dest=" + dest + "|budget=" + budget + "|topK=" + topK;
    }

    private TripRecommendationVm buildStructuredRecommendationFromChunks(AiQueryRequest request,
            List<RetrievedChunkDto> chunks) {
        String intro = String.format(
                "Dựa trên yêu cầu khám phá '%s'%s, hệ thống gợi ý cho bạn các tour du lịch phù hợp nhất:",
                request.getQueryText(),
                request.getMaxBudget() != null
                        ? " với ngân sách dự kiến " + request.getMaxBudget().toPlainString() + " VNĐ"
                        : "");

        Map<UUID, RecommendedTourVm> tourMap = new LinkedHashMap<>();
        List<DayItineraryVm> itineraries = new ArrayList<>();

        for (RetrievedChunkDto chunk : chunks) {
            UUID tourId = chunk.getTourId();
            if (tourId == null)
                continue;

            if (!tourMap.containsKey(tourId)) {
                String title = extractTitleFromChunk(chunk);
                String code = extractMetadataField(chunk, "code");
                BigDecimal price = extractPriceFromChunk(chunk);

                tourMap.put(tourId, RecommendedTourVm.builder()
                        .tourId(tourId)
                        .code(code.isEmpty() ? null : code)
                        .title(title)
                        .reason("Tour phù hợp với địa điểm và ngân sách bạn tìm kiếm.")
                        .price(price)
                        .pricePerAdult(price)
                        .bookingUrl("/tours/" + tourId)
                        .build());
            }

            if (chunk.getChunkType() == ChunkType.ITINERARY_DAY) {
                int dayNum = itineraries.size() + 1;
                itineraries.add(DayItineraryVm.builder()
                        .day(dayNum)
                        .title("Ngày " + dayNum)
                        .activity(chunk.getContent())
                        .description(chunk.getContent())
                        .build());
            }
        }

        if (itineraries.isEmpty() && !chunks.isEmpty()) {
            itineraries.add(DayItineraryVm.builder()
                    .day(1)
                    .title("Tổng quan hành trình")
                    .activity(chunks.get(0).getContent())
                    .description(chunks.get(0).getContent())
                    .build());
        }

        return TripRecommendationVm.builder()
                .introduction(intro)
                .recommendedTours(new ArrayList<>(tourMap.values()))
                .detailedItinerary(itineraries)
                .cached(false)
                .build();
    }

    private String extractTitleFromChunk(RetrievedChunkDto chunk) {
        if (chunk.getMetadata() != null && !chunk.getMetadata().isBlank()) {
            try {
                JsonNode node = objectMapper.readTree(chunk.getMetadata());
                if (node.has("title") && !node.get("title").isNull()) {
                    return node.get("title").asText();
                }
            } catch (Exception ignored) {
            }
        }

        String content = chunk.getContent();
        if (content.startsWith("Tour:")) {
            int start = content.indexOf("Tour:") + 5;
            int end = content.indexOf("(", start);
            if (end > start) {
                return content.substring(start, end).trim();
            }
        }

        String[] lines = content.split("\n");
        return lines[0].length() > 80 ? lines[0].substring(0, 80) : lines[0];
    }

    BigDecimal extractPriceFromChunk(RetrievedChunkDto chunk) {
        if (chunk.getMetadata() != null && !chunk.getMetadata().isBlank()) {
            try {
                JsonNode node = objectMapper.readTree(chunk.getMetadata());
                if (node.has("price") && !node.get("price").isNull()) {
                    String raw = node.get("price").asText("").trim();
                    if (!raw.isEmpty()) {
                        return new BigDecimal(raw);
                    }
                }
            } catch (Exception ignored) {
            }
        }

        try {
            Matcher m = PRICE_REGEX.matcher(chunk.getContent());
            if (m.find()) {
                return parseVietnamesePriceToken(m.group(1));
            }
        } catch (Exception ignored) {
        }

        return BigDecimal.ZERO;
    }

    /**
     * Phân tích số tiền an toàn: tránh lỗi nhân 100 lần khi chuỗi có phần thập phân
     * ".00" hoặc ",00"
     */
    static BigDecimal parseVietnamesePriceToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return BigDecimal.ZERO;
        }
        String token = rawToken.trim();
        // Nếu kết thúc bằng .XX hoặc ,XX (đúng 2 chữ số thập phân ở cuối, vd:
        // 7490000.00) -> cắt phần thập phân
        if (token.matches(".*\\.\\d{2}$") && !token.matches("^\\d{1,3}(\\.\\d{3})+$")) {
            token = token.substring(0, token.length() - 3);
        } else if (token.matches(".*,\\d{2}$") && !token.matches("^\\d{1,3}(,\\d{3})+$")) {
            token = token.substring(0, token.length() - 3);
        }
        String digitsOnly = token.replace(".", "").replace(",", "");
        if (digitsOnly.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(digitsOnly);
    }

    private String extractMetadataField(RetrievedChunkDto chunk, String fieldName) {
        if (chunk.getMetadata() != null && !chunk.getMetadata().isBlank()) {
            try {
                JsonNode node = objectMapper.readTree(chunk.getMetadata());
                if (node.has(fieldName) && !node.get(fieldName).isNull()) {
                    return node.get(fieldName).asText("").trim();
                }
            } catch (Exception ignored) {
            }
        }
        return "";
    }

    private BigDecimal extractChildPriceFromChunk(RetrievedChunkDto chunk, BigDecimal adultPrice) {
        if (chunk.getMetadata() != null && !chunk.getMetadata().isBlank()) {
            try {
                JsonNode node = objectMapper.readTree(chunk.getMetadata());
                if (node.has("price_child") && !node.get("price_child").isNull()) {
                    BigDecimal cp = new BigDecimal(node.get("price_child").asText());
                    if (cp.compareTo(BigDecimal.ZERO) > 0)
                        return cp;
                }
            } catch (Exception ignored) {
            }
        }
        // Thống nhất giá trẻ em = 75% giá người lớn (khớp booking-service)
        if (adultPrice != null && adultPrice.compareTo(BigDecimal.ZERO) > 0) {
            return adultPrice.multiply(new BigDecimal("0.75")).setScale(0, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO;
    }

    @Override
    public String chat(String promptText) {
        AiChatResponse response = chat(null, promptText);
        return response != null ? response.getReply() : "";
    }

    @Override
    public AiChatResponse chat(String conversationId, String promptText) {
        String finalConversationId = (conversationId != null && !conversationId.isBlank())
                ? conversationId.trim()
                : UUID.randomUUID().toString();

        log.info("Xử lý yêu cầu Chatbot AI cho Conversation [{}]: '{}'", finalConversationId, promptText);

        if (promptText == null || promptText.isBlank()) {
            String defaultGreeting = "Xin chào! Tôi là Trợ lý AI Du lịch 24/7 của Travel Platform. Tôi có thể hỗ trợ bạn tìm kiếm tour, giải đáp thủ tục, chính sách hoàn hủy vé hoặc tư vấn kinh nghiệm du lịch tại Việt Nam và quốc tế!";
            return AiChatResponse.builder()
                    .conversationId(finalConversationId)
                    .reply(defaultGreeting)
                    .build();
        }

        String queryClean = promptText.trim();
        String lower = queryClean.toLowerCase();

        if (AiLexiconConstants.isGreeting(lower)) {
            String welcomeMsg = "Dạ xin chào quý khách! 👋 Em là **Trợ lý AI Du lịch 24/7** của Travel Platform.\nEm có thể hỗ trợ quý khách:\n• **Tư vấn và gợi ý tour du lịch** theo ngân sách và điểm đến\n• **Giải đáp chính sách hoàn hủy vé, đặt cọc & thanh toán**\n• **Thủ tục giấy tờ tùy thân (CCCD, Hộ chiếu, Visa)**.\nQuý khách đang muốn đi đâu hoặc cần hỗ trợ gì cứ nhắn em nhé!";

            conversationMemoryService.saveMessage(finalConversationId, "user", queryClean);
            conversationMemoryService.saveMessage(finalConversationId, "assistant", welcomeMsg);

            return AiChatResponse.builder()
                    .conversationId(finalConversationId)
                    .reply(welcomeMsg)
                    .build();
        }

        List<ChatMessageDto> history = conversationMemoryService.getRecentMessages(finalConversationId, 6);

        if (history.isEmpty()) {
            try {
                Optional<String> cached = semanticCacheService.getCachedResponse("chat:" + lower);
                if (cached.isPresent()) {
                    log.info("Trả về câu trả lời Chatbot từ Redis Cache siêu tốc!");
                    String cachedReply = cached.get();
                    conversationMemoryService.saveMessage(finalConversationId, "user", queryClean);
                    conversationMemoryService.saveMessage(finalConversationId, "assistant", cachedReply);
                    return AiChatResponse.builder()
                            .conversationId(finalConversationId)
                            .reply(cachedReply)
                            .build();
                }
            } catch (Exception e) {
                log.warn("Lỗi kiểm tra Redis Cache cho chatbot: {}", e.getMessage());
            }
        }

        String effectiveSearchQuery = enrichSearchQueryWithHistory(queryClean, history);
        List<RetrievedChunkDto> chunks = tourRetrievalService.retrieveKnowledgeChunks(effectiveSearchQuery, 4);

        // Thay thế retrieveKnowledgeChunks("", 4) bằng getFeaturedTourChunks(4)
        boolean usedFeaturedFallback = false;
        if (chunks == null || chunks.isEmpty()) {
            log.info("Không có chunks khớp trực tiếp cho '{}'. Tự động nạp danh sách tour tiêu biểu.", queryClean);
            chunks = tourRetrievalService.getFeaturedTourChunks(4);
            usedFeaturedFallback = true;
        }

        final List<RetrievedChunkDto> finalChunks = (chunks != null) ? chunks : Collections.emptyList();

        // Gọi LLM trên Virtual Thread riêng với Prompt tách
        // System/User/AssistantMessage
        String finalReply = null;
        CompletableFuture<String> llmFuture = null;
        try {
            Prompt chatPrompt = promptEngineeringService.buildChatMessages(queryClean, finalChunks, history);
            final Prompt finalPrompt = chatPrompt != null
                    ? chatPrompt
                    : new Prompt(promptEngineeringService.buildChatPrompt(queryClean, finalChunks, history));

            llmFuture = CompletableFuture
                    .supplyAsync(() -> chatModel.call(finalPrompt).getResult().getOutput().getContent(), llmExecutor);

            String aiResponse = llmFuture.get(LLM_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (aiResponse != null && !aiResponse.isBlank()) {
                finalReply = aiResponse;
                if (history.isEmpty()) {
                    try {
                        semanticCacheService.cacheResponse("chat:" + lower, finalReply);
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (TimeoutException te) {
            if (llmFuture != null) {
                llmFuture.cancel(true);
            }
            log.warn("Gọi LLM quá thời gian 15s, hủy future và chuyển sang tổng hợp tri thức RAG từ CSDL!");
        } catch (Exception e) {
            if (llmFuture != null) {
                llmFuture.cancel(true);
            }
            log.warn("Không thể gọi LLM bên ngoài ({}): chuyển sang tổng hợp tri thức RAG từ CSDL", e.getMessage());
        }

        // FALLBACK RAG TỰ ĐỘNG TỪ CSDL — KHÔNG cache câu trả lời fallback lỗi!
        if (finalReply == null || finalReply.isBlank()) {
            finalReply = buildConversationalFallbackFromChunks(finalChunks, queryClean, usedFeaturedFallback);
        }

        conversationMemoryService.saveMessage(finalConversationId, "user", queryClean);
        conversationMemoryService.saveMessage(finalConversationId, "assistant", finalReply);

        return AiChatResponse.builder()
                .conversationId(finalConversationId)
                .reply(finalReply)
                .build();
    }

    private String enrichSearchQueryWithHistory(String currentQuery, List<ChatMessageDto> history) {
        if (history == null || history.isEmpty()) {
            return currentQuery;
        }

        String lower = currentQuery.toLowerCase();
        boolean hasRelativePronoun = AiLexiconConstants.hasRelativePronoun(lower);

        if (hasRelativePronoun || currentQuery.split("\\s+").length <= 6) {
            for (int i = history.size() - 1; i >= 0; i--) {
                ChatMessageDto msg = history.get(i);
                if ("user".equalsIgnoreCase(msg.getRole()) && !msg.getContent().equalsIgnoreCase(currentQuery)) {
                    log.info("Phát hiện ngữ cảnh đa lượt: Mở rộng truy vấn từ '{}' kết hợp với câu trước '{}'",
                            currentQuery, msg.getContent());
                    return msg.getContent() + " " + currentQuery;
                }
            }
        }
        return currentQuery;
    }


    private String buildConversationalFallbackFromChunks(List<RetrievedChunkDto> chunks, String userQuery,
            boolean usedFeaturedFallback) {
        if (chunks == null || chunks.isEmpty()) {
            return "Dạ cảm ơn bạn đã nhắn tin cho Trợ lý Du lịch! Hiện tại hệ thống chưa tìm thấy thông tin tour hoặc quy định phù hợp với yêu cầu này. Bạn vui lòng liên hệ trực tiếp Tổng đài CSKH 24/7 qua Hotline **1900 6868** để được nhân viên hỗ trợ chi tiết nhé! 📞";
        }

        List<RetrievedChunkDto> policyChunks = chunks.stream()
                .filter(c -> c.getChunkType() == ChunkType.POLICY)
                .toList();

        List<RetrievedChunkDto> tourChunks = chunks.stream()
                .filter(c -> c.getChunkType() == ChunkType.METADATA || c.getChunkType() == ChunkType.ITINERARY_DAY)
                .toList();

        RetrievedChunkDto topChunk = chunks.get(0);

        double maxPolicyScore = policyChunks.stream()
                .mapToDouble(c -> c.getSimilarityScore() != null ? c.getSimilarityScore() : 0.0)
                .max().orElse(0.0);

        double maxTourScore = tourChunks.stream()
                .mapToDouble(c -> c.getSimilarityScore() != null ? c.getSimilarityScore() : 0.0)
                .max().orElse(0.0);

        boolean isPolicyDominant = topChunk.getChunkType() == ChunkType.POLICY
                && (maxPolicyScore >= maxTourScore || tourChunks.isEmpty());

        if (isPolicyDominant) {
            RetrievedChunkDto bestPolicy = policyChunks.get(0);
            return "📋 **Thông tin từ Hệ thống Quy định & Chính sách Travel Platform:**\n\n"
                    + bestPolicy.getContent().trim()
                    + "\n\n👉 Nếu quý khách cần giải đáp thêm, vui lòng liên hệ Tổng đài CSKH: **1900 6868**!";
        }

        if (!tourChunks.isEmpty()) {
            String lowerQuery = userQuery != null ? userQuery.toLowerCase() : "";
            boolean askingHotelOrPickup = lowerQuery.contains("khách sạn") || lowerQuery.contains("resort")
                    || lowerQuery.contains("ở đâu") || lowerQuery.contains("đón") || lowerQuery.contains("trả")
                    || lowerQuery.contains("tập trung") || lowerQuery.contains("lưu trú");
            boolean askingItinerary = lowerQuery.contains("lịch trình") || lowerQuery.contains("ngày 1")
                    || lowerQuery.contains("ngày 2") || lowerQuery.contains("ngày 3") || lowerQuery.contains("đi những đâu")
                    || lowerQuery.contains("chơi gì") || lowerQuery.contains("tham quan");
            boolean askingPrice = lowerQuery.contains("giá") || lowerQuery.contains("bao nhiêu tiền")
                    || lowerQuery.contains("chi phí") || lowerQuery.contains("trẻ em") || lowerQuery.contains("ngân sách");

            // Kiểm tra xem người dùng có hỏi đích danh một địa điểm cụ thể không, tránh giới thiệu nhầm tour khác địa điểm
            String requestedDestination = extractExplicitDestinationPhrase(userQuery);
            boolean destinationMismatch = false;
            List<RetrievedChunkDto> displayTours = tourChunks;

            if (requestedDestination != null) {
                List<RetrievedChunkDto> matchedTours = tourChunks.stream()
                        .filter(c -> chunkContainsPhrase(c, requestedDestination))
                        .toList();
                if (!matchedTours.isEmpty()) {
                    displayTours = matchedTours;
                } else {
                    destinationMismatch = true;
                }
            }

            StringBuilder reply = new StringBuilder();
            if (destinationMismatch) {
                reply.append(String.format(
                        "😔 Hiện tại hệ thống **chưa có tour du lịch đi %s**. Bạn có thể tham khảo một số tour nổi bật khác hiện có tại Travel Platform:\n\n",
                        requestedDestination));
            } else if (usedFeaturedFallback) {
                reply.append("🔎 Hiện tại hệ thống chưa tìm thấy tour khớp chính xác với yêu cầu của bạn. Dưới đây là một số tour nổi bật khác để bạn tham khảo:\n\n");
            } else if (askingHotelOrPickup) {
                reply.append("🏨 **Thông tin Khách sạn lưu trú & Điểm đón/trả khách của các Tour phù hợp:**\n\n");
            } else if (askingItinerary) {
                reply.append("🗓️ **Chi tiết Lịch trình tham quan các Tour phù hợp với yêu cầu của quý khách:**\n\n");
            } else if (askingPrice) {
                reply.append("💰 **Bảng giá tham khảo & Thông tin chi tiết các Tour phù hợp:**\n\n");
            } else {
                reply.append("🌟 **Dưới đây là các Tour du lịch phù hợp nhất tìm thấy từ hệ thống dành cho bạn:**\n\n");
            }

            Set<UUID> addedTours = new HashSet<>();
            int index = 1;

            for (RetrievedChunkDto chunk : displayTours) {
                UUID tourId = chunk.getTourId();
                if (tourId != null && addedTours.add(tourId)) {
                    String title = extractTitleFromChunk(chunk);
                    BigDecimal price = extractPriceFromChunk(chunk);
                    String tourLink = "/tours/" + tourId.toString();

                    String hotelName = extractMetadataField(chunk, "hotel_name");
                    String pickupLocation = extractMetadataField(chunk, "pickup_location");
                    String dropoffLocation = extractMetadataField(chunk, "dropoff_location");
                    String itinerarySummary = extractMetadataField(chunk, "itinerary_summary");
                    String scheduleSummary = extractMetadataField(chunk, "schedule_summary");
                    BigDecimal childPrice = extractChildPriceFromChunk(chunk, price);

                    reply.append(String.format("%d. **[%s](%s)**\n", index++, title, tourLink));
                    if (price.compareTo(BigDecimal.ZERO) > 0) {
                        reply.append(String.format("   • **Giá vé người lớn:** %,.0f VNĐ/người", price.doubleValue()));
                        if (childPrice.compareTo(BigDecimal.ZERO) > 0) {
                            reply.append(String.format(" | **Trẻ em (75%%):** %,.0f VNĐ/trẻ em", childPrice.doubleValue()));
                        }
                        reply.append("\n");
                    }
                    if (!hotelName.isEmpty()) {
                        reply.append("   • **Lưu trú:** ").append(hotelName).append("\n");
                    }
                    if (!pickupLocation.isEmpty()) {
                        reply.append("   • **Điểm đón:** ").append(pickupLocation).append("\n");
                    }
                    if (!dropoffLocation.isEmpty() && askingHotelOrPickup) {
                        reply.append("   • **Điểm trả:** ").append(dropoffLocation).append("\n");
                    }
                    if (!scheduleSummary.isEmpty()) {
                        reply.append("   • **Lịch khởi hành:** ").append(scheduleSummary).append("\n");
                    }
                    if (!itinerarySummary.isEmpty() && askingItinerary) {
                        reply.append("   • **Lịch trình tóm tắt:** ").append(itinerarySummary).append("\n");
                    }
                    reply.append("\n");
                }
            }

            reply.append("👉 Quý khách có thể bấm trực tiếp vào tên tour màu xanh ở trên để xem chi tiết lịch trình và đặt chỗ, hoặc gọi Hotline **1900 6868** để được tư vấn thêm nhé!");
            return reply.toString();
        }

        return "📋 **Thông tin tham khảo từ Travel Platform:**\n\n"
                + topChunk.getContent().trim()
                + "\n\n👉 Cần hỗ trợ thêm, vui lòng liên hệ Hotline **1900 6868**!";
    }

    /**
     * Trích xuất cụm địa điểm cụ thể từ câu hỏi của người dùng (ví dụ: "có tour nào
     * đi đà lạt không bạn" -> "đà lạt").
     * Trả về null nếu câu hỏi không nêu rõ địa điểm cụ thể (chỉ hỏi chung về giá,
     * khách sạn, chính sách...).
     */
    static String extractExplicitDestinationPhrase(String userQuery) {
        if (userQuery == null || userQuery.isBlank()) {
            return null;
        }
        String cleaned = LOCATION_CLEAN_PATTERN.matcher(userQuery.toLowerCase()).replaceAll(" ").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        String[] tokens = cleaned.split("\\s+");
        for (int i = 0; i < tokens.length; i++) {
            boolean isDuLich = "du".equals(tokens[i]) && i + 1 < tokens.length && "lịch".equals(tokens[i + 1]);
            boolean isTrigger = isDuLich
                    || "đi".equals(tokens[i])
                    || "tới".equals(tokens[i])
                    || "đến".equals(tokens[i])
                    || "tour".equals(tokens[i]);
            if (!isTrigger) {
                continue;
            }
            int start = isDuLich ? i + 2 : i + 1;
            List<String> destWords = new ArrayList<>();
            for (int j = start; j < tokens.length && destWords.size() < 3; j++) {
                String w = tokens[j];
                if (w.length() < 2
                        || AiLexiconConstants.isStopWord(w)
                        || AiLexiconConstants.TRAVEL_KEYWORDS.contains(w)
                        || "khách".equals(w)
                        || "sạn".equals(w)
                        || "đón".equals(w)
                        || "trả".equals(w)
                        || "như".equals(w)
                        || "thế".equals(w)
                        || "đâu".equals(w)
                        || "rẻ".equals(w)
                        || "đẹp".equals(w)
                        || "nổi".equals(w)
                        || "bật".equals(w)) {
                    break;
                }
                destWords.add(w);
            }
            if (!destWords.isEmpty()) {
                return String.join(" ", destWords);
            }
        }
        return null;
    }

    private boolean chunkContainsPhrase(RetrievedChunkDto chunk, String phrase) {
        if (chunk == null || phrase == null || phrase.isBlank()) {
            return false;
        }
        String needle = phrase.toLowerCase();
        String content = chunk.getContent() != null ? chunk.getContent().toLowerCase() : "";
        String metadata = chunk.getMetadata() != null ? chunk.getMetadata().toLowerCase() : "";
        return content.contains(needle) || metadata.contains(needle);
    }
}
