-- Shilp Phase 13: full-clone functionality (owner-scoped notifications,
-- homepage sections, site settings, per-user AI agent, avatar upload).
--
-- Flyway is still DISABLED (see V9 header for the preconditions).
-- Hibernate ddl-auto=update adds the new nullable columns automatically
-- and the app keeps working BEFORE this file runs:
--   * homepage_sections.section_key / site_settings.setting_key were
--     globally unique (single-user era). Owner rows written by
--     MeSiteService store the key suffixed with the owner id
--     ("HERO#<ownerId>", "siteTitle#<ownerId>"), so they cannot collide
--     with legacy rows or other owners under the old global constraint.
--     The API only ever exposes the canonical key.
--   * profiles.avatar_url holds a data URL after an avatar upload.
--     Until this file widens the column to TEXT, an upload against a
--     pre-V18 database whose avatar_url is still VARCHAR(500) will be
--     rejected by the database — apply this file before enabling
--     avatar uploads in production.
--
-- Apply manually once against an existing database (after a backup):
--   psql "$DATABASE_URL" -f V18__phase13_full_clone_functionality.sql
-- Idempotent and safe to re-run; safe under Flyway on a fresh DB.

-- ------------------------------------------------------------------
-- New owner columns (Hibernate also adds these via ddl-auto=update).
-- ------------------------------------------------------------------
ALTER TABLE site_settings     ADD COLUMN IF NOT EXISTS owner_id UUID;
ALTER TABLE ai_configurations ADD COLUMN IF NOT EXISTS owner_id UUID;
ALTER TABLE ai_query_logs     ADD COLUMN IF NOT EXISTS owner_id UUID;
CREATE INDEX IF NOT EXISTS ix_site_settings_owner     ON site_settings (owner_id);
CREATE INDEX IF NOT EXISTS ix_ai_configurations_owner ON ai_configurations (owner_id);
CREATE INDEX IF NOT EXISTS ix_ai_query_logs_owner     ON ai_query_logs (owner_id);
CREATE INDEX IF NOT EXISTS ix_notifications_owner     ON notifications (owner_id);
CREATE INDEX IF NOT EXISTS ix_homepage_sections_owner ON homepage_sections (owner_id);
CREATE INDEX IF NOT EXISTS ix_audit_logs_owner        ON audit_logs (owner_id);

-- One AI configuration per owner; legacy NULL-owner row unaffected.
CREATE UNIQUE INDEX IF NOT EXISTS ux_ai_configurations_owner
    ON ai_configurations (owner_id) WHERE owner_id IS NOT NULL;

-- ------------------------------------------------------------------
-- homepage_sections: global section_key unique -> per-owner unique.
-- Owner rows keep their "#<ownerId>" key suffix (see header); the
-- composite index is belt-and-braces and lets a future cleanup strip
-- the suffix. Legacy NULL-owner rows stay unique among themselves.
-- ------------------------------------------------------------------
ALTER TABLE homepage_sections
    ALTER COLUMN section_key TYPE VARCHAR(100);

DO $$
DECLARE
    con RECORD;
BEGIN
    FOR con IN
        SELECT c.conname
        FROM pg_constraint c
        JOIN pg_class rel ON rel.oid = c.conrelid
        JOIN pg_attribute att ON att.attrelid = rel.oid
            AND att.attnum = ANY (c.conkey)
        WHERE c.contype = 'u'
          AND rel.relname = 'homepage_sections'
          AND att.attname = 'section_key'
          AND array_length(c.conkey, 1) = 1
    LOOP
        EXECUTE format('ALTER TABLE %I DROP CONSTRAINT %I',
                       'homepage_sections', con.conname);
    END LOOP;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS ux_homepage_sections_owner_key
    ON homepage_sections (owner_id, section_key) WHERE owner_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_homepage_sections_legacy_key
    ON homepage_sections (section_key) WHERE owner_id IS NULL;

-- ------------------------------------------------------------------
-- site_settings: global setting_key unique -> per-owner unique.
-- Same suffixing note as homepage_sections.
-- ------------------------------------------------------------------
DO $$
DECLARE
    con RECORD;
BEGIN
    FOR con IN
        SELECT c.conname
        FROM pg_constraint c
        JOIN pg_class rel ON rel.oid = c.conrelid
        JOIN pg_attribute att ON att.attrelid = rel.oid
            AND att.attnum = ANY (c.conkey)
        WHERE c.contype = 'u'
          AND rel.relname = 'site_settings'
          AND att.attname = 'setting_key'
          AND array_length(c.conkey, 1) = 1
    LOOP
        EXECUTE format('ALTER TABLE %I DROP CONSTRAINT %I',
                       'site_settings', con.conname);
    END LOOP;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS ux_site_settings_owner_key
    ON site_settings (owner_id, setting_key) WHERE owner_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_site_settings_legacy_key
    ON site_settings (setting_key) WHERE owner_id IS NULL;

-- ------------------------------------------------------------------
-- Avatar upload: profiles.avatar_url may hold a base64 data URL
-- (image up to 2MB). Widen VARCHAR(500) to TEXT.
-- ------------------------------------------------------------------
ALTER TABLE profiles ALTER COLUMN avatar_url TYPE TEXT;
