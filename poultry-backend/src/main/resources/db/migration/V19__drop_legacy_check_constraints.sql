-- V19: Drop legacy check constraints from enum columns and convert notifications table columns to VARCHAR(50)
ALTER TABLE egg_batches DROP CONSTRAINT IF EXISTS CONSTRAINT_281;
ALTER TABLE egg_batches DROP CONSTRAINT IF EXISTS CONSTRAINT_28;
ALTER TABLE egg_batches DROP CONSTRAINT IF EXISTS CONSTRAINT_280;
ALTER TABLE egg_batches DROP CONSTRAINT IF EXISTS CONSTRAINT_282;

ALTER TABLE notifications ALTER COLUMN type VARCHAR(50);
ALTER TABLE notifications ALTER COLUMN notification_type VARCHAR(50);
ALTER TABLE notifications ALTER COLUMN source_module VARCHAR(50);
ALTER TABLE notifications ALTER COLUMN recipient_role VARCHAR(50);
ALTER TABLE notifications ALTER COLUMN severity VARCHAR(50);
