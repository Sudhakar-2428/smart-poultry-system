-- Safe cleanup for zero-egg placeholder batches created automatically before egg collection
-- Preserves all valid historical egg records, active brooding batches, and sales items
DELETE FROM egg_batches
WHERE (total_eggs IS NULL OR total_eggs = 0)
  AND id NOT IN (SELECT DISTINCT egg_batch_id FROM egg_items WHERE egg_batch_id IS NOT NULL)
  AND id NOT IN (SELECT DISTINCT egg_batch_id FROM incubator_batches WHERE egg_batch_id IS NOT NULL)
  AND id NOT IN (SELECT DISTINCT egg_batch_id FROM chickens WHERE egg_batch_id IS NOT NULL)
  AND id NOT IN (SELECT DISTINCT egg_batch_id FROM sales_order_items WHERE egg_batch_id IS NOT NULL);
