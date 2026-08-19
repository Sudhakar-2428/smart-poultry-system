-- Make expected_hatch_date in egg_batches nullable to support all egg batch types and automated pairing transitions
ALTER TABLE egg_batches ALTER COLUMN expected_hatch_date DROP NOT NULL;
