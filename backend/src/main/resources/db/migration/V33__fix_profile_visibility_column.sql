-- Fix: profiles.profile_visibility missing live.
-- Root cause: Flyway disabled; Hibernate ddl-auto=update tried
-- ADD COLUMN profile_visibility VARCHAR(20) NOT NULL with no DB
-- default, which Postgres rejects on a populated table. Hibernate
-- logs and continues, so the app booted with the column absent and
-- every profile query failed. The entity now carries
-- columnDefinition with DEFAULT 'PUBLIC' and DatabaseSeeder ensures
-- this column (plus all V22-V32 added columns) at startup, so this
-- file is belt-and-braces for manual runs. Idempotent.
ALTER TABLE profiles ADD COLUMN IF NOT EXISTS cover_image_url VARCHAR(1000);
ALTER TABLE profiles ADD COLUMN IF NOT EXISTS profile_visibility VARCHAR(20)
  NOT NULL DEFAULT 'PUBLIC';
UPDATE profiles SET profile_visibility = 'PUBLIC'
  WHERE profile_visibility IS NULL;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'ck_profiles_profile_visibility') THEN
    ALTER TABLE profiles ADD CONSTRAINT ck_profiles_profile_visibility
      CHECK (profile_visibility IN ('PUBLIC', 'PRIVATE'));
  END IF;
END $$;
ALTER TABLE portfolios ADD COLUMN IF NOT EXISTS content_version BIGINT
  NOT NULL DEFAULT 0;
UPDATE portfolios SET content_version = 0 WHERE content_version IS NULL;
