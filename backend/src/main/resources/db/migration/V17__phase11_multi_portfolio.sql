-- Shilp Phase 11: multiple portfolios per premium user.
--
-- Flyway is still DISABLED. Hibernate ddl-auto=update adds the new
-- nullable columns automatically and the app keeps working before this
-- file runs (service layer backfills name/slug/is_default on access).
-- BUT the old UNIQUE(owner_id) constraint/index blocks a second
-- portfolio row, so apply this file manually to the live DB (after a
-- backup) BEFORE premium users create additional portfolios:
--   psql "$DATABASE_URL" -f V17__phase11_multi_portfolio.sql
-- Idempotent and safe to re-run; safe under Flyway on a fresh DB.

ALTER TABLE portfolios ADD COLUMN IF NOT EXISTS name VARCHAR(120);
ALTER TABLE portfolios ADD COLUMN IF NOT EXISTS slug VARCHAR(60);
ALTER TABLE portfolios ADD COLUMN IF NOT EXISTS is_default BOOLEAN;
ALTER TABLE portfolios ADD COLUMN IF NOT EXISTS theme_accent VARCHAR(30);
ALTER TABLE portfolios ADD COLUMN IF NOT EXISTS theme_mode VARCHAR(20);

-- Backfill existing single portfolio as the default "main" portfolio.
UPDATE portfolios SET slug = 'main' WHERE slug IS NULL;
UPDATE portfolios SET name = 'Main portfolio' WHERE name IS NULL;
UPDATE portfolios SET is_default = TRUE WHERE is_default IS NULL;

-- Drop the one-portfolio-per-owner uniqueness (constraint + index forms).
ALTER TABLE portfolios DROP CONSTRAINT IF EXISTS portfolios_owner_id_key;
DROP INDEX IF EXISTS ux_portfolios_owner;

-- One slug per owner; at most one default per owner.
CREATE UNIQUE INDEX IF NOT EXISTS ux_portfolios_owner_slug
    ON portfolios (owner_id, slug);
CREATE UNIQUE INDEX IF NOT EXISTS ux_portfolios_owner_default
    ON portfolios (owner_id) WHERE is_default = TRUE;
CREATE INDEX IF NOT EXISTS ix_portfolios_owner ON portfolios (owner_id);
