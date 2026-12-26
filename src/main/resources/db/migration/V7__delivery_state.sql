-- Preserve existing accounts, attempts and active challenges during a rolling update.
ALTER TABLE users ADD COLUMN IF NOT EXISTS paused BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS delivery_changed_at TIMESTAMP;
ALTER TABLE users ADD COLUMN IF NOT EXISTS row_version BIGINT NOT NULL DEFAULT 0;

-- Keep the historical SUCCESS/FAILED vocabulary readable by the preceding version.
ALTER TABLE weather_mail_histories ADD COLUMN IF NOT EXISTS delivery_uncertain BOOLEAN NOT NULL DEFAULT FALSE;

-- Old challenges are short-lived. Only new issuances take this unique slot.
ALTER TABLE email_verification_challenges ADD COLUMN IF NOT EXISTS active_owner VARCHAR(64);
CREATE UNIQUE INDEX IF NOT EXISTS uq_challenge_active_owner ON email_verification_challenges(active_owner);
CREATE INDEX IF NOT EXISTS idx_users_active_alerts ON users(subscribed, smart_alert_enabled, id);
