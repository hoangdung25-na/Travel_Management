-- Baseline schema for payment-service (idempotent for existing databases)

CREATE TABLE IF NOT EXISTS payments (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL UNIQUE,
    user_id UUID,
    amount NUMERIC(18,2) NOT NULL,
    payment_method VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS payment_transactions (
    id UUID PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
    txn_ref VARCHAR(100) NOT NULL UNIQUE,
    transaction_type VARCHAR(20) DEFAULT 'PAYMENT',
    gateway_transaction_no VARCHAR(100),
    pay_date VARCHAR(30),
    reason VARCHAR(500),
    gateway_response_code VARCHAR(20),
    amount NUMERIC(18,2) NOT NULL,
    raw_response TEXT,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS outbox_events (
    id UUID PRIMARY KEY,
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id VARCHAR(100) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    retry_count INTEGER DEFAULT 0,
    next_attempt_at TIMESTAMPTZ,
    last_error VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL,
    processed_at TIMESTAMPTZ
);
