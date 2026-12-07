-- V19: Schema timestamp parity and unverified driver status cleanup

UPDATE drivers
SET status = 'INACTIVE'
WHERE status = 'AVAILABLE'
  AND verification_status IN ('PROFILE_INCOMPLETE', 'PENDING_VERIFICATION', 'REJECTED');

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_name = 'route_stops'
          AND column_name = 'actual_arrival'
          AND data_type = 'timestamp without time zone'
    ) THEN
        ALTER TABLE route_stops
            ALTER COLUMN actual_arrival TYPE TIMESTAMP WITH TIME ZONE
            USING actual_arrival AT TIME ZONE 'UTC';
    END IF;
END $$;
