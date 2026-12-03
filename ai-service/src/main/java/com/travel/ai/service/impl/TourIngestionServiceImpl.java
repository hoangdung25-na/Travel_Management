package com.travel.ai.service.impl;

import com.travel.ai.dto.event.TourUpdatedEvent;
import com.travel.ai.entity.TourEmbeddingEntity;
import com.travel.ai.helper.TextChunkerHelper;
import com.travel.ai.repository.TourEmbeddingRepository;
import com.travel.ai.service.SemanticCacheService;
import com.travel.ai.service.TourIngestionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TourIngestionServiceImpl implements TourIngestionService {

    private final TourEmbeddingRepository tourEmbeddingRepository;
    private final TextChunkerHelper textChunkerHelper;
    private final EmbeddingModel embeddingModel;
    private final JdbcTemplate jdbcTemplate;

    @Autowired(required = false)
    private SemanticCacheService semanticCacheService;

    @Override
    @Transactional
    public void processTourUpdate(TourUpdatedEvent event) {
        if (event == null || event.getTourId() == null) {
            return;
        }

        // Nếu Tour không còn ở trạng thái PUBLISHED (vd: DRAFT, ARCHIVED) -> xóa khỏi Vector DB & cache
        if (event.getStatus() != null && !event.getStatus().isBlank()
                && !"PUBLISHED".equalsIgnoreCase(event.getStatus().trim())) {
            log.info("Tour ID {} có trạng thái '{}' != PUBLISHED -> xóa khỏi Vector DB.",
                    event.getTourId(), event.getStatus());
            deleteTourEmbeddings(event.getTourId());
            return;
        }

        log.info("Bắt đầu xử lý Indexing RAG cho Tour ID: {}, Title: {}", event.getTourId(), event.getTitle());

        // 1. Chống trôi dữ liệu (Drift Guardrail): Xóa tất cả Chunks cũ của Tour này trong CSDL
        tourEmbeddingRepository.deleteByTourId(event.getTourId());

        // 2. Phân đoạn văn bản (Text Chunking Strategy)
        List<TourEmbeddingEntity> chunks = textChunkerHelper.createChunks(event);
        if (chunks.isEmpty()) {
            evictCacheSafely();
            return;
        }

        // 3. Gọi Batch Embedding 1 lần duy nhất cho toàn bộ chunks của Tour (nếu lỗi/thiếu key -> lưu embedding = NULL cho SQL fallback)
        List<float[]> batchVectors = null;
        try {
            List<String> contents = chunks.stream().map(TourEmbeddingEntity::getContent).toList();
            batchVectors = embeddingModel.embed(contents);
        } catch (Exception e) {
            log.warn("Không thể gọi Batch Embedding API cho Tour {}: {}. Lưu văn bản chunk với embedding=NULL để SQL Fallback hoạt động.",
                    event.getTourId(), e.getMessage());
        }

        for (int i = 0; i < chunks.size(); i++) {
            TourEmbeddingEntity chunk = chunks.get(i);
            TourEmbeddingEntity savedEntity = tourEmbeddingRepository.save(chunk);
            tourEmbeddingRepository.flush();

            float[] vector = (batchVectors != null && i < batchVectors.size()) ? batchVectors.get(i) : null;
            if (vector != null) {
                try {
                    jdbcTemplate.update(
                            "UPDATE tour_embeddings SET embedding = ?::vector WHERE id = ?",
                            Arrays.toString(vector),
                            savedEntity.getId()
                    );
                } catch (Exception ex) {
                    log.warn("Cảnh báo khi ghi Vector vào pgvector: {}", ex.getMessage());
                }
            }
        }

        evictCacheSafely();
        log.info("Hoàn tất PIPELINE 1: Indexing RAG ({} chunks) thành công cho Tour ID: {}", chunks.size(), event.getTourId());
    }

    @Override
    @Transactional
    public void deleteTourEmbeddings(UUID tourId) {
        if (tourId == null) {
            return;
        }
        tourEmbeddingRepository.deleteByTourId(tourId);
        evictCacheSafely();
        log.info("Đã xóa toàn bộ Vector Chunks và evict Semantic Cache cho Tour ID: {}", tourId);
    }

    private void evictCacheSafely() {
        if (semanticCacheService != null) {
            semanticCacheService.evictAll();
        }
    }
}
