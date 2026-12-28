-- Idempotent PostgreSQL DDL for Android APK releases.
-- Apply before deploying the backend with DDL_AUTO=validate.

CREATE TABLE IF NOT EXISTS app_releases (
    id UUID PRIMARY KEY,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) NOT NULL,
    version_name VARCHAR(100) NOT NULL,
    version_code BIGINT NOT NULL,
    release_notes TEXT,
    file_size_bytes BIGINT NOT NULL,
    sha256 VARCHAR(64) NOT NULL,
    object_key VARCHAR(500) NOT NULL,
    file_name VARCHAR(255),
    certificate_sha256 VARCHAR(64),
    published_at TIMESTAMP WITH TIME ZONE
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_app_releases_version_code
    ON app_releases(version_code)
    WHERE deleted_at IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_app_releases_single_published
    ON app_releases(status)
    WHERE status = 'PUBLISHED' AND deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_app_releases_status
    ON app_releases(status)
    WHERE deleted_at IS NULL;
