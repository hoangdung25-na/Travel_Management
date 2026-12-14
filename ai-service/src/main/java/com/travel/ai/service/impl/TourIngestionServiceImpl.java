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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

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

    @Autowired(required = false)
    private TransactionTemplate transactionTemplate;

    private void runInTx(Runnable action) {
        if (transactionTemplate != null) {
            transactionTemplate.executeWithoutResult(status -> action.run());
        } else {
            action.run();
        }
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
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

        // 1. Phân đoạn văn bản và gọi Gemini Batch Embedding BÊN NGOÀI DB Transaction (tránh giữ HikariCP connection tới 30s)
        List<TourEmbeddingEntity> chunks = textChunkerHelper.createChunks(event);
        if (chunks.isEmpty()) {
            runInTx(() -> tourEmbeddingRepository.deleteByTourId(event.getTourId()));
            evictCacheSafely();
            return;
        }

        List<float[]> batchVectors = null;
        try {
            List<String> contents = chunks.stream().map(TourEmbeddingEntity::getContent).toList();
            batchVectors = embeddingModel.embed(contents);
        } catch (Exception e) {
            log.warn("Không thể gọi Batch Embedding API cho Tour {}: {}. Lưu văn bản chunk với embedding=NULL để SQL Fallback hoạt động.",
                    event.getTourId(), e.getMessage());
        }

        // 2. Xóa chunks cũ + ghi chunks & vector mới trong 1 DB Transaction ngắn gọn
        final List<float[]> vectorsToSave = batchVectors;
        runInTx(() -> {
            tourEmbeddingRepository.deleteByTourId(event.getTourId());
            List<TourEmbeddingEntity> savedEntities = tourEmbeddingRepository.saveAllAndFlush(chunks);

            if (vectorsToSave != null && !vectorsToSave.isEmpty()) {
                List<Object[]> batchArgs = new java.util.ArrayList<>(savedEntities.size());
                for (int i = 0; i < savedEntities.size() && i < vectorsToSave.size(); i++) {
                    float[] vector = vectorsToSave.get(i);
                    if (vector != null) {
                        batchArgs.add(new Object[]{Arrays.toString(vector), savedEntities.get(i).getId()});
                    }
                }
                if (!batchArgs.isEmpty()) {
                    try {
                        jdbcTemplate.batchUpdate(
                                "UPDATE tour_embeddings SET embedding = ?::vector WHERE id = ?",
                                batchArgs
                        );
                    } catch (Exception ex) {
                        log.warn("Cảnh báo khi batch ghi Vector vào pgvector: {}", ex.getMessage());
                    }
                }
            }
        });

        // 3. Vô hiệu hóa Semantic Cache O(1) sau khi DB commit
        evictCacheSafely();
        log.info("Hoàn tất PIPELINE 1: Indexing RAG ({} chunks) thành công cho Tour ID: {}", chunks.size(), event.getTourId());
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void deleteTourEmbeddings(UUID tourId) {
        if (tourId == null) {
            return;
        }
        runInTx(() -> tourEmbeddingRepository.deleteByTourId(tourId));
        evictCacheSafely();
        log.info("Đã xóa toàn bộ Vector Chunks và tăng version Semantic Cache cho Tour ID: {}", tourId);
    }

    private void evictCacheSafely() {
        if (semanticCacheService != null) {
            semanticCacheService.evictAll();
        }
    }
}
