-- Allow unsubscribed (NONE) and canceled (CANCELED) subscriptions with NULL plan in PostgreSQL
ALTER TABLE IF EXISTS subscriptions
    ALTER COLUMN plan DROP NOT NULL;

ALTER TABLE IF EXISTS subscriptions
    DROP CONSTRAINT IF EXISTS subscriptions_status_check;

ALTER TABLE IF EXISTS subscriptions
    ADD CONSTRAINT subscriptions_status_check
    CHECK (status IN ('NONE', 'ACTIVE', 'PENDING_PAYMENT', 'CANCELED'));
