-- Baseline schema for ai-service (pgvector + tour_embeddings)

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS tour_embeddings (
    id UUID PRIMARY KEY,
    tour_id UUID,
    chunk_type VARCHAR(50),
    content TEXT NOT NULL,
    metadata JSONB,
    embedding vector(768),
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE tour_embeddings ADD COLUMN IF NOT EXISTS embedding vector(768);
