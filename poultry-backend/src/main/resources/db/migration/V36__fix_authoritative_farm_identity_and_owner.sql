-- Migration V36: Fix authoritative farm identity, primary owner, and clean demo values for Farm 1

-- 1. Set authoritative human-readable Farm Unique ID and sync with authoritative owner phone/email
UPDATE farms
SET farm_unique_id = 'FARM-55538',
    phone = (SELECT phone_number FROM users WHERE id = 5),
    email = (SELECT email FROM users WHERE id = 5),
    updated_at = CURRENT_TIMESTAMP
WHERE id = 1;

-- 2. Remove legacy localdev user (user_id = 1) from Farm 1 membership
DELETE FROM farm_members
WHERE farm_id = 1 AND user_id = 1;

-- 3. Ensure authoritative owners (user_id = 5 and user_id = 2) are APPROVED PRIMARY_OWNER on Farm 1
UPDATE farm_members
SET role = 'PRIMARY_OWNER', status = 'APPROVED', updated_at = CURRENT_TIMESTAMP
WHERE farm_id = 1 AND user_id IN (2, 5);
