-- Listing Q&A (questions and host replies)
-- Idempotent PostgreSQL DDL, matching the manual migration style used in this repo
-- (see manual_alter_updates.sql). Apply with: psql -d hamrospace -f listing_questions.sql

CREATE TABLE IF NOT EXISTS listing_questions (
    id                UUID PRIMARY KEY,
    listing_id        UUID NOT NULL REFERENCES listing (id),
    author_id         UUID NOT NULL REFERENCES users (id),
    question_text     TEXT NOT NULL,
    reply_text        TEXT,
    replied_by        UUID REFERENCES users (id),
    replied_at        TIMESTAMP WITH TIME ZONE,
    -- Audit trail: who removed the host reply (question stays published).
    reply_deleted_at  TIMESTAMP WITH TIME ZONE,
    reply_deleted_by  UUID REFERENCES users (id),
    -- Soft delete + audit trail for the question itself (author or admin).
    deleted_at        TIMESTAMP WITH TIME ZONE,
    deleted_by        UUID REFERENCES users (id),
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

-- Pagination / filter indexes. Partial indexes keep soft-deleted rows cheap to skip.
CREATE INDEX IF NOT EXISTS idx_listing_questions_listing_created
    ON listing_questions (listing_id, created_at DESC)
    WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_listing_questions_listing
    ON listing_questions (listing_id);

CREATE INDEX IF NOT EXISTS idx_listing_questions_author
    ON listing_questions (author_id);

CREATE INDEX IF NOT EXISTS idx_listing_questions_created_at
    ON listing_questions (created_at);
