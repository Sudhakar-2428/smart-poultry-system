-- Migration V26: Correct chicken sales inventory status consistency
-- Ensure birds sold in confirmed/completed sales orders have status = 'SOLD' and sale_eligibility = 'SOLD'
UPDATE chickens
SET status = 'SOLD',
    sale_eligibility = 'SOLD'
WHERE id IN (
    SELECT DISTINCT item.chicken_id
    FROM sales_order_items item
    JOIN sales_orders so ON item.sales_order_id = so.id
    WHERE item.chicken_id IS NOT NULL
      AND so.status IN ('CONFIRMED', 'COMPLETED')
);

-- Ensure birds not sold, not dead, not in sales orders are ACTIVE
UPDATE chickens
SET status = 'ACTIVE'
WHERE status = 'SOLD'
  AND death_date IS NULL
  AND id NOT IN (
    SELECT DISTINCT item.chicken_id
    FROM sales_order_items item
    JOIN sales_orders so ON item.sales_order_id = so.id
    WHERE item.chicken_id IS NOT NULL
      AND so.status IN ('CONFIRMED', 'COMPLETED')
);
