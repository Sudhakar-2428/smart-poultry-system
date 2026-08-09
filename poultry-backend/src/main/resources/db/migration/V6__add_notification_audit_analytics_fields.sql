CREATE TABLE IF NOT EXISTS notification_audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    notification_id BIGINT NOT NULL,
    chicken_id BIGINT NOT NULL,
    hen_code VARCHAR(50),
    hen_name VARCHAR(100),
    worker_email VARCHAR(100),
    worker_name VARCHAR(100),
    event_type VARCHAR(50) NOT NULL,
    event_description TEXT,
    event_timestamp DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100)
);

ALTER TABLE egg_collection_notifications ADD COLUMN IF NOT EXISTS first_opened_at DATETIME;
ALTER TABLE egg_collection_notifications ADD COLUMN IF NOT EXISTS completed_at DATETIME;
ALTER TABLE egg_collection_notifications ADD COLUMN IF NOT EXISTS response_time_minutes DOUBLE;
ALTER TABLE egg_collection_notifications ADD COLUMN IF NOT EXISTS escalation_count INT DEFAULT 0;
