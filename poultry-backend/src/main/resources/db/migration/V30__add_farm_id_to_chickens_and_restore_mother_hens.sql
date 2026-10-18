-- Migration V30: Add farm_id to chickens table, scope inventory to farm, and restore mother hens
ALTER TABLE chickens ADD COLUMN IF NOT EXISTS farm_id BIGINT;
CREATE INDEX IF NOT EXISTS idx_chickens_farm_id ON chickens(farm_id);

-- Backfill all current chickens to default farm 1
UPDATE chickens SET farm_id = 1 WHERE farm_id IS NULL;

-- Restore mother hens that have active unseparated chicks with them back to ACTIVE status
UPDATE chickens
SET status = 'ACTIVE',
    sale_eligibility = 'APPROVAL_REQUIRED',
    sale_eligibility_reason = 'Active Brood: Mother hen has dependent unseparated chicks'
WHERE id IN (1, 4, 6);

-- Set active unseparated chicks to APPROVAL_REQUIRED
UPDATE chickens
SET sale_eligibility = 'APPROVAL_REQUIRED',
    sale_eligibility_reason = 'Active Brood: Chick is currently with mother hen'
WHERE category = 'CHICK' 
  AND status = 'ACTIVE' 
  AND (chick_status IS NULL OR chick_status = 'WITH_MOTHER' OR chick_status = 'WITH_FOSTER_HEN')
  AND (separation_date IS NULL);

-- Set active layer hen in egg collection to APPROVAL_REQUIRED
UPDATE chickens
SET sale_eligibility = 'APPROVAL_REQUIRED',
    sale_eligibility_reason = 'Active Egg Laying: Hen is in active egg collection lifecycle'
WHERE id = 3 AND lifecycle_stage = 'EGG_COLLECTION';

-- Add additional columns to sale_approval_requests if not existing
ALTER TABLE sale_approval_requests ADD COLUMN IF NOT EXISTS item_id BIGINT;
ALTER TABLE sale_approval_requests ADD COLUMN IF NOT EXISTS item_code VARCHAR(50);
ALTER TABLE sale_approval_requests ADD COLUMN IF NOT EXISTS mother_hen_id BIGINT;
ALTER TABLE sale_approval_requests ADD COLUMN IF NOT EXISTS mother_hen_code VARCHAR(50);
ALTER TABLE sale_approval_requests ADD COLUMN IF NOT EXISTS requester_role VARCHAR(50);
ALTER TABLE sale_approval_requests ADD COLUMN IF NOT EXISTS requested_by_email VARCHAR(100);
