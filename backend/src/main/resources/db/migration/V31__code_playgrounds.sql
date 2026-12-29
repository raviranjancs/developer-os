-- Code Playground. Flyway disabled; ddl-auto creates table.
-- Apply manually after Neon backup. Idempotent.
CREATE TABLE IF NOT EXISTS code_playgrounds (
 id UUID PRIMARY KEY, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 owner_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 title VARCHAR(160) NOT NULL, language VARCHAR(40) NOT NULL,
 code TEXT NOT NULL, stdin TEXT,
 visibility VARCHAR(10) NOT NULL DEFAULT 'PRIVATE',
 share_slug VARCHAR(32) NOT NULL, deleted_at TIMESTAMPTZ,
 CONSTRAINT ck_playground_code_size CHECK (char_length(code) <= 100000),
 CONSTRAINT ck_playground_stdin_size CHECK (stdin IS NULL OR char_length(stdin) <= 10000),
 CONSTRAINT ck_playground_visibility CHECK (visibility IN ('PUBLIC','PRIVATE')),
 CONSTRAINT ck_playground_language CHECK (language IN
  ('java','python','javascript','typescript','rust','go','cpp','c')));
CREATE UNIQUE INDEX IF NOT EXISTS uq_code_playgrounds_share_slug ON code_playgrounds(share_slug);
CREATE INDEX IF NOT EXISTS idx_code_playgrounds_owner_updated
 ON code_playgrounds(owner_id, updated_at DESC) WHERE deleted_at IS NULL;
DO $$ BEGIN
 IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname='fk_code_playgrounds_owner') THEN
  ALTER TABLE code_playgrounds ADD CONSTRAINT fk_code_playgrounds_owner
   FOREIGN KEY(owner_id) REFERENCES users(id) ON DELETE CASCADE; END IF;
END $$;
