ALTER TABLE farm_lifecycle_settings ADD COLUMN IF NOT EXISTS feed_starter_grams INT NOT NULL DEFAULT 15;
ALTER TABLE farm_lifecycle_settings ADD COLUMN IF NOT EXISTS feed_grower_grams INT NOT NULL DEFAULT 65;
ALTER TABLE farm_lifecycle_settings ADD COLUMN IF NOT EXISTS feed_layer_grams INT NOT NULL DEFAULT 120;
ALTER TABLE farm_lifecycle_settings ADD COLUMN IF NOT EXISTS feed_breeder_grams INT NOT NULL DEFAULT 140;
ALTER TABLE farm_lifecycle_settings ADD COLUMN IF NOT EXISTS feed_rooster_grams INT NOT NULL DEFAULT 130;
