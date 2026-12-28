-- VEYRA Phase 2: organizations, memberships, invites + profile
-- cover/visibility. Flyway disabled; ddl-auto=update creates tables
-- from entities, so every statement here is idempotent and the DO
-- blocks add FK/check constraints when ddl-auto created the tables
-- first (plain UUID columns, no FKs). Safe to run repeatedly.

-- ---- profile cover + privacy (headline already exists) ----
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

-- ---- organizations ----
CREATE TABLE IF NOT EXISTS organizations (
  id UUID PRIMARY KEY,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  slug VARCHAR(60) NOT NULL,
  name VARCHAR(200) NOT NULL,
  description TEXT,
  logo_url VARCHAR(1000),
  cover_image_url VARCHAR(1000),
  website_url VARCHAR(1000),
  location VARCHAR(150),
  email VARCHAR(255),
  visibility VARCHAR(20) NOT NULL DEFAULT 'PUBLIC'
    CHECK (visibility IN ('PUBLIC', 'PRIVATE')),
  created_by_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE);
CREATE UNIQUE INDEX IF NOT EXISTS ux_organizations_slug
  ON organizations (slug);
CREATE INDEX IF NOT EXISTS idx_organizations_visibility
  ON organizations (visibility);
CREATE INDEX IF NOT EXISTS idx_organizations_created_by
  ON organizations (created_by_id);

-- ---- memberships ----
CREATE TABLE IF NOT EXISTS organization_members (
  id UUID PRIMARY KEY,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  organization_id UUID NOT NULL
    REFERENCES organizations(id) ON DELETE CASCADE,
  user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  role VARCHAR(20) NOT NULL
    CHECK (role IN ('OWNER', 'ADMIN', 'EDITOR', 'MEMBER', 'VIEWER')));
CREATE UNIQUE INDEX IF NOT EXISTS ux_org_member_pair
  ON organization_members (organization_id, user_id);
CREATE INDEX IF NOT EXISTS idx_org_members_user
  ON organization_members (user_id);
CREATE INDEX IF NOT EXISTS idx_org_members_org_role
  ON organization_members (organization_id, role);

-- ---- invites (token stored only as SHA-256 hash) ----
CREATE TABLE IF NOT EXISTS organization_invites (
  id UUID PRIMARY KEY,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  organization_id UUID NOT NULL
    REFERENCES organizations(id) ON DELETE CASCADE,
  invited_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  invited_by_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  role VARCHAR(20) NOT NULL
    CHECK (role IN ('ADMIN', 'EDITOR', 'MEMBER', 'VIEWER')),
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
    CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'REVOKED', 'EXPIRED')),
  token_hash VARCHAR(64) NOT NULL,
  expires_at TIMESTAMPTZ NOT NULL,
  responded_at TIMESTAMPTZ);
CREATE UNIQUE INDEX IF NOT EXISTS ux_org_invite_token_hash
  ON organization_invites (token_hash);
-- At most one live invite per (org, user); service expires stale rows
-- before inserting so this never blocks a legitimate re-invite.
CREATE UNIQUE INDEX IF NOT EXISTS ux_org_invite_pending
  ON organization_invites (organization_id, invited_user_id)
  WHERE status = 'PENDING';
CREATE INDEX IF NOT EXISTS idx_org_invites_invited_user_status
  ON organization_invites (invited_user_id, status);
CREATE INDEX IF NOT EXISTS idx_org_invites_org_status
  ON organization_invites (organization_id, status);

-- ---- FK/check guards for ddl-auto-created tables ----
-- (no-ops when the CREATE TABLEs above ran first)
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'fk_organizations_created_by') THEN
    ALTER TABLE organizations ADD CONSTRAINT fk_organizations_created_by
      FOREIGN KEY (created_by_id) REFERENCES users(id) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'ck_organizations_visibility') THEN
    ALTER TABLE organizations ADD CONSTRAINT ck_organizations_visibility
      CHECK (visibility IN ('PUBLIC', 'PRIVATE'));
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'fk_org_members_organization') THEN
    ALTER TABLE organization_members ADD CONSTRAINT fk_org_members_organization
      FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'fk_org_members_user') THEN
    ALTER TABLE organization_members ADD CONSTRAINT fk_org_members_user
      FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'ck_org_members_role') THEN
    ALTER TABLE organization_members ADD CONSTRAINT ck_org_members_role
      CHECK (role IN ('OWNER', 'ADMIN', 'EDITOR', 'MEMBER', 'VIEWER'));
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'fk_org_invites_organization') THEN
    ALTER TABLE organization_invites ADD CONSTRAINT fk_org_invites_organization
      FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'fk_org_invites_invited_user') THEN
    ALTER TABLE organization_invites ADD CONSTRAINT fk_org_invites_invited_user
      FOREIGN KEY (invited_user_id) REFERENCES users(id) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'fk_org_invites_invited_by') THEN
    ALTER TABLE organization_invites ADD CONSTRAINT fk_org_invites_invited_by
      FOREIGN KEY (invited_by_id) REFERENCES users(id) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'ck_org_invites_role') THEN
    ALTER TABLE organization_invites ADD CONSTRAINT ck_org_invites_role
      CHECK (role IN ('ADMIN', 'EDITOR', 'MEMBER', 'VIEWER'));
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint
                 WHERE conname = 'ck_org_invites_status') THEN
    ALTER TABLE organization_invites ADD CONSTRAINT ck_org_invites_status
      CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'REVOKED', 'EXPIRED'));
  END IF;
END $$;
