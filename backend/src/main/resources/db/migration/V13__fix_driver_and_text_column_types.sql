-- Convert long-text / Base64 document columns from legacy Hibernate VARCHAR(255) to PostgreSQL TEXT
-- without modifying or deleting any existing records.

DO $$
DECLARE
    col_spec RECORD;
BEGIN
    FOR col_spec IN
        SELECT *
        FROM (VALUES
            ('drivers', 'address'),
            ('drivers', 'rejection_reason'),
            ('drivers', 'license_document_data'),
            ('drivers', 'profile_photo_data'),
            ('users', 'profile_picture'),
            ('users', 'rejection_reason'),
            ('notifications', 'message'),
            ('deliveries', 'destination_address'),
            ('deliveries', 'remarks'),
            ('deliveries', 'proof_photo_base64'),
            ('deliveries', 'signature_base64'),
            ('deliveries', 'failure_reason'),
            ('deliveries', 'customer_feedback'),
            ('deliveries', 'customer_feedback_remarks'),
            ('breakdown_reports', 'description'),
            ('breakdown_reports', 'photo_data'),
            ('breakdown_reports', 'dispatcher_notes'),
            ('shipments', 'pickup_address'),
            ('shipments', 'delivery_address'),
            ('shipments', 'package_description'),
            ('shipments', 'notes'),
            ('route_stops', 'address'),
            ('route_stops', 'notes'),
            ('trip_logs', 'remarks'),
            ('vehicle_inspections', 'notes')
        ) AS t(tbl, col)
    LOOP
        IF EXISTS (
            SELECT 1
            FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = col_spec.tbl
              AND column_name = col_spec.col
              AND data_type <> 'text'
        ) THEN
            EXECUTE format('ALTER TABLE %I ALTER COLUMN %I TYPE TEXT', col_spec.tbl, col_spec.col);
        END IF;
    END LOOP;
END $$;
