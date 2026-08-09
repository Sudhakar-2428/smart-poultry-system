CREATE TABLE IF NOT EXISTS reminder_histories (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    notification_id BIGINT NOT NULL,
    chicken_id BIGINT NOT NULL,
    hen_code VARCHAR(50),
    hen_name VARCHAR(100),
    worker_email VARCHAR(100),
    worker_name VARCHAR(100),
    original_notification_time DATETIME,
    reminder_time DATETIME,
    reminder_count INT NOT NULL DEFAULT 1,
    selected_duration VARCHAR(50),
    reminder_status VARCHAR(50) NOT NULL,
    remarks TEXT,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE egg_collection_notifications ADD COLUMN IF NOT EXISTS reminder_count INT DEFAULT 0;
ALTER TABLE egg_collection_notifications ADD COLUMN IF NOT EXISTS last_rescheduled_by VARCHAR(100);
ALTER TABLE egg_collection_notifications ADD COLUMN IF NOT EXISTS max_reminders_before_escalation INT DEFAULT 3;
