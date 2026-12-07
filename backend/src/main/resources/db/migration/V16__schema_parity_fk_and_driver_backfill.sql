-- V16: Schema parity cleanup (drop legacy unused users.otp_* columns),
-- safe ON DELETE SET NULL FKs on admin_invitations, missing drivers backfill,
-- optimistic locking versions on warehouses/breakdown_reports, and query indexes.

ALTER TABLE users
    DROP COLUMN IF EXISTS otp_code,
    DROP COLUMN IF EXISTS otp_expires_at,
    DROP COLUMN IF EXISTS otp_last_requested_at,
    DROP COLUMN IF EXISTS otp_verified;

ALTER TABLE admin_invitations
    ALTER COLUMN invited_by_user_id DROP NOT NULL;

ALTER TABLE admin_invitations
    DROP CONSTRAINT IF EXISTS admin_invitations_invited_by_user_id_fkey,
    ADD CONSTRAINT admin_invitations_invited_by_user_id_fkey
        FOREIGN KEY (invited_by_user_id) REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE admin_invitations
    DROP CONSTRAINT IF EXISTS admin_invitations_accepted_user_id_fkey,
    ADD CONSTRAINT admin_invitations_accepted_user_id_fkey
        FOREIGN KEY (accepted_user_id) REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE warehouses
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE breakdown_reports
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

-- Backfill driver profiles for existing DRIVER users missing a drivers row
INSERT INTO drivers (
    id,
    name,
    email,
    phone,
    experience_years,
    verification_status,
    status,
    user_id,
    created_at,
    performance_rating,
    total_deliveries,
    successful_deliveries,
    version
)
SELECT
    'DR-' || SUBSTRING(UPPER(MD5(u.id || u.email)), 1, 12),
    u.name,
    u.email,
    u.phone,
    0,
    'PROFILE_INCOMPLETE',
    'AVAILABLE',
    u.id,
    COALESCE(u.created_at, NOW()),
    0,
    0,
    0,
    0
FROM users u
WHERE u.role = 'DRIVER'
  AND NOT EXISTS (
      SELECT 1 FROM drivers d WHERE LOWER(d.email) = LOWER(u.email)
  );

-- Functional & sort indexes matching repository/specification queries
CREATE INDEX IF NOT EXISTS idx_shipments_driver_lower ON shipments(LOWER(driver_id));
CREATE INDEX IF NOT EXISTS idx_shipments_vehicle_lower ON shipments(LOWER(vehicle_id));
CREATE INDEX IF NOT EXISTS idx_shipments_customer_lower ON shipments(LOWER(customer_id));
CREATE INDEX IF NOT EXISTS idx_prv_email_lower ON password_reset_verifications(LOWER(email)) WHERE used = FALSE;
CREATE INDEX IF NOT EXISTS idx_breakdown_reports_reported_at ON breakdown_reports(reported_at DESC);
