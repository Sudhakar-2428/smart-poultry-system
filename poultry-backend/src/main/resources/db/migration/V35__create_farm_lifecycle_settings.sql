-- V35__create_farm_lifecycle_settings.sql
-- Creates the farm_lifecycle_settings table to serve as the single source of truth for the 10 lifecycle settings

CREATE TABLE IF NOT EXISTS farm_lifecycle_settings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    farm_id BIGINT NOT NULL UNIQUE,
    egg_incubation_days INT NOT NULL DEFAULT 21,
    hatching_auto_completion_days INT NOT NULL DEFAULT 25,
    chick_separation_days INT NOT NULL DEFAULT 35,
    gender_identification_days INT NOT NULL DEFAULT 35,
    pairing_to_egg_laying_days INT NOT NULL DEFAULT 3,
    natural_hatching_egg_threshold INT NOT NULL DEFAULT 8,
    brooder_days INT NOT NULL DEFAULT 10,
    chick_growth_days INT NOT NULL DEFAULT 120,
    adult_transition_days INT NOT NULL DEFAULT 120,
    minimum_pairing_age_days INT NOT NULL DEFAULT 180,
    updated_at TIMESTAMP NULL,
    updated_by VARCHAR(255) NULL,
    CONSTRAINT fk_lifecycle_farm FOREIGN KEY (farm_id) REFERENCES farms(id) ON DELETE CASCADE
);

-- Seed default lifecycle settings for any existing farms
INSERT INTO farm_lifecycle_settings (
    farm_id,
    egg_incubation_days,
    hatching_auto_completion_days,
    chick_separation_days,
    gender_identification_days,
    pairing_to_egg_laying_days,
    natural_hatching_egg_threshold,
    brooder_days,
    chick_growth_days,
    adult_transition_days,
    minimum_pairing_age_days,
    updated_at,
    updated_by
)
SELECT 
    f.id,
    21,
    25,
    35,
    35,
    3,
    8,
    10,
    120,
    120,
    180,
    NOW(),
    'SYSTEM'
FROM farms f
WHERE NOT EXISTS (
    SELECT 1 FROM farm_lifecycle_settings fls WHERE fls.farm_id = f.id
);
