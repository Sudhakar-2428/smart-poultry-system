-- V18: Convert ENUM columns to VARCHAR(50) to support all enum values across modules without database-level constraint restrictions

ALTER TABLE egg_batches ALTER COLUMN status VARCHAR(50);
ALTER TABLE egg_batches ALTER COLUMN purpose VARCHAR(50);

ALTER TABLE breeding_pairs ALTER COLUMN status VARCHAR(50);
ALTER TABLE breeding_pairs ALTER COLUMN breeding_purpose VARCHAR(50);
ALTER TABLE breeding_pairs ALTER COLUMN pairing_type VARCHAR(50);

ALTER TABLE egg_collections ALTER COLUMN status VARCHAR(50);
ALTER TABLE incubator_batches ALTER COLUMN status VARCHAR(50);

ALTER TABLE chickens ALTER COLUMN status VARCHAR(50);
ALTER TABLE chickens ALTER COLUMN category VARCHAR(50);
ALTER TABLE chickens ALTER COLUMN gender VARCHAR(50);
ALTER TABLE chickens ALTER COLUMN gender_status VARCHAR(50);
ALTER TABLE chickens ALTER COLUMN chick_status VARCHAR(50);
