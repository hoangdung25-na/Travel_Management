-- Precision upgrade and performance indexes for tour-service

ALTER TABLE tour_schedules ALTER COLUMN price_adult TYPE NUMERIC(18,2);
ALTER TABLE tour_schedules ALTER COLUMN price_child TYPE NUMERIC(18,2);

CREATE INDEX IF NOT EXISTS idx_tours_departure_location
    ON tours (departure_location);

CREATE INDEX IF NOT EXISTS idx_tours_status_created
    ON tours (status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_tour_schedules_tour_departure
    ON tour_schedules (tour_id, departure_time);

CREATE INDEX IF NOT EXISTS idx_itineraries_tour_id
    ON itineraries (tour_id, day_number);

CREATE INDEX IF NOT EXISTS idx_tour_images_tour_id
    ON tour_images (tour_id, display_order);

CREATE INDEX IF NOT EXISTS idx_seat_reservations_schedule_id
    ON seat_reservations (schedule_id);

CREATE INDEX IF NOT EXISTS idx_outbox_pending
    ON outbox_events (created_at ASC)
    WHERE status = 'PENDING';
