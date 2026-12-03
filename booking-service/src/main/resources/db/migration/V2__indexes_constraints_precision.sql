-- Precision upgrade and performance indexes for booking-service

ALTER TABLE bookings ALTER COLUMN total_amount TYPE NUMERIC(18,2);
ALTER TABLE booking_passengers ALTER COLUMN price TYPE NUMERIC(18,2);

CREATE INDEX IF NOT EXISTS idx_outbox_pending
    ON outbox_events (created_at ASC)
    WHERE status = 'PENDING';

CREATE INDEX IF NOT EXISTS idx_bookings_user_created
    ON bookings (user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_bookings_status_expires
    ON bookings (status, expires_at);

CREATE INDEX IF NOT EXISTS idx_booking_passengers_booking_id
    ON booking_passengers (booking_id);

CREATE INDEX IF NOT EXISTS idx_bsh_booking_changed_at
    ON booking_status_history (booking_id, changed_at);
