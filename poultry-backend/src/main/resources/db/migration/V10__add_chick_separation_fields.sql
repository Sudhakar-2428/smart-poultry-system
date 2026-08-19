-- V10: Add Chick Separation fields to chickens table

ALTER TABLE chickens ADD COLUMN IF NOT EXISTS chick_status VARCHAR(50) DEFAULT 'WITH_MOTHER';
ALTER TABLE chickens ADD COLUMN IF NOT EXISTS separation_date DATE;
ALTER TABLE chickens ADD COLUMN IF NOT EXISTS separation_time TIMESTAMP;
ALTER TABLE chickens ADD COLUMN IF NOT EXISTS separated_by VARCHAR(100);
