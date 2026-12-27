-- Shilp Phase 2: multi-user foundation.
-- Flyway is still DISABLED (spring.flyway.enabled=false) and Hibernate
-- ddl-auto=update evolves dev schemas. Do NOT enable Flyway against an
-- existing production database until: (1) a verified backup exists,
-- (2) the existing schema is baselined (flyway baseline) or V1-V8 are
-- confirmed applied with matching checksums (see DATABASE_ARCHITECTURE.md
-- for the duplicate-V5 history), and (3) ddl-auto is switched to validate.
-- This migration is written idempotently (IF NOT EXISTS) so it is safe to
-- apply manually once, and safe under Flyway on a fresh database.

CREATE TABLE IF NOT EXISTS users (
    id UUID PRIMARY KEY,
    username VARCHAR(30) NOT NULL,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(150),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    email_verified_at TIMESTAMPTZ,
    last_login_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- Case-insensitive uniqueness (values are also stored lower-cased by the app).
CREATE UNIQUE INDEX IF NOT EXISTS ux_users_username_lower ON users (lower(username));
CREATE UNIQUE INDEX IF NOT EXISTS ux_users_email_lower ON users (lower(email));

CREATE TABLE IF NOT EXISTS user_roles (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id UUID NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, role_id)
);

-- Seed platform roles (ids generated; name is the stable key).
INSERT INTO roles (id, name, description, created_at, updated_at)
SELECT gen_random_uuid(), 'ROLE_USER', 'Shilp platform user', now(), now()
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'ROLE_USER');
INSERT INTO roles (id, name, description, created_at, updated_at)
SELECT gen_random_uuid(), 'ROLE_STAFF', 'Limited support staff (designed, not yet granted)', now(), now()
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'ROLE_STAFF');
INSERT INTO roles (id, name, description, created_at, updated_at)
SELECT gen_random_uuid(), 'ROLE_SUPER_ADMIN', 'Platform owner', now(), now()
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'ROLE_SUPER_ADMIN');

CREATE TABLE IF NOT EXISTS refresh_tokens (
    id UUID PRIMARY KEY,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    user_id UUID REFERENCES users(id) ON DELETE CASCADE,
    admin_user_id UUID REFERENCES admin_users(id) ON DELETE CASCADE,
    family_id UUID NOT NULL,
    replaced_by_id UUID,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_refresh_token_one_principal CHECK (
        (user_id IS NOT NULL AND admin_user_id IS NULL) OR
        (user_id IS NULL AND admin_user_id IS NOT NULL))
);
CREATE INDEX IF NOT EXISTS ix_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX IF NOT EXISTS ix_refresh_tokens_user ON refresh_tokens (user_id);
CREATE INDEX IF NOT EXISTS ix_refresh_tokens_admin ON refresh_tokens (admin_user_id);

CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id UUID PRIMARY KEY,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_password_reset_user ON password_reset_tokens (user_id);

CREATE TABLE IF NOT EXISTS email_verification_tokens (
    id UUID PRIMARY KEY,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_email_verification_user ON email_verification_tokens (user_id);

-- Ownership: nullable owner_id on content tables. NULL = legacy
-- platform-owner content (the original single-user portfolio), which the
-- public site and admin CMS continue to manage. Backfill strategy: when
-- Raviranjan's own Shilp user account is created (Phase 3 onboarding),
-- run a one-off, reviewed UPDATE setting owner_id to that user for the
-- legacy rows he wants under his account; until then NULL keeps every
-- existing public/admin flow working unchanged. New user content always
-- sets owner_id from the authenticated principal.
DO $$
DECLARE t TEXT;
BEGIN
  FOREACH t IN ARRAY ARRAY[
    'profiles','projects','experiences','education','skills','skill_categories',
    'achievements','certifications','articles','research','lab_experiments',
    'dsa_problems','dsa_notes','contribution_stories','contact_inquiries',
    'integration_accounts','notifications','developer_activities',
    'homepage_sections','analytics_events','audit_logs'
  ] LOOP
    EXECUTE format('ALTER TABLE %I ADD COLUMN IF NOT EXISTS owner_id UUID', t);
    EXECUTE format('CREATE INDEX IF NOT EXISTS ix_%s_owner ON %I (owner_id)', t, t);
  END LOOP;
END $$;

-- One profile per user.
CREATE UNIQUE INDEX IF NOT EXISTS ux_profiles_owner
    ON profiles (owner_id) WHERE owner_id IS NOT NULL;
-- Project slug unique per owner; legacy NULL-owner rows keep slug uniqueness
-- among themselves via the partial index. The old global slug unique
-- constraint (Hibernate-generated name) must be dropped manually if present
-- before two users can reuse a slug; see DATABASE_ARCHITECTURE.md.
CREATE UNIQUE INDEX IF NOT EXISTS ux_projects_owner_slug
    ON projects (owner_id, slug) WHERE owner_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_projects_legacy_slug
    ON projects (slug) WHERE owner_id IS NULL;
