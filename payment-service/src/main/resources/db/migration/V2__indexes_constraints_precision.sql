-- Precision upgrade and performance indexes for payment-service

ALTER TABLE payments ALTER COLUMN amount TYPE NUMERIC(18,2);
ALTER TABLE payment_transactions ALTER COLUMN amount TYPE NUMERIC(18,2);

CREATE UNIQUE INDEX IF NOT EXISTS idx_payments_booking_id
    ON payments (booking_id);

CREATE INDEX IF NOT EXISTS idx_payments_user_id
    ON payments (user_id);

CREATE UNIQUE INDEX IF NOT EXISTS idx_payment_txn_ref
    ON payment_transactions (txn_ref);

CREATE INDEX IF NOT EXISTS idx_payment_txn_payment_created
    ON payment_transactions (payment_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_outbox_pending
    ON outbox_events (created_at ASC)
    WHERE status = 'PENDING';
