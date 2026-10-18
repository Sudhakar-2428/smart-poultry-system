-- Migration to add farm_id and area_or_village fields to customers table
ALTER TABLE customers ADD COLUMN IF NOT EXISTS farm_id BIGINT;
ALTER TABLE customers ADD COLUMN IF NOT EXISTS area_or_village VARCHAR(100);

-- Create index for faster customer lookup by farm and phone
CREATE INDEX IF NOT EXISTS idx_customers_farm_phone ON customers(farm_id, phone_number);
