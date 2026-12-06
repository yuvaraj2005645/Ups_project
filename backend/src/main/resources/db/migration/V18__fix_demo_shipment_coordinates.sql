-- ============================================================
-- FleetOps V18: Fix Demo Shipment Delivery Coordinates by Actual City
-- Previously DemoDataSeedService seeded every SH-DEMO-xx shipment with
-- (12.9716 + idx%5*0.25, 77.5946 + idx%5*0.22), placing Salem/Trichy/Madurai/
-- Mumbai shipments near Kolar/Karnataka/Andhra Pradesh instead of their real cities.
-- ============================================================

UPDATE shipments s
SET delivery_lat = CASE
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%salem%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 11.6521 ELSE 11.6643 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%tiruchirappalli%' OR LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%trichy%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 10.8224 ELSE 10.7905 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%madurai%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 9.9391 ELSE 9.8551 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%coimbatore%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 11.0168 ELSE 11.0698 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%vellore%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 12.8995 ELSE 12.9165 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%hosur%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 12.7409 ELSE 12.7285 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%hyderabad%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 17.4865 ELSE 17.2543 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%mumbai%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 19.1136 ELSE 19.2813 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%chennai%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 13.0067 ELSE 13.1143 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%bengaluru%' OR LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%bangalore%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 13.0285 ELSE 12.8399 END
        ELSE s.delivery_lat
    END,
    delivery_lng = CASE
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%salem%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 78.1579 ELSE 78.1460 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%tiruchirappalli%' OR LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%trichy%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 78.6869 ELSE 78.7047 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%madurai%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 78.1422 ELSE 78.0211 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%coimbatore%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 76.9558 ELSE 77.0928 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%vellore%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 79.1380 ELSE 79.1325 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%hosur%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 77.8253 ELSE 77.8130 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%hyderabad%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 78.4480 ELSE 78.4048 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%mumbai%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 72.8697 ELSE 73.0483 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%chennai%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 80.2206 ELSE 80.1548 END
        WHEN LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%bengaluru%' OR LOWER(COALESCE(c.city, s.delivery_address)) LIKE '%bangalore%' THEN
            CASE WHEN MOD(CAST(RIGHT(s.id, 2) AS INTEGER), 2) = 0 THEN 77.5197 ELSE 77.6770 END
        ELSE s.delivery_lng
    END
FROM customers c
WHERE s.customer_id = c.id
  AND s.id ~ '^SH-DEMO-[0-9]{2}$';
