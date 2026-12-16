package com.travel.ai.service.impl;

import com.travel.ai.constant.AiLexiconConstants;
import com.travel.ai.constant.ChunkType;
import com.travel.ai.dto.AiQueryRequest;
import com.travel.ai.dto.RetrievedChunkDto;
import com.travel.ai.service.TourRetrievalService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class TourRetrievalServiceImpl implements TourRetrievalService {

    private static final double RECOMMENDATION_MIN_SIMILARITY = 0.55;
    private static final double CHAT_MIN_SIMILARITY = 0.55;
    private static final int HNSW_CANDIDATE_LIMIT = 20;

    private final EmbeddingModel embeddingModel;
    private final JdbcTemplate jdbcTemplate;

    private static final Pattern CLEAN_PATTERN = Pattern.compile(
            "[^a-zA-Z0-9àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ" +
                    "ÀÁẠẢÃÂẦẤẬẨẪĂẰẮẶẲẴÈÉẸẺẼÊỀẾỆỂỄÌÍỊỈĨÒÓỌỎÕÔỒỐỘỔỖƠỜỚỢỞỠÙÚỤỦŨƯỪỨỰỬỮỲÝỴỶỸĐ\\s]");

    @Override
    public List<RetrievedChunkDto> retrieveRelevantChunks(AiQueryRequest request) {
        log.info("Bắt đầu PIPELINE 2: Retrieval cho câu hỏi: '{}', destination: '{}', maxBudget: {}",
                request.getQueryText(), request.getDestination(), request.getMaxBudget());
        int limit = (request.getTopK() != null && request.getTopK() > 0) ? Math.min(request.getTopK(), 10) : 5;

        String targetDestination = extractTargetDestination(request);
        log.info("Trích xuất điểm đến mục tiêu: '{}'", targetDestination);

        try {
            // 1. Mã hóa Yêu cầu Người dùng (Query Embedding) -> Vector 768 chiều đã
            // L2-normalized
            float[] queryVector = embeddingModel.embed(request.getQueryText());
            String vectorStr = Arrays.toString(queryVector);

            Double maxBudgetVal = request.getMaxBudget() != null ? request.getMaxBudget().doubleValue() : null;
            boolean hasDest = targetDestination != null && !targetDestination.isBlank();
            String destFilter = hasDest ? "%" + escapeLike(targetDestination.trim().toLowerCase()) + "%" : "%";

            // Bọc ORDER BY embedding <=> ?::vector ASC LIMIT 20 vào CTE để PostgreSQL dùng
            // được HNSW index
            String sql = """
                    WITH vector_candidates AS (
                        SELECT id, tour_id, chunk_type, content, metadata,
                               (1 - (embedding <=> ?::vector)) AS similarity_score,
                               (embedding <=> ?::vector) AS cosine_distance
                        FROM tour_embeddings
                        WHERE embedding IS NOT NULL
                        ORDER BY embedding <=> ?::vector ASC
                        LIMIT ?
                    )
                    SELECT id, tour_id, chunk_type, content, metadata, similarity_score
                    FROM vector_candidates
                    WHERE chunk_type IN ('METADATA', 'ITINERARY_DAY')
                      AND similarity_score >= ?
                      AND (
                          ?::numeric IS NULL
                          OR (
                              metadata->'price' IS NOT NULL
                              AND jsonb_typeof(metadata->'price') IN ('number', 'string')
                              AND (metadata->>'price') ~ '^[0-9]+(\\.[0-9]+)?$'
                              AND (metadata->>'price')::numeric <= ?::numeric
                          )
                      )
                    ORDER BY
                      CASE
                        WHEN ? = TRUE AND (
                            LOWER(content) LIKE ? ESCAPE '\\'
                            OR LOWER(COALESCE(metadata->>'destination', '')) LIKE ? ESCAPE '\\'
                        ) THEN 0
                        ELSE 1
                      END,
                      cosine_distance ASC
                    LIMIT ?
                    """;

            Object[] params = new Object[] {
                    vectorStr, vectorStr, vectorStr, Math.max(HNSW_CANDIDATE_LIMIT, limit * 4),
                    RECOMMENDATION_MIN_SIMILARITY,
                    maxBudgetVal, maxBudgetVal,
                    hasDest, destFilter, destFilter,
                    limit
            };

            List<RetrievedChunkDto> results = jdbcTemplate.query(
                    sql,
                    (rs, rowNum) -> mapRowToDto(rs),
                    params);

            log.info("Tìm thấy {} Chunks ngữ cảnh phù hợp từ pgvector HNSW CTE (Hybrid Boost)", results.size());
            if (!results.isEmpty()) {
                return results;
            }
        } catch (Exception e) {
            log.warn(
                    "Không thể dùng pgvector (hoặc chưa cấu hình Embedding API): {}. Chuyển sang tìm kiếm SQL thông minh.",
                    e.getMessage());
        }

        // 2. TÌM KIẾM FALLBACK SQL THÔNG MINH THEO ĐIỂM ĐẾN / TỈNH THÀNH
        return executeSmartSqlFallback(request, targetDestination, limit);
    }

    private List<RetrievedChunkDto> executeSmartSqlFallback(AiQueryRequest request, String targetDestination,
            int limit) {
        Double maxBudgetVal = request.getMaxBudget() != null ? request.getMaxBudget().doubleValue() : null;
        Set<UUID> collectedTourIds = new HashSet<>();
        List<RetrievedChunkDto> results = new ArrayList<>();

        // TẦNG 1: Tìm theo địa danh / tỉnh thành mục tiêu
        if (targetDestination != null && !targetDestination.isBlank()) {
            String destPattern = "%" + escapeLike(targetDestination.trim().toLowerCase()) + "%";
            String tier1Sql = """
                    SELECT id, tour_id, chunk_type, content, metadata, 0.95 AS similarity_score
                    FROM tour_embeddings
                    WHERE chunk_type IN ('METADATA', 'ITINERARY_DAY')
                      AND (
                          LOWER(content) LIKE ? ESCAPE '\\'
                          OR LOWER(COALESCE(metadata->>'destination', '')) LIKE ? ESCAPE '\\'
                      )
                      AND (
                          ?::numeric IS NULL
                          OR (
                              metadata->'price' IS NOT NULL
                              AND jsonb_typeof(metadata->'price') IN ('number', 'string')
                              AND (metadata->>'price') ~ '^[0-9]+(\\.[0-9]+)?$'
                              AND (metadata->>'price')::numeric <= ?::numeric
                          )
                      )
                    ORDER BY CASE WHEN chunk_type = 'METADATA' THEN 0 ELSE 1 END, created_at DESC
                    LIMIT ?
                    """;

            List<RetrievedChunkDto> tier1Results = jdbcTemplate.query(
                    tier1Sql,
                    (rs, rowNum) -> mapRowToDto(rs),
                    destPattern, destPattern, maxBudgetVal, maxBudgetVal, limit);

            for (RetrievedChunkDto item : tier1Results) {
                if (item.getTourId() == null || collectedTourIds.add(item.getTourId())) {
                    results.add(item);
                }
            }
        }

        // TẦNG 2: Tách các từ khóa địa danh con
        if (results.size() < limit) {
            List<String> keywords = extractLocationKeywords(request.getQueryText());
            for (String kw : keywords) {
                if (results.size() >= limit)
                    break;
                String kwPattern = "%" + escapeLike(kw.toLowerCase()) + "%";
                String tier2Sql = """
                        SELECT id, tour_id, chunk_type, content, metadata, 0.90 AS similarity_score
                        FROM tour_embeddings
                        WHERE chunk_type IN ('METADATA', 'ITINERARY_DAY')
                          AND (
                              LOWER(content) LIKE ? ESCAPE '\\'
                              OR LOWER(COALESCE(metadata->>'destination', '')) LIKE ? ESCAPE '\\'
                          )
                          AND (
                              ?::numeric IS NULL
                              OR (
                                  metadata->'price' IS NOT NULL
                                  AND jsonb_typeof(metadata->'price') IN ('number', 'string')
                                  AND (metadata->>'price') ~ '^[0-9]+(\\.[0-9]+)?$'
                                  AND (metadata->>'price')::numeric <= ?::numeric
                              )
                          )
                        ORDER BY CASE WHEN chunk_type = 'METADATA' THEN 0 ELSE 1 END
                        LIMIT ?
                        """;

                List<RetrievedChunkDto> kwMatches = jdbcTemplate.query(
                        tier2Sql,
                        (rs, rowNum) -> mapRowToDto(rs),
                        kwPattern, kwPattern, maxBudgetVal, maxBudgetVal, limit - results.size());

                for (RetrievedChunkDto item : kwMatches) {
                    if (item.getTourId() == null || collectedTourIds.add(item.getTourId())) {
                        results.add(item);
                    }
                }
            }
        }

        // TẦNG 3: Nếu vẫn chưa có kết quả, lấy các Tour nổi bật phù hợp ngân sách
        if (results.isEmpty()) {
            String tier3Sql = """
                    SELECT id, tour_id, chunk_type, content, metadata, 0.80 AS similarity_score
                    FROM tour_embeddings
                    WHERE chunk_type = 'METADATA'
                      AND (
                          ?::numeric IS NULL
                          OR (
                              metadata->'price' IS NOT NULL
                              AND jsonb_typeof(metadata->'price') IN ('number', 'string')
                              AND (metadata->>'price') ~ '^[0-9]+(\\.[0-9]+)?$'
                              AND (metadata->>'price')::numeric <= ?::numeric
                          )
                      )
                    ORDER BY created_at DESC
                    LIMIT ?
                    """;

            results = jdbcTemplate.query(
                    tier3Sql,
                    (rs, rowNum) -> mapRowToDto(rs),
                    maxBudgetVal, maxBudgetVal, limit);
        }

        return results;
    }

    @Override
    public List<RetrievedChunkDto> retrieveKnowledgeChunks(String queryText, int limit) {
        if (queryText == null || queryText.isBlank()) {
            return Collections.emptyList();
        }
        int effectiveLimit = limit > 0 ? Math.min(limit, 10) : 4;

        // Ưu tiên kiểm tra khớp cụm từ địa danh / từ khóa chính xác trong SQL (bao phủ cả các tour chưa có vector embedding)
        List<RetrievedChunkDto> directSqlMatches = executeKnowledgeSqlFallback(queryText, effectiveLimit);
        List<RetrievedChunkDto> vectorResults = Collections.emptyList();

        try {
            float[] queryVector = embeddingModel.embed(queryText);
            String vectorStr = Arrays.toString(queryVector);

            String sql = """
                    WITH vector_candidates AS (
                        SELECT id, tour_id, chunk_type, content, metadata,
                               (1 - (embedding <=> ?::vector)) AS similarity_score,
                               (embedding <=> ?::vector) AS cosine_distance
                        FROM tour_embeddings
                        WHERE embedding IS NOT NULL
                        ORDER BY embedding <=> ?::vector ASC
                        LIMIT ?
                    )
                    SELECT id, tour_id, chunk_type, content, metadata, similarity_score
                    FROM vector_candidates
                    WHERE similarity_score >= ?
                    ORDER BY cosine_distance ASC
                    LIMIT ?
                    """;

            vectorResults = jdbcTemplate.query(
                    sql,
                    (rs, rowNum) -> mapRowToDto(rs),
                    vectorStr, vectorStr, vectorStr, HNSW_CANDIDATE_LIMIT,
                    CHAT_MIN_SIMILARITY, effectiveLimit);

            if (!vectorResults.isEmpty()) {
                double topScore = vectorResults.get(0).getSimilarityScore() != null
                        ? vectorResults.get(0).getSimilarityScore()
                        : 0.0;
                log.info("Tìm thấy {} chunks tri thức từ pgvector HNSW cho câu chat: '{}' (Top Similarity: {})",
                        vectorResults.size(), queryText, topScore);
            }
        } catch (Exception e) {
            log.warn("Không thể dùng pgvector cho câu chat: {}. Chuyển sang tìm kiếm Full-Text SQL.", e.getMessage());
        }

        // Hybrid Merge: ưu tiên các chunk khớp cụm từ chính xác trước, sau đó bổ sung từ pgvector (không trùng lặp)
        if (!directSqlMatches.isEmpty()) {
            Set<UUID> seenIds = new HashSet<>();
            List<RetrievedChunkDto> merged = new ArrayList<>();
            for (RetrievedChunkDto chunk : directSqlMatches) {
                if (chunk.getId() == null || seenIds.add(chunk.getId())) {
                    merged.add(chunk);
                }
            }
            for (RetrievedChunkDto chunk : vectorResults) {
                if (merged.size() >= effectiveLimit) {
                    break;
                }
                if (chunk.getId() == null || seenIds.add(chunk.getId())) {
                    merged.add(chunk);
                }
            }
            return merged;
        }

        return vectorResults;
    }

    @Override
    public List<RetrievedChunkDto> getFeaturedTourChunks(int limit) {
        int effectiveLimit = limit > 0 ? Math.min(limit, 10) : 4;
        String sql = """
                SELECT id, tour_id, chunk_type, content, metadata, 0.70 AS similarity_score
                FROM tour_embeddings
                WHERE chunk_type = 'METADATA'
                ORDER BY created_at DESC
                LIMIT ?
                """;
        return jdbcTemplate.query(sql, (rs, rowNum) -> mapRowToDto(rs), effectiveLimit);
    }

    private List<RetrievedChunkDto> executeKnowledgeSqlFallback(String queryText, int limit) {
        if (queryText == null || queryText.isBlank()) {
            return Collections.emptyList();
        }

        Set<UUID> collectedIds = new HashSet<>();
        List<RetrievedChunkDto> results = new ArrayList<>();

        // 1. Tìm kiếm cụm từ người dùng hỏi trực tiếp trong content hoặc metadata
        String fullPattern = "%" + escapeLike(queryText.trim().toLowerCase()) + "%";
        String exactSql = """
                SELECT id, tour_id, chunk_type, content, metadata, 0.95 AS similarity_score
                FROM tour_embeddings
                WHERE LOWER(content) LIKE ? ESCAPE '\\' OR LOWER(metadata::text) LIKE ? ESCAPE '\\'
                ORDER BY created_at DESC
                LIMIT ?
                """;

        List<RetrievedChunkDto> exactMatches = jdbcTemplate.query(
                exactSql,
                (rs, rowNum) -> mapRowToDto(rs),
                fullPattern, fullPattern, limit);
        for (RetrievedChunkDto m : exactMatches) {
            if (collectedIds.add(m.getId())) {
                results.add(m);
            }
        }

        // 2. Ưu tiên tìm theo cụm 2 từ liên tiếp (bigram) để khớp chính xác địa danh tiếng Việt (ví dụ: "đà lạt", "đà nẵng", "phú quốc")
        List<String> keywords = extractLocationKeywords(queryText);
        List<String> bigrams = buildBigrams(keywords);
        for (String phrase : bigrams) {
            if (results.size() >= limit)
                break;
            String phrasePattern = "%" + escapeLike(phrase.toLowerCase()) + "%";
            String phraseSql = """
                    SELECT id, tour_id, chunk_type, content, metadata, 0.92 AS similarity_score
                    FROM tour_embeddings
                    WHERE LOWER(content) LIKE ? ESCAPE '\\' OR LOWER(metadata::text) LIKE ? ESCAPE '\\'
                    ORDER BY CASE WHEN chunk_type = 'METADATA' THEN 0 ELSE 1 END, created_at DESC
                    LIMIT ?
                    """;

            List<RetrievedChunkDto> matches = jdbcTemplate.query(
                    phraseSql,
                    (rs, rowNum) -> mapRowToDto(rs),
                    phrasePattern, phrasePattern, limit - results.size());

            for (RetrievedChunkDto m : matches) {
                if (collectedIds.add(m.getId())) {
                    results.add(m);
                }
            }
        }

        // 3. Nếu chưa khớp cụm 2 từ, tìm theo từ đơn KHÔNG mơ hồ (bỏ qua các âm tiết địa danh mơ hồ như "đà", "hà", "phú")
        if (results.isEmpty()) {
            for (String kw : keywords) {
                if (results.size() >= limit)
                    break;
                if (AiLexiconConstants.isAmbiguousLocationSyllable(kw)) {
                    continue;
                }
                String kwPattern = "%" + escapeLike(kw.toLowerCase()) + "%";
                String kwSql = """
                        SELECT id, tour_id, chunk_type, content, metadata, 0.85 AS similarity_score
                        FROM tour_embeddings
                        WHERE LOWER(content) LIKE ? ESCAPE '\\' OR LOWER(metadata::text) LIKE ? ESCAPE '\\'
                        ORDER BY CASE WHEN chunk_type = 'METADATA' THEN 0 ELSE 1 END, created_at DESC
                        LIMIT ?
                        """;

                List<RetrievedChunkDto> matches = jdbcTemplate.query(
                        kwSql,
                        (rs, rowNum) -> mapRowToDto(rs),
                        kwPattern, kwPattern, limit - results.size());

                for (RetrievedChunkDto m : matches) {
                    if (collectedIds.add(m.getId())) {
                        results.add(m);
                    }
                }
            }
        }

        return results;
    }

    private List<String> buildBigrams(List<String> keywords) {
        if (keywords == null || keywords.size() < 2) {
            return Collections.emptyList();
        }
        List<String> bigrams = new ArrayList<>();
        for (int i = 0; i < keywords.size() - 1; i++) {
            bigrams.add(keywords.get(i) + " " + keywords.get(i + 1));
        }
        return bigrams;
    }

    private String extractTargetDestination(AiQueryRequest request) {
        if (request.getDestination() != null && !request.getDestination().isBlank()) {
            return request.getDestination().trim();
        }

        String text = request.getQueryText();
        if (text == null || text.isBlank()) {
            return null;
        }

        String cleaned = text.trim();
        String lower = cleaned.toLowerCase();

        String[] prefixes = { "tìm tour đi", "tìm tour", "tour du lịch", "tour đi", "tour", "du lịch đi", "du lịch" };
        for (String p : prefixes) {
            if (lower.startsWith(p)) {
                cleaned = cleaned.substring(p.length()).trim();
                break;
            }
        }

        cleaned = cleaned.replaceAll("(?i)\\b(\\d+\\s*(ngày|đêm|n\\d+đ)|giá\\s*rẻ|trọn\\s*gói|tiết\\s*kiệm)\\b.*", "")
                .trim();
        cleaned = CLEAN_PATTERN.matcher(cleaned).replaceAll("").trim();
        return cleaned.length() >= 2 ? cleaned : null;
    }

    private List<String> extractLocationKeywords(String text) {
        if (text == null || text.isBlank()) {
            return Collections.emptyList();
        }

        String cleaned = CLEAN_PATTERN.matcher(text).replaceAll(" ");
        String[] words = cleaned.trim().split("\\s+");

        List<String> keywords = new ArrayList<>();
        for (String word : words) {
            String w = word.trim().toLowerCase();
            if (w.length() >= 2 && !AiLexiconConstants.isStopWord(w)) {
                keywords.add(word.trim());
            }
        }
        return keywords;
    }

    /**
     * Escape ký tự wildcard %, _ và \ để tránh LIKE pattern injection
     */
    static String escapeLike(String raw) {
        if (raw == null) {
            return "";
        }
        return raw
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private RetrievedChunkDto mapRowToDto(java.sql.ResultSet rs) throws java.sql.SQLException {
        String idStr = rs.getString("id");
        String tourIdStr = rs.getString("tour_id");
        String chunkTypeStr = rs.getString("chunk_type");

        UUID id = (idStr != null && !idStr.isBlank()) ? UUID.fromString(idStr) : null;
        UUID tourId = (tourIdStr != null && !tourIdStr.isBlank()) ? UUID.fromString(tourIdStr) : null;
        ChunkType chunkType = (chunkTypeStr != null && !chunkTypeStr.isBlank())
                ? ChunkType.valueOf(chunkTypeStr)
                : ChunkType.METADATA;

        return RetrievedChunkDto.builder()
                .id(id)
                .tourId(tourId)
                .chunkType(chunkType)
                .content(rs.getString("content"))
                .metadata(rs.getString("metadata"))
                .similarityScore(rs.getDouble("similarity_score"))
                .build();
    }
}
