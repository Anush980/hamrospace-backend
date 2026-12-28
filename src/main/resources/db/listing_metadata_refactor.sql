-- Idempotent PostgreSQL migration for database-driven listing metadata.
-- Run once after deploying the refactored Listing module. The app uses ddl-auto=validate,
-- so these tables/columns must exist before startup.

-- 1. Expand PostgreSQL enum types when the legacy schema uses native enums.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_type WHERE typname = 'booking_mode') THEN
        ALTER TYPE booking_mode ADD VALUE IF NOT EXISTS 'INQUIRY';
    END IF;
    IF EXISTS (SELECT 1 FROM pg_type WHERE typname = 'listing_status') THEN
        ALTER TYPE listing_status ADD VALUE IF NOT EXISTS 'SOLD';
    END IF;
    IF EXISTS (SELECT 1 FROM pg_type WHERE typname = 'pricing_type') THEN
        ALTER TYPE pricing_type ADD VALUE IF NOT EXISTS 'PER_DAY';
        ALTER TYPE pricing_type ADD VALUE IF NOT EXISTS 'TOTAL';
        ALTER TYPE pricing_type ADD VALUE IF NOT EXISTS 'PER_AANA';
        ALTER TYPE pricing_type ADD VALUE IF NOT EXISTS 'PER_ROPANI';
        ALTER TYPE pricing_type ADD VALUE IF NOT EXISTS 'PER_KATTHA';
        ALTER TYPE pricing_type ADD VALUE IF NOT EXISTS 'PER_SQFT';
    END IF;
END $$;

-- 2. Metadata tables.
CREATE TABLE IF NOT EXISTS listing_types (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    icon VARCHAR(255),
    allowed_purposes JSONB NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS specifications (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    icon VARCHAR(255),
    input_type VARCHAR(20) NOT NULL,
    unit VARCHAR(50),
    options JSONB,
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS listing_type_specifications (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,
    listing_type_id UUID NOT NULL REFERENCES listing_types(id),
    specification_id UUID NOT NULL REFERENCES specifications(id),
    required BOOLEAN NOT NULL DEFAULT FALSE,
    highlight BOOLEAN NOT NULL DEFAULT FALSE,
    display_order INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_listing_type_specification UNIQUE (listing_type_id, specification_id)
);

CREATE TABLE IF NOT EXISTS listing_type_amenities (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,
    listing_type_id UUID NOT NULL REFERENCES listing_types(id),
    amenity_id UUID NOT NULL REFERENCES amenities(id),
    display_order INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_listing_type_amenity UNIQUE (listing_type_id, amenity_id)
);

CREATE TABLE IF NOT EXISTS listing_inquiries (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,
    listing_id UUID NOT NULL REFERENCES listing(id),
    inquirer_id UUID NOT NULL REFERENCES users(id),
    message TEXT,
    visit_requested_at TIMESTAMPTZ,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    host_note VARCHAR(1000)
);

-- 3. New listing columns.
ALTER TABLE listing
    ADD COLUMN IF NOT EXISTS listing_type_id UUID REFERENCES listing_types(id),
    ADD COLUMN IF NOT EXISTS purpose VARCHAR(20) NOT NULL DEFAULT 'FOR_RENT',
    ADD COLUMN IF NOT EXISTS specifications JSONB NOT NULL DEFAULT '{}'::jsonb;

CREATE INDEX IF NOT EXISTS idx_listing_type_purpose ON listing (listing_type_id, purpose);
CREATE INDEX IF NOT EXISTS idx_listing_purpose_mode ON listing (purpose, booking_mode);
CREATE INDEX IF NOT EXISTS idx_listing_rent ON listing (rent);
CREATE INDEX IF NOT EXISTS idx_listing_type_spec_type ON listing_type_specifications (listing_type_id, display_order);
CREATE INDEX IF NOT EXISTS idx_listing_type_amenity_type ON listing_type_amenities (listing_type_id, display_order);
CREATE INDEX IF NOT EXISTS idx_inquiries_listing_status ON listing_inquiries (listing_id, status);
CREATE INDEX IF NOT EXISTS idx_inquiries_inquirer ON listing_inquiries (inquirer_id);
CREATE INDEX IF NOT EXISTS idx_inquiries_host ON listing_inquiries (listing_id);

-- 4. Seed listing types.
INSERT INTO listing_types (id, code, name, icon, allowed_purposes, is_active) VALUES
    (gen_random_uuid(), 'ROOM', 'Room', 'bed', '["FOR_RENT"]'::jsonb, TRUE),
    (gen_random_uuid(), 'FLAT_APARTMENT', 'Flat / Apartment', 'building', '["FOR_RENT"]'::jsonb, TRUE),
    (gen_random_uuid(), 'HOSTEL', 'Hostel', 'users', '["FOR_RENT"]'::jsonb, TRUE),
    (gen_random_uuid(), 'HOUSE', 'House', 'house', '["FOR_RENT","FOR_SALE"]'::jsonb, TRUE),
    (gen_random_uuid(), 'LAND', 'Land', 'map', '["FOR_SALE"]'::jsonb, TRUE),
    (gen_random_uuid(), 'SHUTTER', 'Shutter', 'store', '["FOR_RENT"]'::jsonb, TRUE),
    (gen_random_uuid(), 'WAREHOUSE', 'Warehouse', 'package', '["FOR_RENT"]'::jsonb, TRUE),
    (gen_random_uuid(), 'BUILDING', 'Building', 'building', '["FOR_RENT","FOR_SALE"]'::jsonb, TRUE)
ON CONFLICT (code) DO NOTHING;

-- 5. Seed specifications.
INSERT INTO specifications (id, code, name, icon, input_type, unit, options, is_active) VALUES
    (gen_random_uuid(), 'bedrooms', 'Bedrooms', 'bed', 'NUMBER', NULL, NULL, TRUE),
    (gen_random_uuid(), 'bathrooms', 'Bathrooms', 'bath', 'NUMBER', NULL, NULL, TRUE),
    (gen_random_uuid(), 'beds', 'Beds', 'bed', 'NUMBER', NULL, NULL, TRUE),
    (gen_random_uuid(), 'max_guests', 'Max guests', 'users', 'NUMBER', NULL, NULL, TRUE),
    (gen_random_uuid(), 'area_sqft', 'Area', 'ruler', 'NUMBER', 'sq. ft.', NULL, TRUE),
    (gen_random_uuid(), 'room_type', 'Room type', 'door', 'SELECT', NULL,
        '["ENTIRE_PLACE","PRIVATE_ROOM","SHARED_ROOM"]'::jsonb, TRUE),
    (gen_random_uuid(), 'furnished', 'Furnishing', 'sofa', 'SELECT', NULL, '["Furnished","Semi-furnished","Unfurnished"]'::jsonb, TRUE),
    (gen_random_uuid(), 'floor', 'Floor', 'layers', 'NUMBER', NULL, NULL, TRUE),
    (gen_random_uuid(), 'lift_available', 'Lift available', 'arrows-up-down', 'SELECT', NULL,
        '["Yes","No"]'::jsonb, TRUE),
    (gen_random_uuid(), 'land_area', 'Land area', 'ruler', 'NUMBER', NULL, NULL, TRUE),
    (gen_random_uuid(), 'land_unit', 'Land unit', 'scale', 'SELECT', NULL,
        '["Ropani","Aana","Kattha","Dhur","Sq. Ft."]'::jsonb, TRUE),
    (gen_random_uuid(), 'road_width_ft', 'Road width', 'road', 'NUMBER', 'ft', NULL, TRUE),
    (gen_random_uuid(), 'facing', 'Facing', 'compass', 'SELECT', NULL,
        '["North","South","East","West","North-East","North-West","South-East","South-West"]'::jsonb, TRUE)
ON CONFLICT (code) DO NOTHING;

-- 6. Link specifications to listing types (required + highlight flags).
INSERT INTO listing_type_specifications (id, listing_type_id, specification_id, required, highlight, display_order)
SELECT gen_random_uuid(), lt.id, s.id, v.required, v.highlight, v.display_order
FROM (VALUES
    ('FLAT_APARTMENT', 'bedrooms', TRUE, TRUE, 1),
    ('FLAT_APARTMENT', 'bathrooms', TRUE, TRUE, 2),
    ('FLAT_APARTMENT', 'area_sqft', FALSE, TRUE, 3),
    ('FLAT_APARTMENT', 'furnished', FALSE, FALSE, 4),
    ('FLAT_APARTMENT', 'lift_available', FALSE, FALSE, 5),
    ('ROOM', 'max_guests', TRUE, TRUE, 1),
    ('ROOM', 'bathrooms', TRUE, TRUE, 2),
    ('ROOM', 'beds', FALSE, FALSE, 3),
    ('ROOM', 'room_type', FALSE, FALSE, 4),
    ('ROOM', 'furnished', FALSE, FALSE, 5),
    ('HOSTEL', 'beds', TRUE, TRUE, 1),
    ('HOSTEL', 'bathrooms', TRUE, TRUE, 2),
    ('HOSTEL', 'max_guests', FALSE, FALSE, 3),
    ('HOUSE', 'bedrooms', TRUE, TRUE, 1),
    ('HOUSE', 'bathrooms', TRUE, TRUE, 2),
    ('HOUSE', 'area_sqft', FALSE, TRUE, 3),
    ('LAND', 'land_area', TRUE, TRUE, 1),
    ('LAND', 'land_unit', TRUE, TRUE, 2),
    ('LAND', 'road_width_ft', FALSE, FALSE, 3),
    ('LAND', 'facing', FALSE, FALSE, 4),
    ('SHUTTER', 'area_sqft', TRUE, TRUE, 1),
    ('SHUTTER', 'floor', FALSE, FALSE, 2),
    ('SHUTTER', 'road_width_ft', FALSE, FALSE, 3),
    ('WAREHOUSE', 'area_sqft', TRUE, TRUE, 1),
    ('WAREHOUSE', 'road_width_ft', FALSE, FALSE, 2),
    ('BUILDING', 'floor', TRUE, TRUE, 1),
    ('BUILDING', 'area_sqft', FALSE, TRUE, 2)
) AS v(type_code, spec_code, required, highlight, display_order)
JOIN listing_types lt ON lt.code = v.type_code
JOIN specifications s ON s.code = v.spec_code
ON CONFLICT (listing_type_id, specification_id) DO NOTHING;

-- 8. Backfill existing listing from deprecated residential columns.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name = 'listing' AND column_name = 'property_type'
    ) THEN
        -- 8a. Assign type + purpose first so the backfill knows each listing's allowed specs.
        UPDATE listing l
        SET purpose = 'FOR_RENT',
            listing_type_id = CASE
                WHEN l.property_type::text = 'ROOM' THEN (SELECT id FROM listing_types WHERE code = 'ROOM')
                WHEN l.property_type::text = 'HOUSE' THEN (SELECT id FROM listing_types WHERE code = 'HOUSE')
                WHEN l.property_type::text = 'SHUTTER' THEN (SELECT id FROM listing_types WHERE code = 'SHUTTER')
                ELSE (SELECT id FROM listing_types WHERE code = 'FLAT_APARTMENT')
            END;

        -- 8b. Only real legacy values that are valid specs for the listing's type go into
        -- specifications. Any other real legacy values are kept under specifications.legacy
        -- so nothing is lost when the deprecated columns are dropped.
        WITH raw AS (
            SELECT l.id,
                   l.listing_type_id,
                   jsonb_strip_nulls(jsonb_build_object(
                       'max_guests', CASE WHEN l.max_guests > 0 THEN l.max_guests END,
                       'bedrooms', CASE WHEN l.bedrooms > 0 THEN l.bedrooms END,
                       'beds', CASE WHEN l.beds > 0 THEN l.beds END,
                       'bathrooms', CASE WHEN l.bathrooms > 0 THEN l.bathrooms END,
                       'area_sqft', CASE WHEN l.area_sqft > 0 THEN l.area_sqft END,
                       'room_type', CASE WHEN l.room_type IS NOT NULL AND l.room_type::text <> ''
                                         THEN l.room_type::text END
                   )) AS legacy_values
            FROM listing l
        ),
        allowed AS (
            SELECT lts.listing_type_id, s.code
            FROM listing_type_specifications lts
            JOIN specifications s ON s.id = lts.specification_id
        ),
        split AS (
            SELECT r.id,
                   COALESCE((
                       SELECT jsonb_object_agg(e.key, e.value)
                       FROM jsonb_each(r.legacy_values) e
                       JOIN allowed a ON a.listing_type_id = r.listing_type_id AND a.code = e.key
                   ), '{}'::jsonb) AS matched,
                   COALESCE(r.legacy_values - ARRAY(
                       SELECT a.code FROM allowed a WHERE a.listing_type_id = r.listing_type_id
                   ), '{}'::jsonb) AS unmatched
            FROM raw r
        )
        UPDATE listing l
        SET specifications = s.matched
            || CASE WHEN s.unmatched = '{}'::jsonb THEN '{}'::jsonb
                    ELSE jsonb_build_object('legacy', s.unmatched) END
        FROM split s
        WHERE l.id = s.id;
    END IF;
END $$;

UPDATE listing SET listing_type_id = (SELECT id FROM listing_types WHERE code = 'FLAT_APARTMENT')
WHERE listing_type_id IS NULL;

ALTER TABLE listing ALTER COLUMN listing_type_id SET NOT NULL;

-- 9. Drop deprecated residential columns.
ALTER TABLE listing
    DROP COLUMN IF EXISTS property_type,
    DROP COLUMN IF EXISTS room_type,
    DROP COLUMN IF EXISTS max_guests,
    DROP COLUMN IF EXISTS bedrooms,
    DROP COLUMN IF EXISTS beds,
    DROP COLUMN IF EXISTS bathrooms,
    DROP COLUMN IF EXISTS area_sqft;
