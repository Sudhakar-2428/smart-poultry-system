-- V28: Convert chickens breed column to VARCHAR(50) to support all breeds without database-level constraint restrictions
ALTER TABLE chickens ALTER COLUMN breed VARCHAR(50);
