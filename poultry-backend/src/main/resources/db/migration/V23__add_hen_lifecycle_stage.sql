-- Migration V23: Add lifecycle_stage column to chickens table
ALTER TABLE chickens ADD COLUMN IF NOT EXISTS lifecycle_stage VARCHAR(50) NULL DEFAULT 'AVAILABLE_FOR_PAIRING';
