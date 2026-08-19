-- V15: Enforce unique egg collection queue items and notifications per hen per calendar day

-- Step 1: Remove duplicate egg collection queue items, preserving the latest record per hen per date
DELETE FROM egg_collection_queue_items
WHERE id NOT IN (
    SELECT max_id FROM (
        SELECT MAX(id) AS max_id
        FROM egg_collection_queue_items
        GROUP BY chicken_id, queue_date
    ) AS tmp_queue
);

-- Step 2: Remove duplicate egg collection notifications, preserving the latest record per hen per date
DELETE FROM egg_collection_notifications
WHERE id NOT IN (
    SELECT max_id FROM (
        SELECT MAX(id) AS max_id
        FROM egg_collection_notifications
        GROUP BY chicken_id, notification_date
    ) AS tmp_notif
);

-- Step 3: Create unique index for chicken_id + queue_date in egg_collection_queue_items
CREATE UNIQUE INDEX uk_egg_queue_chicken_date ON egg_collection_queue_items (chicken_id, queue_date);

-- Step 4: Create unique index for chicken_id + notification_date in egg_collection_notifications
CREATE UNIQUE INDEX uk_egg_notif_chicken_date ON egg_collection_notifications (chicken_id, notification_date);
