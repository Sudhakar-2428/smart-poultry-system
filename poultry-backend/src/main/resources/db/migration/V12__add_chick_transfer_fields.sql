-- V12: Add Chick Transfer and Foster Hen fields to chickens table

ALTER TABLE chickens ADD COLUMN IF NOT EXISTS current_foster_hen_id BIGINT;
ALTER TABLE chickens ADD COLUMN IF NOT EXISTS transfer_date DATE;
ALTER TABLE chickens ADD COLUMN IF NOT EXISTS transfer_time TIMESTAMP;
ALTER TABLE chickens ADD COLUMN IF NOT EXISTS transferred_by VARCHAR(100);
ALTER TABLE chickens ADD COLUMN IF NOT EXISTS transfer_reason TEXT;
