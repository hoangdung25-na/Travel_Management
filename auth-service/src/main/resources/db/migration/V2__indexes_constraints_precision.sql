-- Indexes and constraints for auth-service

CREATE UNIQUE INDEX IF NOT EXISTS uq_users_email_lower
    ON users (LOWER(email));

CREATE INDEX IF NOT EXISTS idx_users_status_created
    ON users (status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_saved_passengers_user_id
    ON saved_passengers (user_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_saved_passengers_user_idcard
    ON saved_passengers (user_id, UPPER(id_card_number))
    WHERE id_card_number IS NOT NULL AND TRIM(id_card_number) <> '';

-- Clean any orphaned saved_passengers before enforcing FK ON DELETE CASCADE
DELETE FROM saved_passengers sp
WHERE NOT EXISTS (SELECT 1 FROM users u WHERE u.id = sp.user_id);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_saved_passengers_user'
    ) THEN
        ALTER TABLE saved_passengers
            ADD CONSTRAINT fk_saved_passengers_user
            FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;
    END IF;
END $$;
