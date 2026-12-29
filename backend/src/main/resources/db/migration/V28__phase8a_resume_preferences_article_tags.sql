-- Phase 8A (studios): resume preferences per user + portfolio, and
-- article tag/public-lookup indexes.
--
-- Flyway is DISABLED; Hibernate ddl-auto=update creates
-- resume_preferences from the entity and the app works before this
-- file runs. Apply manually after a Neon backup:
--   psql "$DATABASE_URL" -f V28__phase8a_resume_preferences_article_tags.sql
-- Every statement is idempotent and safe to re-run.

-- ---- resume preferences (absent row = classic template, default
--      section order, nothing hidden) ----
-- portfolio_id is nullable for a legacy/default row created before a
-- portfolio row existed; the service adopts it into the default
-- portfolio on the next write. Note the unique constraint does not
-- dedupe NULL-portfolio rows in Postgres; the service only ever
-- writes one (owner-scoped lookup before insert).
CREATE TABLE IF NOT EXISTS resume_preferences (
  id UUID PRIMARY KEY,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  owner_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  portfolio_id UUID REFERENCES portfolios(id) ON DELETE CASCADE,
  template VARCHAR(30) NOT NULL DEFAULT 'classic'
    CHECK (template IN ('classic','modern','minimal')),
  section_order VARCHAR(200) NOT NULL,
  hidden_sections VARCHAR(200) NOT NULL DEFAULT '',
  CONSTRAINT ux_resume_preferences_owner_portfolio
    UNIQUE (owner_id, portfolio_id));
CREATE INDEX IF NOT EXISTS idx_resume_preferences_owner
  ON resume_preferences (owner_id);

-- ---- FK/check guards for a ddl-auto-created table ----
-- (no-ops when the CREATE TABLE above ran first)
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'fk_resume_preferences_owner') THEN
    ALTER TABLE resume_preferences
      ADD CONSTRAINT fk_resume_preferences_owner
      FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'fk_resume_preferences_portfolio') THEN
    ALTER TABLE resume_preferences
      ADD CONSTRAINT fk_resume_preferences_portfolio
      FOREIGN KEY (portfolio_id) REFERENCES portfolios(id) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'ck_resume_preferences_template') THEN
    ALTER TABLE resume_preferences
      ADD CONSTRAINT ck_resume_preferences_template
      CHECK (template IN ('classic','modern','minimal'));
  END IF;
END $$;

-- ---- article tags + public username/slug lookup ----
-- articles.slug stays globally unique (legacy constraint, unchanged);
-- tags are global rows, only the mapping is per-article.
CREATE INDEX IF NOT EXISTS idx_article_tag_mappings_tag
  ON article_tag_mappings (tag_id);
CREATE INDEX IF NOT EXISTS idx_articles_owner_status_slug
  ON articles (owner_id, status, lower(slug)) WHERE deleted_at IS NULL;
