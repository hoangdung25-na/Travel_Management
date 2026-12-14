-- Scale optimization indexes for tour-service (search & outbox cleanup)
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS idx_tours_title_trgm
    ON tours USING gin (LOWER(title) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_tours_code_trgm
    ON tours USING gin (LOWER(code) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_destinations_name_trgm
    ON destinations USING gin (LOWER(name) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_tour_outbox_processed_at
    ON outbox_events (processed_at)
    WHERE status = 'PROCESSED';
