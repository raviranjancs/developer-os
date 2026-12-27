-- Shilp Phase 4: public portfolio engine (Showcase publishing).
--
-- Flyway is still DISABLED (see V9 header for the preconditions: backup,
-- baseline, ddl-auto=validate). Hibernate ddl-auto=update creates these
-- tables/columns automatically in dev. Against an existing database,
-- apply this file manually once (psql "$DATABASE_URL" -f V11...sql)
-- after a backup; it is idempotent (IF NOT EXISTS) and safe to re-run,
-- and safe under Flyway on a fresh database once V9 has run.
--
-- Model: one `portfolios` row per user holds publication state;
-- `portfolio_publications` appends an immutable JSON snapshot of the
-- public payload on every publish. The public API serves the latest
-- snapshot only, so draft edits never leak until re-publish.

-- Opt-in public email. Default false: existing profiles stay private.
-- Phone numbers are never exposed by the public API.
ALTER TABLE profiles
    ADD COLUMN IF NOT EXISTS email_public BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE IF NOT EXISTS portfolios (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'PUBLISHED')),
    template_key VARCHAR(100) NOT NULL DEFAULT 'showcase-default',
    published_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- In case Hibernate created the table first without the unique constraint.
CREATE UNIQUE INDEX IF NOT EXISTS ux_portfolios_owner ON portfolios (owner_id);
CREATE INDEX IF NOT EXISTS ix_portfolios_status ON portfolios (status);

CREATE TABLE IF NOT EXISTS portfolio_publications (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    portfolio_id UUID NOT NULL REFERENCES portfolios(id) ON DELETE CASCADE,
    payload TEXT NOT NULL,
    published_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_portfolio_publications_portfolio
    ON portfolio_publications (portfolio_id, published_at DESC);
CREATE INDEX IF NOT EXISTS ix_portfolio_publications_owner
    ON portfolio_publications (owner_id);

-- Owner inbox listing (newest first) and page-view analytics by owner.
CREATE INDEX IF NOT EXISTS ix_contact_inquiries_owner_created
    ON contact_inquiries (owner_id, created_at DESC);
