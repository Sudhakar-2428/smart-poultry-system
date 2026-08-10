-- Migration V8: Add persistent communication escalation audit timestamps to egg_collection_notifications

ALTER TABLE egg_collection_notifications
ADD COLUMN worker_sms_sent_at DATETIME NULL,
ADD COLUMN manager_sms_sent_at DATETIME NULL,
ADD COLUMN manager_email_sent_at DATETIME NULL,
ADD COLUMN owner_email_sent_at DATETIME NULL;
