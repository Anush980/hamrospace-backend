-- Migration for PRESERVED databases that were seeded with legacy listing types
-- APARTMENT / FLAT / OTHER. Canonical seed data uses FLAT_APARTMENT and no OTHER.
--
-- Review before running. Wrapped in a transaction; fails (and rolls back) if any
-- listing still uses the legacy OTHER type, because that requires a manual choice.
-- NOT run automatically by the application or by the seeders.

BEGIN;

-- 1. Ensure the canonical FLAT_APARTMENT listing type exists.
INSERT INTO listing_types (id, created_at, updated_at, code, name, icon, allowed_purposes, is_active)
SELECT gen_random_uuid(), NOW(), NOW(), 'FLAT_APARTMENT', 'Flat / Apartment', 'building',
       '["FOR_RENT"]'::jsonb, TRUE
WHERE NOT EXISTS (SELECT 1 FROM listing_types WHERE code = 'FLAT_APARTMENT');

-- 2. Align drifted specification metadata with seed/initial-data.yml.
UPDATE specifications
SET name = 'Furnishing',
    options = '["Furnished","Semi-furnished","Unfurnished"]'::jsonb,
    updated_at = NOW()
WHERE code = 'furnished';

UPDATE specifications
SET unit = NULL,
    updated_at = NOW()
WHERE code = 'land_area';

-- 3. Refuse to proceed if any listing uses legacy OTHER (needs a manual decision).
DO $$
DECLARE
    other_count INTEGER;
BEGIN
    SELECT COUNT(*) INTO other_count
    FROM listing l
    JOIN listing_types lt ON lt.id = l.listing_type_id
    WHERE lt.code = 'OTHER';

    IF other_count > 0 THEN
        RAISE EXCEPTION
            'Cannot migrate automatically: % listing(s) use legacy listing type OTHER; reassign them manually first',
            other_count;
    END IF;
END $$;

-- 4. Reassign listings from legacy APARTMENT / FLAT to canonical FLAT_APARTMENT.
UPDATE listing
SET listing_type_id = (SELECT id FROM listing_types WHERE code = 'FLAT_APARTMENT')
WHERE listing_type_id IN (
    SELECT id FROM listing_types WHERE code IN ('APARTMENT', 'FLAT')
);

-- 5. Ensure canonical type-spec links exist for FLAT_APARTMENT.
INSERT INTO listing_type_specifications
    (id, created_at, updated_at, listing_type_id, specification_id, required, highlight, display_order)
SELECT gen_random_uuid(), NOW(), NOW(), lt.id, s.id, v.required, v.highlight, v.display_order
FROM (VALUES
    ('FLAT_APARTMENT', 'bedrooms', TRUE, TRUE, 1),
    ('FLAT_APARTMENT', 'bathrooms', TRUE, TRUE, 2),
    ('FLAT_APARTMENT', 'area_sqft', FALSE, TRUE, 3),
    ('FLAT_APARTMENT', 'furnished', FALSE, FALSE, 4),
    ('FLAT_APARTMENT', 'lift_available', FALSE, FALSE, 5)
) AS v(type_code, spec_code, required, highlight, display_order)
JOIN listing_types lt ON lt.code = v.type_code
JOIN specifications s ON s.code = v.spec_code
ON CONFLICT (listing_type_id, specification_id) DO NOTHING;

-- 6. Soft-delete legacy types now that no listing references them.
UPDATE listing_types
SET is_active = FALSE,
    deleted_at = COALESCE(deleted_at, NOW()),
    updated_at = NOW()
WHERE code IN ('APARTMENT', 'FLAT', 'OTHER');

COMMIT;
