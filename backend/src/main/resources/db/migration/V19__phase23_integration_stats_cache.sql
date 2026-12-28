-- Phase 23: owner-scoped integration stats cache + contact company.
--
-- Flyway is disabled in this deployment (spring.flyway.enabled=false)
-- and Hibernate ddl-auto=update creates/extends these tables from the
-- entities. This file is the equivalent DDL for manual application
-- (e.g. Neon SQL editor) or a future Flyway-enabled setup. Every
-- statement is idempotent.

CREATE TABLE IF NOT EXISTS integration_stats_cache (
    id         UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    owner_id   UUID        NOT NULL,
    provider   VARCHAR(50) NOT NULL,
    username   VARCHAR(150) NOT NULL,
    payload    TEXT        NOT NULL,
    fetched_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ux_integration_stats_cache_owner_provider
        UNIQUE (owner_id, provider)
);

CREATE INDEX IF NOT EXISTS ix_integration_stats_cache_owner
    ON integration_stats_cache (owner_id);

-- Optional sender company on contact inquiries. The column already
-- exists since V1 / the ContactInquiry entity; this only backfills
-- databases created without it.
ALTER TABLE contact_inquiries
    ADD COLUMN IF NOT EXISTS company VARCHAR(150);
