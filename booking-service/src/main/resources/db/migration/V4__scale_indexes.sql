-- Scale optimization indexes for booking-service (guide manifest & outbox cleanup)
CREATE INDEX IF NOT EXISTS idx_bookings_schedule_status
    ON bookings (tour_schedule_id, status);

CREATE INDEX IF NOT EXISTS idx_booking_outbox_processed_at
    ON outbox_events (processed_at)
    WHERE status = 'PROCESSED';
