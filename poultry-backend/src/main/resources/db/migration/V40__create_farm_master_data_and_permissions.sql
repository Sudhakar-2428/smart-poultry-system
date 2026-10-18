-- Migration V40: Farm-specific Master Data, Manager Configuration Permissions, and Audit Logs

-- 1. Add manager configuration permissions to farm_members
ALTER TABLE farm_members ADD COLUMN IF NOT EXISTS can_manage_master_data BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE farm_members ADD COLUMN IF NOT EXISTS can_manage_lifecycle_settings BOOLEAN NOT NULL DEFAULT FALSE;

-- 2. Create farm_master_data table
CREATE TABLE IF NOT EXISTS farm_master_data (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    farm_id BIGINT NOT NULL,
    category VARCHAR(50) NOT NULL,
    parent_category VARCHAR(100),
    name VARCHAR(100) NOT NULL,
    code VARCHAR(50),
    description VARCHAR(500),
    unit VARCHAR(30),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    is_system BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    CONSTRAINT uk_farm_master_data_unique UNIQUE (farm_id, category, name)
);

CREATE INDEX IF NOT EXISTS idx_farm_master_data_farm_cat ON farm_master_data(farm_id, category, status);
CREATE INDEX IF NOT EXISTS idx_farm_master_data_farm_id ON farm_master_data(farm_id);

-- 3. Create configuration_audit_logs table
CREATE TABLE IF NOT EXISTS configuration_audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    farm_id BIGINT NOT NULL,
    actor_id BIGINT,
    actor_name VARCHAR(100),
    actor_role VARCHAR(50),
    permission_used VARCHAR(50),
    operation_type VARCHAR(50) NOT NULL,
    entity_type VARCHAR(50) NOT NULL,
    entity_name VARCHAR(150),
    category VARCHAR(50),
    previous_value TEXT,
    new_value TEXT,
    details TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_config_audit_farm_id ON configuration_audit_logs(farm_id, created_at DESC);
