-- Flyway Migration V13: Add Chick Lifecycle Notifications Table
CREATE TABLE IF NOT EXISTS chick_lifecycle_notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    farm_id BIGINT,
    notification_type VARCHAR(50) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    hen_id BIGINT,
    chick_id BIGINT,
    hatch_batch_id BIGINT,
    title VARCHAR(255) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    created_at DATETIME NOT NULL,
    read_at DATETIME,
    dismissed_at DATETIME,
    resolved_at DATETIME,
    INDEX idx_cln_farm_type_status (farm_id, notification_type, status),
    INDEX idx_cln_hen (hen_id),
    INDEX idx_cln_chick (chick_id),
    INDEX idx_cln_batch (hatch_batch_id)
);
