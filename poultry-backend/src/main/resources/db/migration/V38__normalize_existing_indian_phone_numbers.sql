-- Migration V38: Normalize existing Indian phone numbers with +91 prefixes across farms and invitations
-- Safe updates only where length after stripping '+91 ' or '+91' is exactly 10 digits

UPDATE farms
SET phone = TRIM(REPLACE(REPLACE(phone, '+91 ', ''), '+91', '')),
    updated_at = CURRENT_TIMESTAMP
WHERE phone IS NOT NULL
  AND (phone LIKE '+91 %' OR phone LIKE '+91%')
  AND LENGTH(TRIM(REPLACE(REPLACE(phone, '+91 ', ''), '+91', ''))) = 10;

UPDATE worker_invitations
SET phone_number = TRIM(REPLACE(REPLACE(phone_number, '+91 ', ''), '+91', '')),
    updated_at = CURRENT_TIMESTAMP
WHERE phone_number IS NOT NULL
  AND (phone_number LIKE '+91 %' OR phone_number LIKE '+91%')
  AND LENGTH(TRIM(REPLACE(REPLACE(phone_number, '+91 ', ''), '+91', ''))) = 10;

UPDATE customers
SET phone_number = TRIM(REPLACE(REPLACE(phone_number, '+91 ', ''), '+91', '')),
    updated_at = CURRENT_TIMESTAMP
WHERE phone_number IS NOT NULL
  AND (phone_number LIKE '+91 %' OR phone_number LIKE '+91%')
  AND LENGTH(TRIM(REPLACE(REPLACE(phone_number, '+91 ', ''), '+91', ''))) = 10;

UPDATE feed_suppliers
SET phone_number = TRIM(REPLACE(REPLACE(phone_number, '+91 ', ''), '+91', '')),
    updated_at = CURRENT_TIMESTAMP
WHERE phone_number IS NOT NULL
  AND (phone_number LIKE '+91 %' OR phone_number LIKE '+91%')
  AND LENGTH(TRIM(REPLACE(REPLACE(phone_number, '+91 ', ''), '+91', ''))) = 10;
