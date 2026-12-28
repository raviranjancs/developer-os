-- VEYRA Phase 4 (multi-portfolio content): each portfolio owns its content.
--
-- Flyway is DISABLED; Hibernate ddl-auto=update adds the nullable
-- portfolio_id columns automatically and the app works before this
-- file runs (legacy NULL portfolio_id = default portfolio). Apply
-- manually after a backup to backfill + rescope uniques:
--   psql "$DATABASE_URL" -f V23__veyra_phase4_multi_portfolio_content.sql
-- Idempotent and safe to re-run; safe under Flyway on a fresh DB.
--
-- NOT done here (expand step only): portfolio_id stays nullable, no
-- composite FK (portfolio_id, owner_id); contract step can follow
-- once backfill is verified (zero NULLs for owner-not-null rows).

-- ---- portfolios: soft delete, lock state, content version ----
ALTER TABLE portfolios ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;
ALTER TABLE portfolios ADD COLUMN IF NOT EXISTS content_version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE portfolios ADD COLUMN IF NOT EXISTS status_before_lock VARCHAR(20);
-- Allow LOCKED status (drop old DRAFT/PUBLISHED check, whatever its name).
DO $$ DECLARE c RECORD; BEGIN
  FOR c IN SELECT conname FROM pg_constraint
           WHERE conrelid = 'portfolios'::regclass AND contype = 'c'
             AND pg_get_constraintdef(oid) LIKE '%status%' LOOP
    EXECUTE 'ALTER TABLE portfolios DROP CONSTRAINT ' || quote_ident(c.conname);
  END LOOP;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_portfolios_status') THEN
    ALTER TABLE portfolios ADD CONSTRAINT ck_portfolios_status
      CHECK (status IN ('DRAFT', 'PUBLISHED', 'LOCKED'));
  END IF;
END $$;
-- Slug/default uniqueness only among live portfolios (soft-delete reuse).
DROP INDEX IF EXISTS ux_portfolios_owner_slug;
CREATE UNIQUE INDEX IF NOT EXISTS ux_portfolios_owner_slug_live
    ON portfolios (owner_id, lower(slug)) WHERE deleted_at IS NULL AND slug IS NOT NULL;
DROP INDEX IF EXISTS ux_portfolios_owner_default;
CREATE UNIQUE INDEX IF NOT EXISTS ux_portfolios_owner_default_live
    ON portfolios (owner_id) WHERE is_default = TRUE AND deleted_at IS NULL;


-- ---- portfolio_id on main content tables ----
ALTER TABLE profiles ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_profiles_portfolio ON profiles (portfolio_id);
ALTER TABLE projects ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_projects_portfolio ON projects (portfolio_id);
ALTER TABLE skill_categories ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_skill_categories_portfolio ON skill_categories (portfolio_id);
ALTER TABLE skills ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_skills_portfolio ON skills (portfolio_id);
ALTER TABLE experiences ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_experiences_portfolio ON experiences (portfolio_id);
ALTER TABLE education ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_education_portfolio ON education (portfolio_id);
ALTER TABLE achievements ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_achievements_portfolio ON achievements (portfolio_id);
ALTER TABLE certifications ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_certifications_portfolio ON certifications (portfolio_id);
ALTER TABLE articles ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_articles_portfolio ON articles (portfolio_id);
ALTER TABLE lab_experiments ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_lab_experiments_portfolio ON lab_experiments (portfolio_id);
ALTER TABLE research ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_research_portfolio ON research (portfolio_id);
ALTER TABLE dsa_problems ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_dsa_problems_portfolio ON dsa_problems (portfolio_id);
ALTER TABLE contribution_stories ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_contribution_stories_portfolio ON contribution_stories (portfolio_id);
ALTER TABLE homepage_sections ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_homepage_sections_portfolio ON homepage_sections (portfolio_id);
ALTER TABLE site_settings ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_site_settings_portfolio ON site_settings (portfolio_id);
ALTER TABLE ai_configurations ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_ai_configurations_portfolio ON ai_configurations (portfolio_id);
ALTER TABLE social_links ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_social_links_portfolio ON social_links (portfolio_id);
ALTER TABLE dsa_notes ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_dsa_notes_portfolio ON dsa_notes (portfolio_id);
ALTER TABLE user_avatars ADD COLUMN IF NOT EXISTS portfolio_id UUID;
CREATE INDEX IF NOT EXISTS ix_user_avatars_portfolio ON user_avatars (portfolio_id);

-- ---- ensure a default portfolio for every user who owns content ----
-- (users with no content keep the implicit default; the app creates
-- the row on first publish/write.)
INSERT INTO portfolios (id, owner_id, name, slug, is_default, status,
                        template_key, content_version, created_at, updated_at)
SELECT gen_random_uuid(), u.id, 'Main portfolio', 'main', TRUE, 'DRAFT',
       'showcase-default', 0, now(), now()
FROM users u
WHERE NOT EXISTS (SELECT 1 FROM portfolios p
                  WHERE p.owner_id = u.id AND p.deleted_at IS NULL)
  AND (EXISTS (SELECT 1 FROM profiles pr WHERE pr.owner_id = u.id)
       OR EXISTS (SELECT 1 FROM projects pj WHERE pj.owner_id = u.id));

-- Existing rows without a default flag: earliest live portfolio is default
-- (only when the owner has no default at all).
UPDATE portfolios p SET is_default = TRUE
WHERE p.deleted_at IS NULL AND COALESCE(p.is_default, FALSE) = FALSE
  AND NOT EXISTS (SELECT 1 FROM portfolios d
                  WHERE d.owner_id = p.owner_id AND d.is_default = TRUE
                    AND d.deleted_at IS NULL)
  AND p.id = (SELECT p2.id FROM portfolios p2
              WHERE p2.owner_id = p.owner_id AND p2.deleted_at IS NULL
              ORDER BY p2.created_at ASC, p2.id ASC LIMIT 1);


-- ---- backfill: portfolio_id = owner's default (else earliest live) ----
UPDATE profiles c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE projects c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE skill_categories c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE skills c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE experiences c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE education c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE achievements c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE certifications c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE articles c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE lab_experiments c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE research c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE dsa_problems c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE contribution_stories c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE homepage_sections c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE site_settings c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE ai_configurations c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE dsa_notes c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
UPDATE user_avatars c SET portfolio_id = (
    SELECT p.id FROM portfolios p
    WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL
    ORDER BY COALESCE(p.is_default, FALSE) DESC, p.created_at ASC, p.id ASC
    LIMIT 1)
WHERE c.portfolio_id IS NULL AND c.owner_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM portfolios p
              WHERE p.owner_id = c.owner_id AND p.deleted_at IS NULL);
-- social_links inherit the portfolio of their profile.
UPDATE social_links sl SET portfolio_id = pr.portfolio_id
FROM profiles pr
WHERE sl.profile_id = pr.id AND sl.portfolio_id IS NULL
  AND pr.portfolio_id IS NOT NULL;
-- Legacy NULL-owner rows are intentionally left NULL (not guessed).


-- ---- rescope per-owner uniques to per-portfolio ----
-- Old per-owner uniques would block the same name/slug/key in two
-- portfolios of one user. Replace with portfolio-scoped uniques;
-- legacy NULL-portfolio rows keep uniqueness among themselves via
-- the owner partial indexes where the key is owner-suffixed already.
DROP INDEX IF EXISTS ux_profiles_owner;
CREATE UNIQUE INDEX IF NOT EXISTS ux_profiles_portfolio
    ON profiles (portfolio_id) WHERE portfolio_id IS NOT NULL;
DROP INDEX IF EXISTS ux_projects_owner_slug;
CREATE UNIQUE INDEX IF NOT EXISTS ux_projects_portfolio_slug
    ON projects (portfolio_id, slug) WHERE portfolio_id IS NOT NULL;
DROP INDEX IF EXISTS ux_skills_owner_name;
CREATE UNIQUE INDEX IF NOT EXISTS ux_skills_portfolio_name
    ON skills (portfolio_id, lower(name)) WHERE portfolio_id IS NOT NULL;
DROP INDEX IF EXISTS ux_skill_categories_owner_name;
CREATE UNIQUE INDEX IF NOT EXISTS ux_skill_categories_portfolio_name
    ON skill_categories (portfolio_id, lower(name)) WHERE portfolio_id IS NOT NULL;
DROP INDEX IF EXISTS ux_skill_categories_owner_slug;
CREATE UNIQUE INDEX IF NOT EXISTS ux_skill_categories_portfolio_slug
    ON skill_categories (portfolio_id, slug) WHERE portfolio_id IS NOT NULL;
DROP INDEX IF EXISTS ux_ai_configurations_owner;
CREATE UNIQUE INDEX IF NOT EXISTS ux_ai_configurations_portfolio
    ON ai_configurations (portfolio_id) WHERE portfolio_id IS NOT NULL;
DROP INDEX IF EXISTS ux_homepage_sections_owner_key;
CREATE UNIQUE INDEX IF NOT EXISTS ux_homepage_sections_portfolio_key
    ON homepage_sections (portfolio_id, section_key) WHERE portfolio_id IS NOT NULL;
DROP INDEX IF EXISTS ux_site_settings_owner_key;
CREATE UNIQUE INDEX IF NOT EXISTS ux_site_settings_portfolio_key
    ON site_settings (portfolio_id, setting_key) WHERE portfolio_id IS NOT NULL;
-- user_avatars: drop the one-per-owner unique (constraint or index form).
DO $$ DECLARE c RECORD; BEGIN
  FOR c IN SELECT conname FROM pg_constraint
           WHERE conrelid = 'user_avatars'::regclass AND contype = 'u'
             AND pg_get_constraintdef(oid) LIKE '%owner_id%' LOOP
    EXECUTE 'ALTER TABLE user_avatars DROP CONSTRAINT ' || quote_ident(c.conname);
  END LOOP;
END $$;
DROP INDEX IF EXISTS ux_user_avatars_owner;
CREATE UNIQUE INDEX IF NOT EXISTS ux_user_avatars_portfolio
    ON user_avatars (portfolio_id) WHERE portfolio_id IS NOT NULL;
-- articles/lab/research slugs stay globally unique (public slug
-- lookups); duplicate suffixes copied slugs with -copy instead.
