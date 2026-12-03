ALTER TABLE booking_passengers
    ADD COLUMN IF NOT EXISTS checked_in BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_bookings_schedule_status
    ON bookings (tour_schedule_id, status);
