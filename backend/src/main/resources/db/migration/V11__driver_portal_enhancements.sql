-- V11: Driver Portal route execution timestamps and lookup performance indexes

ALTER TABLE route_stops
    ADD COLUMN IF NOT EXISTS actual_arrival TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_route_stops_shipment_id ON route_stops(shipment_id);
CREATE INDEX IF NOT EXISTS idx_vehicle_inspections_vehicle_id ON vehicle_inspections(vehicle_id);
CREATE INDEX IF NOT EXISTS idx_shipments_route_id ON shipments(route_id);
CREATE INDEX IF NOT EXISTS idx_breakdown_reports_vehicle_id ON breakdown_reports(vehicle_id);
CREATE INDEX IF NOT EXISTS idx_trip_logs_vehicle_id ON trip_logs(vehicle_id);
