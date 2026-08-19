-- V9: Add Natural Hatching Lifecycle fields to incubator_batches table

ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS hen_left_at TIMESTAMP;
ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS hen_left_date DATE;
ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS hen_left_recorded_by VARCHAR(100);
ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS completed_date DATE;
ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS completed_time TIMESTAMP;
ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS completion_reason VARCHAR(255);
ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS completed_by VARCHAR(100);
