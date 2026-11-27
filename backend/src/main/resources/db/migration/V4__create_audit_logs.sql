-- ============================================================
-- V4: Create Audit Logs Table for Full System Traceability
-- ============================================================

CREATE TABLE IF NOT EXISTS audit_logs (
    id           VARCHAR(36)              PRIMARY KEY,
    user_id      VARCHAR(50),
    user_name    VARCHAR(255),
    user_role    VARCHAR(50),
    action       VARCHAR(100)             NOT NULL,
    entity_type  VARCHAR(50)              NOT NULL,
    entity_id    VARCHAR(50),
    details      TEXT,
    ip_address   VARCHAR(45),
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_audit_logs_created_at ON audit_logs(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_logs_entity ON audit_logs(entity_type, entity_id);
CREATE INDEX IF NOT EXISTS idx_audit_logs_action ON audit_logs(action);
CREATE INDEX IF NOT EXISTS idx_audit_logs_user ON audit_logs(user_id);
