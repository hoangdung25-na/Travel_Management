package com.travel.ai.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.embedding.EmbeddingResponseMetadata;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Configuration
@Slf4j
public class GeminiEmbeddingConfig {

    public static final int TARGET_DIMENSIONS = 768;
    private static final String PLACEHOLDER_KEY = "local-dev-placeholder";

    @Value("${spring.ai.openai.api-key:local-dev-placeholder}")
    private String apiKey;

    @Value("${spring.ai.openai.base-url:https://generativelanguage.googleapis.com/v1beta/openai/}")
    private String baseUrl;

    @Value("${spring.ai.openai.embedding.options.model:gemini-embedding-001}")
    private String embeddingModelName;

    @Bean
    @Primary
    public EmbeddingModel embeddingModel() {
        return new CustomGeminiEmbeddingModel(apiKey, baseUrl, embeddingModelName);
    }

    public static class CustomGeminiEmbeddingModel implements EmbeddingModel {

        private final String apiKey;
        private final String endpointUrl;
        private final String modelName;
        private final RestTemplate restTemplate;

        public CustomGeminiEmbeddingModel(String apiKey, String baseUrl, String modelName) {
            this.apiKey = apiKey;
            String cleanBase = baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
            this.endpointUrl = cleanBase + "embeddings";
            this.modelName = (modelName != null && !modelName.isBlank()) ? modelName.trim() : "text-embedding-004";

            org.springframework.http.client.SimpleClientHttpRequestFactory requestFactory =
                    new org.springframework.http.client.SimpleClientHttpRequestFactory();
            requestFactory.setConnectTimeout(10000);
            requestFactory.setReadTimeout(30000);
            this.restTemplate = new RestTemplate(requestFactory);
        }

        @Override
        public float[] embed(String text) {
            List<float[]> results = embedTexts(Collections.singletonList(text));
            if (results == null || results.isEmpty()) {
                throw new IllegalStateException("Embedding API trả về danh sách rỗng");
            }
            return results.get(0);
        }

        @Override
        public float[] embed(Document document) {
            return embed(document.getContent());
        }

        @Override
        public List<float[]> embed(List<String> texts) {
            return embedTexts(texts);
        }

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<String> instructions = request.getInstructions();
            List<float[]> vectors = embedTexts(instructions);
            List<Embedding> embeddings = new ArrayList<>(vectors.size());
            for (int i = 0; i < vectors.size(); i++) {
                embeddings.add(new Embedding(vectors.get(i), i));
            }
            return new EmbeddingResponse(embeddings, new EmbeddingResponseMetadata(modelName, new EmptyUsage()));
        }

        @SuppressWarnings("unchecked")
        private List<float[]> embedTexts(List<String> texts) {
            if (texts == null || texts.isEmpty()) {
                return Collections.emptyList();
            }

            if (apiKey == null || apiKey.isBlank() || PLACEHOLDER_KEY.equalsIgnoreCase(apiKey.trim())) {
                throw new IllegalStateException("GEMINI_API_KEY chưa được cấu hình (đang dùng placeholder)");
            }

            try {
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.setBearerAuth(apiKey.trim());

                // Gửi batch 1 lần với đúng model cấu hình và dimensions = 768
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("model", modelName);
                body.put("input", texts);
                body.put("dimensions", TARGET_DIMENSIONS);

                HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
                Map<String, Object> response = restTemplate.postForObject(endpointUrl, entity, Map.class);

                if (response == null || !response.containsKey("data")) {
                    throw new IllegalStateException("Phản hồi từ Embedding API không có trường 'data'");
                }

                List<Map<String, Object>> data = (List<Map<String, Object>>) response.get("data");
                if (data == null || data.size() != texts.size()) {
                    throw new IllegalStateException("Số lượng vector trả về không khớp số lượng văn bản đầu vào");
                }

                // Sắp xếp theo index để đảm bảo đúng thứ tự batch
                data.sort(Comparator.comparingInt(item -> {
                    Object idx = item.get("index");
                    return idx instanceof Number n ? n.intValue() : 0;
                }));

                List<float[]> resultList = new ArrayList<>(data.size());
                for (Map<String, Object> item : data) {
                    List<Number> rawVec = (List<Number>) item.get("embedding");
                    if (rawVec == null || rawVec.isEmpty()) {
                        throw new IllegalStateException("Embedding API trả về vector rỗng");
                    }
                    resultList.add(toNormalized768(rawVec));
                }
                return resultList;
            } catch (RuntimeException ex) {
                log.warn("Lỗi tạo Embedding bằng CustomGeminiEmbeddingModel (model={}): {}", modelName, ex.getMessage());
                throw ex;
            } catch (Exception ex) {
                log.warn("Lỗi tạo Embedding bằng CustomGeminiEmbeddingModel (model={}): {}", modelName, ex.getMessage());
                throw new RuntimeException("Không thể tạo Embedding vector: " + ex.getMessage(), ex);
            }
        }

        private float[] toNormalized768(List<Number> rawVec) {
            float[] vec = new float[TARGET_DIMENSIONS];
            double normSq = 0.0;
            int len = Math.min(rawVec.size(), TARGET_DIMENSIONS);
            for (int i = 0; i < len; i++) {
                float val = rawVec.get(i).floatValue();
                if (!Float.isFinite(val)) {
                    throw new IllegalStateException("Embedding vector chứa giá trị NaN/Infinity");
                }
                vec[i] = val;
                normSq += (double) val * (double) val;
            }

            double norm = Math.sqrt(normSq);
            if (norm < 1e-12) {
                throw new IllegalStateException("Embedding API trả về Zero-Vector (norm = 0), từ chối lưu để tránh lỗi NaN cosine distance");
            }

            // Chuẩn hóa L2 (unit vector)
            for (int i = 0; i < TARGET_DIMENSIONS; i++) {
                vec[i] = (float) (vec[i] / norm);
            }
            return vec;
        }
    }
}
