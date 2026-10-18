-- Migration V31: Unify farm ownership for Sudhakar, clean test chickens, and ensure accurate active registry

-- 1. Ensure Sudhakar's farm name is consistent with UI
UPDATE farms SET name = 'Sudhakar''s Farm' WHERE id = 1;

-- 2. Link sudhakar@gmail.com (user_id = 5) and sudhakarff96@gmail.com (user_id = 2) to farm 1 as PRIMARY_OWNER
UPDATE farm_members
SET farm_id = 1, role = 'PRIMARY_OWNER', status = 'APPROVED', updated_at = CURRENT_TIMESTAMP
WHERE user_id = 5;

-- If no existing membership for user 5 on farm 1, insert it
INSERT INTO farm_members (farm_id, user_id, role, status, created_at, updated_at)
SELECT 1, 5, 'PRIMARY_OWNER', 'APPROVED', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (
    SELECT 1 FROM farm_members WHERE farm_id = 1 AND user_id = 5
);

-- Ensure user 2 (Sudhakar alternative email) also has approved access to farm 1
UPDATE farm_members
SET farm_id = 1, role = 'PRIMARY_OWNER', status = 'APPROVED', updated_at = CURRENT_TIMESTAMP
WHERE user_id = 2;

INSERT INTO farm_members (farm_id, user_id, role, status, created_at, updated_at)
SELECT 1, 2, 'PRIMARY_OWNER', 'APPROVED', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (
    SELECT 1 FROM farm_members WHERE farm_id = 1 AND user_id = 2
);

-- 3. Clean up test chicks and test chickens (id >= 7)
-- Disconnect foreign keys from sales order items
UPDATE sales_order_items SET chicken_id = NULL WHERE chicken_id >= 7;

-- Remove timeline events for test chickens
DELETE FROM chicken_timeline_events WHERE chicken_id >= 7;

-- Remove any growth records for test chickens
DELETE FROM chick_growth_records WHERE chicken_id >= 7;

-- Remove test chickens
DELETE FROM chickens WHERE id >= 7;

-- 4. Restore original registered hens and purchased chickens to ACTIVE & AVAILABLE_FOR_SALE
-- CHK-000001: Country Chicken Hen (Purchased)
-- CHK-000002: Cobb Rooster (Farm Born)
-- CHK-000003: Leghorn Layer Hen (Farm Born)
-- CHK-000004: Ross Broiler Hen (Farm Born)
-- CHK-000006: Layer Hen (Purchased)
UPDATE chickens
SET status = 'ACTIVE',
    sale_eligibility = 'AVAILABLE_FOR_SALE',
    sale_eligibility_reason = NULL,
    farm_id = 1
WHERE id IN (1, 2, 3, 4, 6);

-- 5. Set CHK-000005 as SOLD so rooster count is 1 and adult stock is exactly 5
UPDATE chickens
SET status = 'SOLD',
    sale_eligibility = 'SOLD',
    sale_eligibility_reason = 'Sold previously',
    farm_id = 1
WHERE id = 5;
