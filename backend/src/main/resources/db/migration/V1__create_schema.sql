-- ============================================================
-- FleetOps V1: Initial Schema — PostgreSQL
-- ============================================================

-- ==============================
-- USERS
-- ==============================
CREATE TABLE IF NOT EXISTS users (
    id                         VARCHAR(20)              PRIMARY KEY,
    name                       VARCHAR(255)             NOT NULL,
    email                      VARCHAR(255)             NOT NULL UNIQUE,
    password_hash              VARCHAR(255)             NOT NULL,
    role                       VARCHAR(20)              NOT NULL CHECK (role IN ('ADMIN', 'DISPATCHER', 'DRIVER')),
    phone                      VARCHAR(30),
    profile_picture            TEXT,
    active                     BOOLEAN                  NOT NULL DEFAULT TRUE,
    created_at                 TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    last_login                 TIMESTAMP WITH TIME ZONE,
    reset_password_token       VARCHAR(255),
    reset_password_expires_at  TIMESTAMP WITH TIME ZONE
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'users' AND column_name = 'reset_password_token') THEN
        ALTER TABLE users ADD COLUMN reset_password_token VARCHAR(255);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'users' AND column_name = 'reset_password_expires_at') THEN
        ALTER TABLE users ADD COLUMN reset_password_expires_at TIMESTAMP WITH TIME ZONE;
    END IF;
END $$;

-- ==============================
-- WAREHOUSES
-- ==============================
CREATE TABLE IF NOT EXISTS warehouses (
    id                   VARCHAR(20)              PRIMARY KEY,
    name                 VARCHAR(255)             NOT NULL,
    address              TEXT,
    city                 VARCHAR(100),
    state                VARCHAR(100),
    lat                  DOUBLE PRECISION         DEFAULT 0,
    lng                  DOUBLE PRECISION         DEFAULT 0,
    manager_name         VARCHAR(255),
    phone                VARCHAR(30),
    total_capacity_m3    DOUBLE PRECISION         NOT NULL DEFAULT 0,
    occupied_capacity_m3 DOUBLE PRECISION         NOT NULL DEFAULT 0,
    status               VARCHAR(20)              NOT NULL DEFAULT 'ACTIVE'
                             CHECK (status IN ('ACTIVE', 'INACTIVE', 'MAINTENANCE')),
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_warehouse_capacity') THEN
        ALTER TABLE warehouses ADD CONSTRAINT chk_warehouse_capacity CHECK (
            occupied_capacity_m3 >= 0 AND
            total_capacity_m3 >= 0 AND
            occupied_capacity_m3 <= total_capacity_m3
        );
    END IF;
END $$;

-- ==============================
-- CUSTOMERS
-- ==============================
CREATE TABLE IF NOT EXISTS customers (
    id            VARCHAR(20)              PRIMARY KEY,
    name          VARCHAR(255)             NOT NULL,
    email         VARCHAR(255),
    phone         VARCHAR(30),
    address       TEXT,
    city          VARCHAR(100),
    state         VARCHAR(100),
    pincode       VARCHAR(10),
    type          VARCHAR(20)              NOT NULL DEFAULT 'INDIVIDUAL'
                      CHECK (type IN ('INDIVIDUAL', 'BUSINESS', 'ENTERPRISE')),
    registered_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    active        BOOLEAN                  NOT NULL DEFAULT TRUE
);

-- ==============================
-- VEHICLES
-- ==============================
CREATE TABLE IF NOT EXISTS vehicles (
    id                    VARCHAR(20)      PRIMARY KEY,
    registration_number   VARCHAR(50)      NOT NULL UNIQUE,
    manufacturer          VARCHAR(100),
    model                 VARCHAR(100),
    type                  VARCHAR(30)      NOT NULL
                              CHECK (type IN ('MINI_TRUCK','DELIVERY_VAN','PICKUP_TRUCK','HEAVY_TRUCK','CONTAINER_TRUCK')),
    max_weight_kg         DOUBLE PRECISION NOT NULL DEFAULT 0,
    max_volume_m3         DOUBLE PRECISION NOT NULL DEFAULT 0,
    current_weight_kg     DOUBLE PRECISION NOT NULL DEFAULT 0,
    current_volume_m3     DOUBLE PRECISION NOT NULL DEFAULT 0,
    fuel_type             VARCHAR(20)      NOT NULL DEFAULT 'DIESEL'
                              CHECK (fuel_type IN ('DIESEL','PETROL','CNG','ELECTRIC')),
    fuel_tank_capacity_l  DOUBLE PRECISION DEFAULT 0,
    status                VARCHAR(30)      NOT NULL DEFAULT 'AVAILABLE'
                              CHECK (status IN ('AVAILABLE','ASSIGNED','IN_TRANSIT','UNDER_MAINTENANCE','INACTIVE')),
    driver_id             VARCHAR(20),
    maintenance_due       VARCHAR(20),
    last_maintenance      VARCHAR(20),
    year                  INTEGER,
    color                 VARCHAR(50)
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_vehicle_weight_capacity') THEN
        ALTER TABLE vehicles ADD CONSTRAINT chk_vehicle_weight_capacity CHECK (
            current_weight_kg >= 0 AND
            max_weight_kg >= 0 AND
            current_weight_kg <= max_weight_kg
        );
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_vehicle_volume_capacity') THEN
        ALTER TABLE vehicles ADD CONSTRAINT chk_vehicle_volume_capacity CHECK (
            current_volume_m3 >= 0 AND
            max_volume_m3 >= 0 AND
            current_volume_m3 <= max_volume_m3
        );
    END IF;
END $$;

-- ==============================
-- DRIVERS
-- ==============================
CREATE TABLE IF NOT EXISTS drivers (
    id                    VARCHAR(20)              PRIMARY KEY,
    name                  VARCHAR(255)             NOT NULL,
    email                 VARCHAR(255)             NOT NULL UNIQUE,
    phone                 VARCHAR(30),
    address               TEXT,
    city                  VARCHAR(100),
    license_number        VARCHAR(100)             NOT NULL UNIQUE,
    license_expiry        DATE,
    experience_years      INTEGER                  NOT NULL DEFAULT 0,
    status                VARCHAR(30)              NOT NULL DEFAULT 'AVAILABLE'
                              CHECK (status IN ('AVAILABLE','ASSIGNED','ON_DELIVERY','ON_LEAVE','INACTIVE')),
    vehicle_id            VARCHAR(20)              REFERENCES vehicles(id) ON DELETE SET NULL,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    user_id               VARCHAR(20)              REFERENCES users(id) ON DELETE SET NULL,
    performance_rating    DOUBLE PRECISION         DEFAULT 0,
    total_deliveries      INTEGER                  DEFAULT 0,
    successful_deliveries INTEGER                  DEFAULT 0
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_vehicles_driver') THEN
        ALTER TABLE vehicles ADD CONSTRAINT fk_vehicles_driver FOREIGN KEY (driver_id) REFERENCES drivers(id) ON DELETE SET NULL;
    END IF;
END $$;

-- ==============================
-- ROUTES
-- ==============================
CREATE TABLE IF NOT EXISTS routes (
    id                     VARCHAR(20)              PRIMARY KEY,
    name                   VARCHAR(255)             NOT NULL,
    warehouse_id           VARCHAR(20)              REFERENCES warehouses(id) ON DELETE SET NULL,
    origin_name            VARCHAR(255),
    total_distance_km      DOUBLE PRECISION         DEFAULT 0,
    original_distance_km   DOUBLE PRECISION         DEFAULT 0,
    estimated_duration_min INTEGER                  DEFAULT 0,
    status                 VARCHAR(20)              NOT NULL DEFAULT 'PLANNED'
                               CHECK (status IN ('PLANNED','ACTIVE','COMPLETED','CANCELLED')),
    driver_id              VARCHAR(20)              REFERENCES drivers(id) ON DELETE SET NULL,
    vehicle_id             VARCHAR(20)              REFERENCES vehicles(id) ON DELETE SET NULL,
    scheduled_date         DATE,
    created_at             TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    optimized              BOOLEAN                  NOT NULL DEFAULT FALSE
);

-- ==============================
-- SHIPMENTS
-- ==============================
CREATE TABLE IF NOT EXISTS shipments (
    id                     VARCHAR(20)              PRIMARY KEY,
    customer_id            VARCHAR(20)              REFERENCES customers(id) ON DELETE SET NULL,
    customer_name          VARCHAR(255),
    pickup_address         TEXT,
    pickup_lat             DOUBLE PRECISION         DEFAULT 0,
    pickup_lng             DOUBLE PRECISION         DEFAULT 0,
    delivery_address       TEXT,
    delivery_lat           DOUBLE PRECISION         DEFAULT 0,
    delivery_lng           DOUBLE PRECISION         DEFAULT 0,
    package_description    TEXT,
    weight_kg              DOUBLE PRECISION         NOT NULL DEFAULT 0,
    volume_m3              DOUBLE PRECISION         NOT NULL DEFAULT 0,
    quantity               INTEGER                  NOT NULL DEFAULT 1,
    priority               VARCHAR(20)              NOT NULL DEFAULT 'STANDARD'
                               CHECK (priority IN ('LOW','STANDARD','HIGH','URGENT')),
    status                 VARCHAR(30)              NOT NULL DEFAULT 'PENDING'
                               CHECK (status IN ('PENDING','SCHEDULED','ASSIGNED','IN_TRANSIT',
                                                 'OUT_FOR_DELIVERY','DELIVERED','DELAYED',
                                                 'FAILED_DELIVERY','CANCELLED','RETURNED')),
    expected_delivery_date DATE,
    driver_id              VARCHAR(20)              REFERENCES drivers(id) ON DELETE SET NULL,
    vehicle_id             VARCHAR(20)              REFERENCES vehicles(id) ON DELETE SET NULL,
    route_id               VARCHAR(20)              REFERENCES routes(id) ON DELETE SET NULL,
    warehouse_id           VARCHAR(20)              REFERENCES warehouses(id) ON DELETE SET NULL,
    created_at             TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at             TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    created_by             VARCHAR(100),
    notes                  TEXT
);

-- ==============================
-- DRIVER_SHIPMENTS (current shipment IDs for a driver)
-- ==============================
CREATE TABLE IF NOT EXISTS driver_shipments (
    driver_id   VARCHAR(20) NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
    shipment_id VARCHAR(20) NOT NULL REFERENCES shipments(id) ON DELETE CASCADE,
    PRIMARY KEY (driver_id, shipment_id)
);

-- ==============================
-- ROUTE_SHIPMENTS (shipment IDs on a route)
-- ==============================
CREATE TABLE IF NOT EXISTS route_shipments (
    route_id    VARCHAR(20) NOT NULL REFERENCES routes(id) ON DELETE CASCADE,
    shipment_id VARCHAR(20) NOT NULL REFERENCES shipments(id) ON DELETE CASCADE,
    PRIMARY KEY (route_id, shipment_id)
);

-- ==============================
-- ROUTE_STOPS
-- ==============================
CREATE TABLE IF NOT EXISTS route_stops (
    id                BIGSERIAL                PRIMARY KEY,
    route_id          VARCHAR(20)              NOT NULL REFERENCES routes(id) ON DELETE CASCADE,
    sequence          INTEGER                  NOT NULL,
    address           TEXT,
    city              VARCHAR(100),
    lat               DOUBLE PRECISION         DEFAULT 0,
    lng               DOUBLE PRECISION         DEFAULT 0,
    shipment_id       VARCHAR(20)              REFERENCES shipments(id) ON DELETE SET NULL,
    estimated_arrival VARCHAR(50),
    status            VARCHAR(20)              NOT NULL DEFAULT 'PENDING'
                          CHECK (status IN ('PENDING','ARRIVED','COMPLETED','SKIPPED')),
    notes             TEXT,
    UNIQUE (route_id, sequence)
);

-- ==============================
-- SHIPMENT_HISTORY
-- ==============================
CREATE TABLE IF NOT EXISTS shipment_history (
    id          VARCHAR(30)              PRIMARY KEY,
    shipment_id VARCHAR(20)              NOT NULL REFERENCES shipments(id) ON DELETE CASCADE,
    from_status VARCHAR(30),
    to_status   VARCHAR(30)              NOT NULL,
    remarks     TEXT,
    updated_by  VARCHAR(100),
    timestamp   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

-- ==============================
-- DELIVERIES
-- ==============================
CREATE TABLE IF NOT EXISTS deliveries (
    id                    VARCHAR(20)              PRIMARY KEY,
    shipment_id           VARCHAR(20)              NOT NULL UNIQUE REFERENCES shipments(id) ON DELETE CASCADE,
    driver_id             VARCHAR(20)              REFERENCES drivers(id) ON DELETE SET NULL,
    vehicle_id            VARCHAR(20)              REFERENCES vehicles(id) ON DELETE SET NULL,
    route_id              VARCHAR(20)              REFERENCES routes(id) ON DELETE SET NULL,
    destination_address   TEXT,
    destination_city      VARCHAR(100),
    scheduled_date        DATE,
    delivery_date         TIMESTAMP WITH TIME ZONE,
    status                VARCHAR(30)              NOT NULL DEFAULT 'SCHEDULED'
                              CHECK (status IN ('SCHEDULED','IN_TRANSIT','OUT_FOR_DELIVERY',
                                                'DELIVERED','FAILED','RETURNED')),
    receiver_name         VARCHAR(255),
    receiver_phone        VARCHAR(30),
    receiver_relationship VARCHAR(100),
    remarks               TEXT,
    proof_photo_base64    TEXT,
    signature_base64      TEXT,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    failure_reason        TEXT
);

-- ==============================
-- NOTIFICATIONS
-- ==============================
CREATE TABLE IF NOT EXISTS notifications (
    id         VARCHAR(20)              PRIMARY KEY,
    type       VARCHAR(50)              NOT NULL,
    title      VARCHAR(255)             NOT NULL,
    message    TEXT,
    related_id VARCHAR(50),
    user_id    VARCHAR(20)              REFERENCES users(id) ON DELETE SET NULL,
    read       BOOLEAN                  NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);
