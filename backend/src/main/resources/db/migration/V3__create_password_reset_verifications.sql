-- ============================================================
-- FleetOps V3: Password Reset Verifications Table
-- ============================================================

CREATE TABLE IF NOT EXISTS password_reset_verifications (
    id                                VARCHAR(50)              PRIMARY KEY,
    user_id                           VARCHAR(20)              NOT NULL,
    email                             VARCHAR(255)             NOT NULL,
    otp_hash                          VARCHAR(255)             NOT NULL,
    expires_at                        TIMESTAMP WITH TIME ZONE NOT NULL,
    failed_attempts                   INTEGER                  NOT NULL DEFAULT 0,
    verified                          BOOLEAN                  NOT NULL DEFAULT FALSE,
    reset_token_hash                  VARCHAR(255),
    reset_token_expires_at            TIMESTAMP WITH TIME ZONE,
    used                              BOOLEAN                  NOT NULL DEFAULT FALSE,
    created_at                        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_prv_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_prv_email ON password_reset_verifications (email);
CREATE INDEX IF NOT EXISTS idx_prv_user_id ON password_reset_verifications (user_id);
CREATE INDEX IF NOT EXISTS idx_prv_expires_at ON password_reset_verifications (expires_at);
