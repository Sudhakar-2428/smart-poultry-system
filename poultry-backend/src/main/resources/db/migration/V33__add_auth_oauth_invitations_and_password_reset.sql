-- Migration V33: Add OAuth, Worker Invitations, and Password Reset support
ALTER TABLE users ADD COLUMN IF NOT EXISTS google_id VARCHAR(100) NULL;
ALTER TABLE users ADD COLUMN IF NOT EXISTS auth_provider VARCHAR(20) NOT NULL DEFAULT 'LOCAL';
ALTER TABLE users ADD COLUMN IF NOT EXISTS password_reset_token VARCHAR(100) NULL;
ALTER TABLE users ADD COLUMN IF NOT EXISTS password_reset_expires_at DATETIME(6) NULL;

CREATE TABLE IF NOT EXISTS worker_invitations (
    id BIGINT AUTO_INCREMENT NOT NULL,
    farm_id BIGINT NOT NULL,
    email VARCHAR(100) NOT NULL,
    phone_number VARCHAR(20) NOT NULL,
    worker_name VARCHAR(100) NOT NULL,
    invited_role VARCHAR(30) NOT NULL,
    invited_by VARCHAR(100) NOT NULL,
    invitation_token VARCHAR(100) NOT NULL,
    verification_code VARCHAR(10) NULL,
    verification_code_expires_at DATETIME(6) NULL,
    is_email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    expires_at DATETIME(6) NOT NULL,
    accepted_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NULL,
    CONSTRAINT pk_worker_invitations PRIMARY KEY (id),
    CONSTRAINT uq_worker_invitations_token UNIQUE (invitation_token),
    CONSTRAINT fk_worker_invitations_farm FOREIGN KEY (farm_id) REFERENCES farms (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_worker_inv_farm_email ON worker_invitations (farm_id, email);
CREATE INDEX idx_worker_inv_token ON worker_invitations (invitation_token);
