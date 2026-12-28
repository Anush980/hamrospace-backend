-- Idempotent PostgreSQL DDL for recent HamroSpace backend updates

-- 1. Profile WhatsApp number
ALTER TABLE profiles
    ADD COLUMN IF NOT EXISTS whatsapp_number VARCHAR(255);

-- 2. Listing negotiable flag
ALTER TABLE listing
    ADD COLUMN IF NOT EXISTS negotiable BOOLEAN NOT NULL DEFAULT FALSE;

-- 3. Booking negotiation prices
ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS offered_price NUMERIC(12, 2),
    ADD COLUMN IF NOT EXISTS counter_price NUMERIC(12, 2);

-- 4. Home service rejection reason
ALTER TABLE home_services
    ADD COLUMN IF NOT EXISTS rejection_reason VARCHAR(1000);

-- 5. Home service offering templates (admin-managed predefined chips)
CREATE TABLE IF NOT EXISTS home_service_templates (
    id UUID PRIMARY KEY,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMP WITH TIME ZONE,
    category_id UUID NOT NULL REFERENCES service_categories(id),
    name VARCHAR(120) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX IF NOT EXISTS idx_home_service_templates_category
    ON home_service_templates(category_id)
    WHERE deleted_at IS NULL;

-- 6. Booking snapshot fields (confirmed booking details must not drift with listing edits)
ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS security_deposit_amount NUMERIC(12, 2),
    ADD COLUMN IF NOT EXISTS listing_title_snapshot VARCHAR(255),
    ADD COLUMN IF NOT EXISTS listing_address_snapshot VARCHAR(255),
    ADD COLUMN IF NOT EXISTS listing_latitude_snapshot DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS listing_longitude_snapshot DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS owner_name_snapshot VARCHAR(255),
    ADD COLUMN IF NOT EXISTS owner_phone_snapshot VARCHAR(255),
    ADD COLUMN IF NOT EXISTS owner_whatsapp_snapshot VARCHAR(255);

-- 7. Promotional notification audience (exclude SINGLE_USER from public feed)
ALTER TABLE notifications
    ADD COLUMN IF NOT EXISTS audience VARCHAR(20);

-- 8. Profile address type (persisted profile preference)
ALTER TABLE profiles
    ADD COLUMN IF NOT EXISTS address_type VARCHAR(50);

-- 9. Listing create idempotency (optional Idempotency-Key per host)
ALTER TABLE listing
    ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(255),
    ADD COLUMN IF NOT EXISTS idempotency_request_hash VARCHAR(64);

CREATE UNIQUE INDEX IF NOT EXISTS uq_listing_host_idempotency_key
    ON listing (host_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
