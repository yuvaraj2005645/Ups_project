-- ============================================================
-- FleetOps V6: Two-Stage Driver Onboarding, Verification,
-- Pre-Trip Inspections, Breakdown Reports, Trip Logs & POD GPS
-- ============================================================

-- 1. Drivers: remove forced non-null random license_number and add verification/document fields
ALTER TABLE drivers ALTER COLUMN license_number DROP NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'drivers' AND column_name = 'license_type') THEN
        ALTER TABLE drivers ADD COLUMN license_type VARCHAR(50);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'drivers' AND column_name = 'emergency_contact') THEN
        ALTER TABLE drivers ADD COLUMN emergency_contact VARCHAR(100);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'drivers' AND column_name = 'verification_status') THEN
        ALTER TABLE drivers ADD COLUMN verification_status VARCHAR(30) NOT NULL DEFAULT 'PROFILE_INCOMPLETE';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'drivers' AND column_name = 'rejection_reason') THEN
        ALTER TABLE drivers ADD COLUMN rejection_reason TEXT;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'drivers' AND column_name = 'verified_by') THEN
        ALTER TABLE drivers ADD COLUMN verified_by VARCHAR(100);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'drivers' AND column_name = 'verified_at') THEN
        ALTER TABLE drivers ADD COLUMN verified_at TIMESTAMP WITH TIME ZONE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'drivers' AND column_name = 'license_document_data') THEN
        ALTER TABLE drivers ADD COLUMN license_document_data TEXT;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'drivers' AND column_name = 'license_document_name') THEN
        ALTER TABLE drivers ADD COLUMN license_document_name VARCHAR(255);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'drivers' AND column_name = 'license_document_type') THEN
        ALTER TABLE drivers ADD COLUMN license_document_type VARCHAR(100);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'drivers' AND column_name = 'profile_photo_data') THEN
        ALTER TABLE drivers ADD COLUMN profile_photo_data TEXT;
    END IF;
END $$;

-- Existing drivers with a real non-placeholder license and expiry date are considered VERIFIED;
-- drivers with random placeholder 'LIC-%' and missing expiry are marked PROFILE_INCOMPLETE with cleared placeholder.
UPDATE drivers
SET verification_status = 'VERIFIED'
WHERE license_number IS NOT NULL
  AND license_number NOT LIKE 'LIC-%'
  AND license_expiry IS NOT NULL
  AND verification_status = 'PROFILE_INCOMPLETE';

UPDATE drivers
SET license_number = NULL
WHERE license_number LIKE 'LIC-%'
  AND license_expiry IS NULL;

-- 2. Routes: start & completion timestamps
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'started_at') THEN
        ALTER TABLE routes ADD COLUMN started_at TIMESTAMP WITH TIME ZONE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'completed_at') THEN
        ALTER TABLE routes ADD COLUMN completed_at TIMESTAMP WITH TIME ZONE;
    END IF;
END $$;

-- 3. Deliveries: POD GPS coordinates & customer feedback
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'deliveries' AND column_name = 'gps_lat') THEN
        ALTER TABLE deliveries ADD COLUMN gps_lat DOUBLE PRECISION;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'deliveries' AND column_name = 'gps_lng') THEN
        ALTER TABLE deliveries ADD COLUMN gps_lng DOUBLE PRECISION;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'deliveries' AND column_name = 'customer_rating') THEN
        ALTER TABLE deliveries ADD COLUMN customer_rating INTEGER;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'deliveries' AND column_name = 'customer_feedback') THEN
        ALTER TABLE deliveries ADD COLUMN customer_feedback TEXT;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'deliveries' AND column_name = 'customer_feedback_remarks') THEN
        ALTER TABLE deliveries ADD COLUMN customer_feedback_remarks TEXT;
    END IF;
END $$;

-- 4. Pre-Trip Vehicle Inspections
CREATE TABLE IF NOT EXISTS vehicle_inspections (
    id                       VARCHAR(30)              PRIMARY KEY,
    driver_id                VARCHAR(20)              NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
    vehicle_id               VARCHAR(20)              REFERENCES vehicles(id) ON DELETE SET NULL,
    route_id                 VARCHAR(20)              REFERENCES routes(id) ON DELETE SET NULL,
    tyres_status             VARCHAR(20)              NOT NULL DEFAULT 'PASS',
    brakes_status            VARCHAR(20)              NOT NULL DEFAULT 'PASS',
    headlights_status        VARCHAR(20)              NOT NULL DEFAULT 'PASS',
    indicators_status        VARCHAR(20)              NOT NULL DEFAULT 'PASS',
    fuel_level_status        VARCHAR(20)              NOT NULL DEFAULT 'PASS',
    mirrors_status           VARCHAR(20)              NOT NULL DEFAULT 'PASS',
    vehicle_condition_status VARCHAR(20)              NOT NULL DEFAULT 'PASS',
    documents_status         VARCHAR(20)              NOT NULL DEFAULT 'PASS',
    overall_status           VARCHAR(20)              NOT NULL DEFAULT 'PASS',
    notes                    TEXT,
    inspected_at             TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_inspections_driver ON vehicle_inspections(driver_id, inspected_at DESC);
CREATE INDEX IF NOT EXISTS idx_inspections_route ON vehicle_inspections(route_id);

-- 5. Emergency & Breakdown Reports
CREATE TABLE IF NOT EXISTS breakdown_reports (
    id               VARCHAR(30)              PRIMARY KEY,
    driver_id        VARCHAR(20)              NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
    vehicle_id       VARCHAR(20)              REFERENCES vehicles(id) ON DELETE SET NULL,
    route_id         VARCHAR(20)              REFERENCES routes(id) ON DELETE SET NULL,
    issue_type       VARCHAR(40)              NOT NULL,
    description      TEXT                     NOT NULL,
    location_text    TEXT,
    lat              DOUBLE PRECISION,
    lng              DOUBLE PRECISION,
    photo_data       TEXT,
    status           VARCHAR(20)              NOT NULL DEFAULT 'OPEN',
    dispatcher_notes TEXT,
    reported_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_breakdowns_driver ON breakdown_reports(driver_id, reported_at DESC);
CREATE INDEX IF NOT EXISTS idx_breakdowns_status ON breakdown_reports(status);

-- 6. Trip & Fuel Logs
CREATE TABLE IF NOT EXISTS trip_logs (
    id                    VARCHAR(30)              PRIMARY KEY,
    driver_id             VARCHAR(20)              NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
    route_id              VARCHAR(20)              REFERENCES routes(id) ON DELETE SET NULL,
    vehicle_id            VARCHAR(20)              REFERENCES vehicles(id) ON DELETE SET NULL,
    start_odometer_km     DOUBLE PRECISION         NOT NULL,
    end_odometer_km       DOUBLE PRECISION         NOT NULL,
    distance_travelled_km DOUBLE PRECISION         NOT NULL,
    fuel_quantity_liters  DOUBLE PRECISION         DEFAULT 0,
    fuel_expense          DOUBLE PRECISION         DEFAULT 0,
    remarks               TEXT,
    logged_at             TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_trip_logs_driver ON trip_logs(driver_id, logged_at DESC);
CREATE INDEX IF NOT EXISTS idx_trip_logs_route ON trip_logs(route_id);
