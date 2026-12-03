ALTER TABLE tour_schedules
    ADD COLUMN IF NOT EXISTS assigned_guide_id UUID;

CREATE INDEX IF NOT EXISTS idx_tour_schedules_assigned_guide
    ON tour_schedules (assigned_guide_id);
