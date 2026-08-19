-- V14: Add Natural Hatching Selection snapshot fields to incubator_batches table

ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS total_eggs_collected INT;
ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS damaged_eggs INT;
ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS not_damaged_eggs INT;
ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS eligible_eggs INT;
ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS eggs_kept_for_hatching INT;
ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS remaining_eggs INT;
ALTER TABLE incubator_batches ADD COLUMN IF NOT EXISTS started_by VARCHAR(100);
