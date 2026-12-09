-- ============================================================
-- FleetOps V20: Case-insensitive indexes for auth, driver,
-- and OTP verification queries on Neon PostgreSQL.
-- ============================================================

CREATE INDEX IF NOT EXISTS idx_users_email_lower
    ON users (LOWER(email));

CREATE INDEX IF NOT EXISTS idx_drivers_email_lower
    ON drivers (LOWER(email));

CREATE INDEX IF NOT EXISTS idx_prv_email_used_created
    ON password_reset_verifications (LOWER(email), used, created_at DESC);
