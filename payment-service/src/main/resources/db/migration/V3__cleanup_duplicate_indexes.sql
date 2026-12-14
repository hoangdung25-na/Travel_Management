-- Cleanup redundant unique indexes (already backed by UNIQUE constraints from V1) & add outbox cleanup index
DROP INDEX IF EXISTS idx_payments_booking_id;
DROP INDEX IF EXISTS idx_payment_txn_ref;

CREATE INDEX IF NOT EXISTS idx_payment_outbox_processed_at
    ON outbox_events (processed_at)
    WHERE status = 'PROCESSED';
