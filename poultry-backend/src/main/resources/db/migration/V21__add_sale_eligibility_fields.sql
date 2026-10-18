-- Migration to add sale eligibility fields to inventory tables

ALTER TABLE chickens ADD COLUMN sale_eligibility VARCHAR(50) DEFAULT 'AVAILABLE_FOR_SALE';
ALTER TABLE chickens ADD COLUMN sale_eligibility_reason TEXT;

ALTER TABLE egg_batches ADD COLUMN sale_eligibility VARCHAR(50) DEFAULT 'AVAILABLE_FOR_SALE';
ALTER TABLE egg_batches ADD COLUMN sale_eligibility_reason TEXT;

ALTER TABLE chick_growth_records ADD COLUMN sale_eligibility VARCHAR(50) DEFAULT 'AVAILABLE_FOR_SALE';
ALTER TABLE chick_growth_records ADD COLUMN sale_eligibility_reason TEXT;

