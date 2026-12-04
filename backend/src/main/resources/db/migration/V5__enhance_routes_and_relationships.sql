-- ============================================================
-- FleetOps V5: Enhance Routes & Driver-User Relationships
-- ============================================================

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'origin_address') THEN
        ALTER TABLE routes ADD COLUMN origin_address TEXT;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'origin_lat') THEN
        ALTER TABLE routes ADD COLUMN origin_lat DOUBLE PRECISION DEFAULT 0;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'origin_lng') THEN
        ALTER TABLE routes ADD COLUMN origin_lng DOUBLE PRECISION DEFAULT 0;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'destination_address') THEN
        ALTER TABLE routes ADD COLUMN destination_address TEXT;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'destination_lat') THEN
        ALTER TABLE routes ADD COLUMN destination_lat DOUBLE PRECISION DEFAULT 0;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'destination_lng') THEN
        ALTER TABLE routes ADD COLUMN destination_lng DOUBLE PRECISION DEFAULT 0;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'routes' AND column_name = 'updated_at') THEN
        ALTER TABLE routes ADD COLUMN updated_at TIMESTAMP WITH TIME ZONE DEFAULT NOW();
    END IF;
END $$;

-- Link existing drivers to matching user accounts by case-insensitive email when missing
UPDATE drivers d
SET user_id = u.id
FROM users u
WHERE d.user_id IS NULL
  AND LOWER(d.email) = LOWER(u.email);

-- Indexes for synchronization & lookups
CREATE INDEX IF NOT EXISTS idx_routes_updated_at ON routes(updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_drivers_email_lower ON drivers(LOWER(email));
CREATE INDEX IF NOT EXISTS idx_deliveries_route_id ON deliveries(route_id);
CREATE INDEX IF NOT EXISTS idx_deliveries_shipment_id ON deliveries(shipment_id);
