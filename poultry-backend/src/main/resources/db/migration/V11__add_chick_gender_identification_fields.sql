-- V11: Add Chick Gender Identification fields to chickens table

ALTER TABLE chickens ADD COLUMN IF NOT EXISTS gender_status VARCHAR(50) DEFAULT 'PENDING';
ALTER TABLE chickens ADD COLUMN IF NOT EXISTS gender_identified_date DATE;
ALTER TABLE chickens ADD COLUMN IF NOT EXISTS gender_identified_time TIMESTAMP;
ALTER TABLE chickens ADD COLUMN IF NOT EXISTS gender_identified_by VARCHAR(100);
