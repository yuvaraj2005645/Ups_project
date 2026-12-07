-- ============================================================
-- FleetOps V10: Enhanced Admin Profile, Login History,
-- Session Management, Two-Factor Auth (Email OTP) & Preferences
-- ============================================================

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'users' AND column_name = 'two_factor_enabled') THEN
        ALTER TABLE users ADD COLUMN two_factor_enabled BOOLEAN NOT NULL DEFAULT FALSE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'users' AND column_name = 'two_factor_method') THEN
        ALTER TABLE users ADD COLUMN two_factor_method VARCHAR(30);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'users' AND column_name = 'two_factor_enabled_at') THEN
        ALTER TABLE users ADD COLUMN two_factor_enabled_at TIMESTAMP WITH TIME ZONE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'users' AND column_name = 'two_factor_otp_hash') THEN
        ALTER TABLE users ADD COLUMN two_factor_otp_hash VARCHAR(255);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'users' AND column_name = 'two_factor_otp_expires_at') THEN
        ALTER TABLE users ADD COLUMN two_factor_otp_expires_at TIMESTAMP WITH TIME ZONE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'users' AND column_name = 'two_factor_otp_attempts') THEN
        ALTER TABLE users ADD COLUMN two_factor_otp_attempts INTEGER NOT NULL DEFAULT 0;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'users' AND column_name = 'two_factor_otp_last_sent_at') THEN
        ALTER TABLE users ADD COLUMN two_factor_otp_last_sent_at TIMESTAMP WITH TIME ZONE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'users' AND column_name = 'last_login_ip') THEN
        ALTER TABLE users ADD COLUMN last_login_ip VARCHAR(64);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'users' AND column_name = 'last_login_device') THEN
        ALTER TABLE users ADD COLUMN last_login_device VARCHAR(255);
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS user_login_history (
    id             VARCHAR(36)              PRIMARY KEY,
    user_id        VARCHAR(36)              NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    login_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    ip_address     VARCHAR(64),
    user_agent     TEXT,
    device_label   VARCHAR(255),
    location       VARCHAR(150),
    status         VARCHAR(20)              NOT NULL CHECK (status IN ('SUCCESS', 'FAILED')),
    failure_reason VARCHAR(255)
);

CREATE INDEX IF NOT EXISTS idx_login_history_user_time ON user_login_history(user_id, login_at DESC);

CREATE TABLE IF NOT EXISTS user_sessions (
    id                      VARCHAR(36)              PRIMARY KEY,
    user_id                 VARCHAR(36)              NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_version_snapshot  BIGINT                   NOT NULL DEFAULT 0,
    ip_address              VARCHAR(64),
    user_agent              TEXT,
    device_label            VARCHAR(255),
    location                VARCHAR(150),
    created_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    last_activity_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    expires_at              TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked                 BOOLEAN                  NOT NULL DEFAULT FALSE,
    revoked_at              TIMESTAMP WITH TIME ZONE
);

CREATE INDEX IF NOT EXISTS idx_user_sessions_user_active ON user_sessions(user_id, revoked, expires_at);

CREATE TABLE IF NOT EXISTS user_notification_preferences (
    user_id                         VARCHAR(36)              PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    email_security_alerts           BOOLEAN                  NOT NULL DEFAULT TRUE,
    account_activity_notifications  BOOLEAN                  NOT NULL DEFAULT TRUE,
    system_notifications            BOOLEAN                  NOT NULL DEFAULT TRUE,
    operational_notifications       BOOLEAN                  NOT NULL DEFAULT TRUE,
    updated_at                      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);
