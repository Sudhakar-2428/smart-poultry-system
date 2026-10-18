-- V27: Convert sales_orders and sales_order_items enum columns to VARCHAR(50) to support DAMAGED_EGG and CHICK
ALTER TABLE sales_orders ALTER COLUMN sale_type VARCHAR(50);
ALTER TABLE sales_orders ALTER COLUMN payment_method VARCHAR(50);
ALTER TABLE sales_orders ALTER COLUMN payment_status VARCHAR(50);
ALTER TABLE sales_orders ALTER COLUMN status VARCHAR(50);

ALTER TABLE sales_order_items ALTER COLUMN item_type VARCHAR(50);
