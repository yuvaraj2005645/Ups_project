-- ============================================================
-- FleetOps V2: Indexes for Frequently Searched Fields
-- ============================================================

CREATE INDEX IF NOT EXISTS idx_users_email                  ON users(email);
CREATE INDEX IF NOT EXISTS idx_users_role                   ON users(role);
CREATE INDEX IF NOT EXISTS idx_users_active                 ON users(active);
CREATE INDEX IF NOT EXISTS idx_users_reset_password_token   ON users(reset_password_token);

CREATE INDEX IF NOT EXISTS idx_vehicles_status              ON vehicles(status);
CREATE INDEX IF NOT EXISTS idx_vehicles_driver_id           ON vehicles(driver_id);

CREATE INDEX IF NOT EXISTS idx_drivers_status               ON drivers(status);
CREATE INDEX IF NOT EXISTS idx_drivers_user_id              ON drivers(user_id);
CREATE INDEX IF NOT EXISTS idx_drivers_vehicle_id           ON drivers(vehicle_id);

CREATE INDEX IF NOT EXISTS idx_shipments_status             ON shipments(status);
CREATE INDEX IF NOT EXISTS idx_shipments_driver_id          ON shipments(driver_id);
CREATE INDEX IF NOT EXISTS idx_shipments_vehicle_id         ON shipments(vehicle_id);
CREATE INDEX IF NOT EXISTS idx_shipments_customer_id        ON shipments(customer_id);
CREATE INDEX IF NOT EXISTS idx_shipments_route_id           ON shipments(route_id);
CREATE INDEX IF NOT EXISTS idx_shipments_created_at         ON shipments(created_at DESC);

CREATE INDEX IF NOT EXISTS idx_routes_status                ON routes(status);
CREATE INDEX IF NOT EXISTS idx_routes_driver_id             ON routes(driver_id);
CREATE INDEX IF NOT EXISTS idx_routes_vehicle_id            ON routes(vehicle_id);
CREATE INDEX IF NOT EXISTS idx_routes_scheduled_date        ON routes(scheduled_date);

CREATE INDEX IF NOT EXISTS idx_route_stops_route_id         ON route_stops(route_id);

CREATE INDEX IF NOT EXISTS idx_deliveries_driver_id         ON deliveries(driver_id);
CREATE INDEX IF NOT EXISTS idx_deliveries_status            ON deliveries(status);

CREATE INDEX IF NOT EXISTS idx_shipment_history_shipment_id ON shipment_history(shipment_id);

CREATE INDEX IF NOT EXISTS idx_notifications_user_id        ON notifications(user_id);
CREATE INDEX IF NOT EXISTS idx_notifications_read           ON notifications(read);
CREATE INDEX IF NOT EXISTS idx_notifications_created_at     ON notifications(created_at DESC);

CREATE INDEX IF NOT EXISTS idx_customers_active             ON customers(active);
CREATE INDEX IF NOT EXISTS idx_warehouses_status            ON warehouses(status);
