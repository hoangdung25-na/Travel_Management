-- Baseline schema for booking-service (idempotent for existing databases)

CREATE TABLE IF NOT EXISTS bookings (
    id UUID PRIMARY KEY,
    booking_code VARCHAR(30) NOT NULL UNIQUE,
    user_id UUID NOT NULL,
    tour_schedule_id UUID NOT NULL,
    tour_id UUID,
    tour_code VARCHAR(50),
    tour_title VARCHAR(255),
    departure_location VARCHAR(100),
    transportation VARCHAR(150),
    departure_time TIMESTAMPTZ,
    arrival_time TIMESTAMPTZ,
    hotel_name VARCHAR(255),
    hotel_star_rating INTEGER,
    pickup_location VARCHAR(500),
    dropoff_location VARCHAR(500),
    contact_name VARCHAR(100),
    contact_phone VARCHAR(20),
    contact_email VARCHAR(150),
    contact_gender VARCHAR(10),
    note VARCHAR(500),
    total_amount NUMERIC(18,2) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    version INTEGER,
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS booking_passengers (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL REFERENCES bookings(id) ON DELETE CASCADE,
    full_name VARCHAR(100) NOT NULL,
    date_of_birth DATE,
    passenger_type VARCHAR(20) NOT NULL,
    id_card_number VARCHAR(30),
    gender VARCHAR(10),
    nationality VARCHAR(80),
    price NUMERIC(18,2)
);

CREATE TABLE IF NOT EXISTS booking_status_history (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL,
    from_status VARCHAR(30),
    to_status VARCHAR(30) NOT NULL,
    changed_by_user_id UUID,
    changed_by_role VARCHAR(30) NOT NULL,
    reason VARCHAR(500),
    changed_at TIMESTAMPTZ NOT NULL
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
