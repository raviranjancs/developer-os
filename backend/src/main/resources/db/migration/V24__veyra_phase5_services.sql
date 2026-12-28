-- VEYRA Phase 5 (services): public search indexes, notification
-- preferences, email outbox, no-IP analytics beacon.
--
-- Flyway is DISABLED; Hibernate ddl-auto=update creates the new tables
-- from entities and the app works before this file runs. Apply
-- manually after a backup:
--   psql "$DATABASE_URL" -f V24__veyra_phase5_services.sql
-- Every statement is idempotent and safe to re-run; safe under Flyway
-- on a fresh DB (tables referenced below exist from V1/V9/V21/V22).
--
-- Search queries themselves are portable JPQL lower(...) LIKE (they run
-- unchanged on H2 in tests). The pg_trgm GIN indexes below accelerate
-- those LIKE '%term%' predicates on Postgres; the to_tsvector GIN
-- indexes support full-text ranking if/when queries move to FTS.
-- Neither is required for correctness.

-- ---- notification preferences (absent row = in-app ON, email OFF) ----
CREATE TABLE IF NOT EXISTS notification_preferences (
  user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  category VARCHAR(30) NOT NULL
    CHECK (category IN ('CONTACT','ORGANIZATION','PUBLISH','ACCOUNT',
                        'SOCIAL','BILLING','SYSTEM')),
  in_app_enabled BOOLEAN NOT NULL DEFAULT TRUE,
  email_enabled BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (user_id, category));

-- ---- email outbox (queued mail; dispatched only when a mail
--      provider is configured, otherwise rows stay PENDING) ----
CREATE TABLE IF NOT EXISTS email_outbox (
  id UUID PRIMARY KEY,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  user_id UUID REFERENCES users(id) ON DELETE CASCADE,
  recipient_email VARCHAR(255) NOT NULL,
  subject VARCHAR(300) NOT NULL,
  body_text TEXT NOT NULL,
  body_html TEXT,
  category VARCHAR(50),
  dedupe_key VARCHAR(200),
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
    CHECK (status IN ('PENDING','SENDING','SENT','FAILED')),
  attempts INT NOT NULL DEFAULT 0 CHECK (attempts >= 0),
  next_attempt_at TIMESTAMPTZ,
  sent_at TIMESTAMPTZ,
  last_error VARCHAR(500));
CREATE UNIQUE INDEX IF NOT EXISTS ux_email_outbox_dedupe_key
  ON email_outbox (dedupe_key) WHERE dedupe_key IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_email_outbox_due
  ON email_outbox (status, next_attempt_at);
CREATE INDEX IF NOT EXISTS idx_email_outbox_user
  ON email_outbox (user_id, created_at);

-- ---- analytics beacon: no IP stored (ip_hash becomes nullable;
--      legacy page-view rows keep their existing hash) ----
ALTER TABLE analytics_events ALTER COLUMN ip_hash DROP NOT NULL;
CREATE INDEX IF NOT EXISTS idx_analytics_owner_event_created
  ON analytics_events (owner_id, event_type, created_at);

-- ---- FK/check guards for ddl-auto-created tables ----
-- (no-ops when the CREATE TABLEs above ran first)
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'fk_notification_preferences_user') THEN
    ALTER TABLE notification_preferences
      ADD CONSTRAINT fk_notification_preferences_user
      FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'ck_notification_preferences_category') THEN
    ALTER TABLE notification_preferences
      ADD CONSTRAINT ck_notification_preferences_category
      CHECK (category IN ('CONTACT','ORGANIZATION','PUBLISH','ACCOUNT',
                          'SOCIAL','BILLING','SYSTEM'));
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'fk_email_outbox_user') THEN
    ALTER TABLE email_outbox ADD CONSTRAINT fk_email_outbox_user
      FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'ck_email_outbox_status') THEN
    ALTER TABLE email_outbox ADD CONSTRAINT ck_email_outbox_status
      CHECK (status IN ('PENDING','SENDING','SENT','FAILED'));
  END IF;
END $$;

-- ---- search support indexes (visibility/status predicates) ----
CREATE INDEX IF NOT EXISTS idx_profiles_owner_visibility
  ON profiles (owner_id, profile_visibility);
CREATE INDEX IF NOT EXISTS idx_organizations_visibility_name
  ON organizations (visibility, lower(name));
CREATE INDEX IF NOT EXISTS idx_projects_status_created
  ON projects (status, created_at DESC) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_articles_status_created
  ON articles (status, created_at DESC) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_social_posts_visibility_created_live
  ON social_posts (visibility, created_at DESC) WHERE deleted_at IS NULL;

-- ---- full-text (FTS) GIN indexes ----
CREATE INDEX IF NOT EXISTS idx_users_fts ON users USING gin
  (to_tsvector('simple',
     coalesce(username, '') || ' ' || coalesce(display_name, '')));
CREATE INDEX IF NOT EXISTS idx_profiles_fts ON profiles USING gin
  (to_tsvector('simple',
     coalesce(full_name, '') || ' ' || coalesce(headline, '') || ' '
     || coalesce(bio, '') || ' ' || coalesce(location, '')));
CREATE INDEX IF NOT EXISTS idx_organizations_fts ON organizations USING gin
  (to_tsvector('simple',
     coalesce(name, '') || ' ' || coalesce(slug, '') || ' '
     || coalesce(description, '') || ' ' || coalesce(location, '')));
CREATE INDEX IF NOT EXISTS idx_projects_fts ON projects USING gin
  (to_tsvector('simple',
     coalesce(title, '') || ' ' || coalesce(slug, '') || ' '
     || coalesce(short_summary, '') || ' ' || coalesce(category, '')));
CREATE INDEX IF NOT EXISTS idx_articles_fts ON articles USING gin
  (to_tsvector('simple',
     coalesce(title, '') || ' ' || coalesce(slug, '') || ' '
     || coalesce(summary, '')));
CREATE INDEX IF NOT EXISTS idx_social_posts_fts ON social_posts USING gin
  (to_tsvector('simple', coalesce(body, '')));

-- ---- trigram indexes for LIKE '%term%' (optional acceleration) ----
-- Extension creation may need privileges the app role does not have
-- (e.g. some managed Postgres); failure here must not block the rest
-- of the migration, so it is best-effort with a NOTICE.
DO $$ BEGIN
  CREATE EXTENSION IF NOT EXISTS pg_trgm;
EXCEPTION WHEN insufficient_privilege OR feature_not_supported THEN
  RAISE NOTICE 'pg_trgm not created (insufficient privilege); '
               'search still works via sequential LIKE scans';
END $$;

DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'pg_trgm') THEN
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_users_username_trgm '
         || 'ON users USING gin (lower(username) gin_trgm_ops)';
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_users_display_name_trgm '
         || 'ON users USING gin (lower(coalesce(display_name, '''')) gin_trgm_ops)';
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_profiles_full_name_trgm '
         || 'ON profiles USING gin (lower(full_name) gin_trgm_ops)';
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_profiles_headline_trgm '
         || 'ON profiles USING gin (lower(headline) gin_trgm_ops)';
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_organizations_name_trgm '
         || 'ON organizations USING gin (lower(name) gin_trgm_ops)';
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_organizations_slug_trgm '
         || 'ON organizations USING gin (lower(slug) gin_trgm_ops)';
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_projects_title_trgm '
         || 'ON projects USING gin (lower(title) gin_trgm_ops)';
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_projects_slug_trgm '
         || 'ON projects USING gin (lower(slug) gin_trgm_ops)';
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_articles_title_trgm '
         || 'ON articles USING gin (lower(title) gin_trgm_ops)';
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_articles_slug_trgm '
         || 'ON articles USING gin (lower(slug) gin_trgm_ops)';
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_social_posts_body_trgm '
         || 'ON social_posts USING gin (lower(coalesce(body, '''')) gin_trgm_ops)';
  ELSE
    RAISE NOTICE 'pg_trgm unavailable; trigram indexes skipped';
  END IF;
END $$;
