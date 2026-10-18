-- Migration V29: Add farm_id to ledger_transactions and sales_orders for multi-farm data isolation

ALTER TABLE ledger_transactions ADD COLUMN IF NOT EXISTS farm_id BIGINT;
CREATE INDEX IF NOT EXISTS idx_ledger_transactions_farm_id ON ledger_transactions(farm_id);

ALTER TABLE sales_orders ADD COLUMN IF NOT EXISTS farm_id BIGINT;
CREATE INDEX IF NOT EXISTS idx_sales_orders_farm_id ON sales_orders(farm_id);

-- Backfill sales_orders.farm_id from customers.farm_id
UPDATE sales_orders so
SET farm_id = (SELECT c.farm_id FROM customers c WHERE c.id = so.customer_id)
WHERE so.farm_id IS NULL;

-- Backfill ledger_transactions.farm_id from sales_orders.farm_id for SALE transactions
UPDATE ledger_transactions lt
SET farm_id = (SELECT so.farm_id FROM sales_orders so WHERE so.id = lt.reference_id)
WHERE lt.reference_type = 'SALE' AND lt.farm_id IS NULL;
