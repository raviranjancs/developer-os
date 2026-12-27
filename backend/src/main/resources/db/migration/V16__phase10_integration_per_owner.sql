-- Shilp Phase 10: integration accounts become per-owner.
--
-- integration_accounts.provider was globally unique (single-user era), so
-- only one row per provider could exist platform-wide: the second Shilp
-- user to connect GitHub / LeetCode / GFG would hit a constraint
-- violation. The entity no longer declares unique=true; this migration
-- drops the old single-column unique constraint (whatever Hibernate named
-- it) and replaces it with a per-owner unique index, keeping uniqueness
-- among legacy NULL-owner rows via a partial index (same pattern as V10).
--
-- Article / lab / research slugs stay globally unique on purpose: the
-- Phase 10 service suffixes slugs until they are globally free, which
-- also keeps the legacy slug lookups unambiguous.
--
-- Flyway is still DISABLED (see V9 header for the preconditions). Apply
-- manually once against an existing database, or let Flyway run it on a
-- fresh database. Until it is applied to an existing database, the old
-- global constraint remains and a second user's integration upsert for a
-- provider that already has a row will be rejected by the database.
-- Idempotent: safe to run more than once.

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
          AND rel.relname = 'integration_accounts'
          AND att.attname = 'provider'
          AND array_length(c.conkey, 1) = 1
    LOOP
        EXECUTE format('ALTER TABLE %I DROP CONSTRAINT %I',
                       'integration_accounts', con.conname);
    END LOOP;
END $$;

-- One account per provider per owner; legacy rows unique among themselves.
CREATE UNIQUE INDEX IF NOT EXISTS ux_integration_accounts_owner_provider
    ON integration_accounts (owner_id, provider) WHERE owner_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_integration_accounts_legacy_provider
    ON integration_accounts (provider) WHERE owner_id IS NULL;
