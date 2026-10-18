-- Flyway Migration V39: Create Farm Notification and Alert Settings Table

CREATE TABLE IF NOT EXISTS farm_notification_settings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    farm_id BIGINT NOT NULL UNIQUE,
    
    -- Alert Categories
    egg_collection_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    hatching_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    chick_growth_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    pairing_breeding_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    health_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    feed_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    worker_permission_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    sales_payment_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    finance_inventory_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    reports_analytics_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    system_security_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    
    -- Notification Channels
    in_app_channel_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    email_channel_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    sms_channel_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    
    -- Timing Configuration (Asia/Kolkata default)
    egg_collection_reminder_time VARCHAR(10) NOT NULL DEFAULT '08:00',
    egg_collection_second_reminder_time VARCHAR(10) NOT NULL DEFAULT '14:00',
    missed_collection_escalation_time VARCHAR(10) NOT NULL DEFAULT '18:00',
    eod_escalation_time VARCHAR(10) NOT NULL DEFAULT '19:00',
    
    -- Quiet Hours
    quiet_hours_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    quiet_hours_start VARCHAR(10) NOT NULL DEFAULT '22:00',
    quiet_hours_end VARCHAR(10) NOT NULL DEFAULT '06:00',
    timezone VARCHAR(50) NOT NULL DEFAULT 'Asia/Kolkata',
    
    -- Recipient Configuration
    notify_workers BOOLEAN NOT NULL DEFAULT TRUE,
    notify_managers BOOLEAN NOT NULL DEFAULT TRUE,
    notify_primary_owner BOOLEAN NOT NULL DEFAULT TRUE,
    
    -- Feed Alert Thresholds
    feed_low_threshold_kg INT NOT NULL DEFAULT 50,
    feed_critical_threshold_kg INT NOT NULL DEFAULT 20,
    
    -- Automation & Escalation
    auto_escalate_unread_hours INT NOT NULL DEFAULT 24,
    escalation_level VARCHAR(50) NOT NULL DEFAULT 'MANAGER_THEN_OWNER',
    
    -- Farm UI Presets Defaults
    theme VARCHAR(20) NOT NULL DEFAULT 'system',
    language VARCHAR(10) NOT NULL DEFAULT 'en',
    date_format VARCHAR(20) NOT NULL DEFAULT 'YYYY-MM-DD',
    time_format VARCHAR(10) NOT NULL DEFAULT '24h',
    
    updated_at TIMESTAMP NULL,
    updated_by VARCHAR(255) NULL
);

-- Add farm_id and idempotency_key to notifications table if missing
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS farm_id BIGINT DEFAULT 1;
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(150);
CREATE INDEX IF NOT EXISTS idx_notifications_idempotency ON notifications (idempotency_key);
CREATE INDEX IF NOT EXISTS idx_notifications_farm_id ON notifications (farm_id);

-- Initialize default settings for all existing farms
INSERT INTO farm_notification_settings (farm_id, updated_at, updated_by)
SELECT f.id, CURRENT_TIMESTAMP, 'SYSTEM'
FROM farms f
WHERE NOT EXISTS (
    SELECT 1 FROM farm_notification_settings s WHERE s.farm_id = f.id
);
