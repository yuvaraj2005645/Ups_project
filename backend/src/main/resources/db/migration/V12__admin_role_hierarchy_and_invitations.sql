-- Add SUPER_ADMIN to users.role check constraint, promote initial admin if needed,
-- and create admin_invitations table for secure single-use email invitations.

DO $$
DECLARE
    constraint_record RECORD;
BEGIN
    FOR constraint_record IN
        SELECT c.conname
        FROM pg_constraint c
        JOIN pg_class t ON c.conrelid = t.oid
        JOIN pg_namespace n ON t.relnamespace = n.oid
        WHERE n.nspname = current_schema()
          AND t.relname = 'users'
          AND c.contype = 'c'
          AND pg_get_constraintdef(c.oid) ILIKE '%role%'
    LOOP
        EXECUTE format('ALTER TABLE users DROP CONSTRAINT IF EXISTS %I', constraint_record.conname);
    END LOOP;
END $$;

ALTER TABLE users
    ADD CONSTRAINT chk_users_role CHECK (role IN ('SUPER_ADMIN', 'ADMIN', 'DISPATCHER', 'DRIVER'));

-- Promote the original administrator account to SUPER_ADMIN only when no SUPER_ADMIN exists yet
UPDATE users
SET role = 'SUPER_ADMIN',
    updated_at = COALESCE(updated_at, CURRENT_TIMESTAMP)
WHERE id = (
    SELECT candidate.id
    FROM users candidate
    WHERE candidate.role = 'ADMIN'
      AND NOT EXISTS (SELECT 1 FROM users existing WHERE existing.role = 'SUPER_ADMIN')
    ORDER BY CASE WHEN LOWER(candidate.email) = 'admin@fleetops.com' THEN 0 ELSE 1 END,
             candidate.created_at ASC,
             candidate.id ASC
    LIMIT 1
);

CREATE TABLE IF NOT EXISTS admin_invitations (
    id VARCHAR(32) PRIMARY KEY,
    full_name VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL,
    phone VARCHAR(30),
    role VARCHAR(20) NOT NULL CHECK (role IN ('ADMIN', 'SUPER_ADMIN')),
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'EXPIRED', 'REVOKED', 'REJECTED')),
    invited_by_user_id VARCHAR(32) NOT NULL REFERENCES users(id),
    invited_by_name VARCHAR(100) NOT NULL,
    invited_by_email VARCHAR(150) NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    accepted_at TIMESTAMP WITH TIME ZONE,
    accepted_user_id VARCHAR(32) REFERENCES users(id),
    rejected_at TIMESTAMP WITH TIME ZONE,
    revoked_at TIMESTAMP WITH TIME ZONE,
    revoked_by VARCHAR(150),
    resend_count INTEGER NOT NULL DEFAULT 0,
    last_sent_at TIMESTAMP WITH TIME ZONE,
    email_status VARCHAR(20),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_admin_invitations_status ON admin_invitations(status);
CREATE INDEX IF NOT EXISTS idx_admin_invitations_email_lower ON admin_invitations(LOWER(email));
CREATE INDEX IF NOT EXISTS idx_admin_invitations_expires_at ON admin_invitations(expires_at);
CREATE UNIQUE INDEX IF NOT EXISTS uq_admin_invitations_pending_email
    ON admin_invitations(LOWER(email))
    WHERE status = 'PENDING';
