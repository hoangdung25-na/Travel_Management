-- Indexes for ai-service vector search and metadata filtering

CREATE INDEX IF NOT EXISTS idx_tour_embeddings_tour_id
    ON tour_embeddings (tour_id);

CREATE INDEX IF NOT EXISTS idx_tour_embeddings_chunk_type
    ON tour_embeddings (chunk_type);

CREATE INDEX IF NOT EXISTS idx_tour_embeddings_hnsw
    ON tour_embeddings USING hnsw (embedding vector_cosine_ops);
