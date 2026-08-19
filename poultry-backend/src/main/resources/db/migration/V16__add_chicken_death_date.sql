-- V16: Add death_date column to chickens table for accurate monthly mortality tracking
ALTER TABLE chickens ADD COLUMN IF NOT EXISTS death_date DATE;

-- Backfill death_date from updated_at for existing DEAD chickens if death_date is NULL
UPDATE chickens 
SET death_date = CAST(updated_at AS DATE) 
WHERE (status = 'DEAD' OR health_status = 'DECEASED') AND death_date IS NULL;
