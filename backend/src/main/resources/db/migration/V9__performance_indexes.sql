-- ============================================================
-- FleetOps V9: Additional Performance Indexes for Operational
-- Queries, Association Reverse Lookups & Sorted Feeds
-- ============================================================

CREATE INDEX IF NOT EXISTS idx_shipments_warehouse_id         ON shipments(warehouse_id);
CREATE INDEX IF NOT EXISTS idx_shipments_priority             ON shipments(priority);
CREATE INDEX IF NOT EXISTS idx_deliveries_created_at          ON deliveries(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_routes_created_at              ON routes(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_vehicles_type                  ON vehicles(type);
CREATE INDEX IF NOT EXISTS idx_route_shipments_shipment_id    ON route_shipments(shipment_id);
CREATE INDEX IF NOT EXISTS idx_driver_shipments_shipment_id   ON driver_shipments(shipment_id);
CREATE INDEX IF NOT EXISTS idx_audit_logs_entity_lower        ON audit_logs(LOWER(entity_type), created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_logs_action_lower        ON audit_logs(LOWER(action), created_at DESC);
