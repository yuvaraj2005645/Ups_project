-- ============================================================
-- FleetOps V17: Upgrade Routes for Complete Create Route Workflow
-- ============================================================

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'return_warehouse_id') THEN
        ALTER TABLE routes ADD COLUMN return_warehouse_id VARCHAR(20) REFERENCES warehouses(id) ON DELETE SET NULL;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'departure_time') THEN
        ALTER TABLE routes ADD COLUMN departure_time VARCHAR(16);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'priority') THEN
        ALTER TABLE routes ADD COLUMN priority VARCHAR(20) NOT NULL DEFAULT 'STANDARD';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'description') THEN
        ALTER TABLE routes ADD COLUMN description TEXT;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'driving_duration_min') THEN
        ALTER TABLE routes ADD COLUMN driving_duration_min INTEGER DEFAULT 0;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'service_duration_min') THEN
        ALTER TABLE routes ADD COLUMN service_duration_min INTEGER DEFAULT 0;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'estimated_completion_time') THEN
        ALTER TABLE routes ADD COLUMN estimated_completion_time VARCHAR(32);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'distance_source') THEN
        ALTER TABLE routes ADD COLUMN distance_source VARCHAR(32);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'calculation_metadata') THEN
        ALTER TABLE routes ADD COLUMN calculation_metadata TEXT;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_routes_name_lower ON routes (LOWER(name));
