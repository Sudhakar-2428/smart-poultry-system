-- Migration V24: Revert premature automatic separation of chicks before Day 35
-- Restores affected chicks to WITH_MOTHER and resets separation audit fields
UPDATE chickens
SET chick_status = 'WITH_MOTHER',
    separation_date = NULL,
    separation_time = NULL,
    separated_by = NULL
WHERE category = 'CHICK'
  AND date_of_birth IS NOT NULL
  AND (
    (separation_date IS NOT NULL AND TIMESTAMPDIFF(DAY, date_of_birth, separation_date) < 35)
    OR (chick_status = 'SEPARATED' AND (separation_date IS NULL OR TIMESTAMPDIFF(DAY, date_of_birth, separation_date) < 35))
  );

-- Ensure mother hens who have unseparated chicks are restored to CHICK_GROWTH lifecycle stage
UPDATE chickens
SET lifecycle_stage = 'CHICK_GROWTH',
    status = 'ACTIVE'
WHERE id IN (
    SELECT DISTINCT mother_id
    FROM chickens
    WHERE category = 'CHICK'
      AND mother_id IS NOT NULL
      AND (chick_status = 'WITH_MOTHER' OR chick_status IS NULL)
      AND separation_date IS NULL
      AND status NOT IN ('DEAD', 'SOLD')
);
