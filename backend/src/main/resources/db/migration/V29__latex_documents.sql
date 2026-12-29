-- LaTeX editor documents. Flyway disabled; ddl-auto creates table.
-- Apply manually after Neon backup. Idempotent.
CREATE TABLE IF NOT EXISTS latex_documents (
 id UUID PRIMARY KEY, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 owner_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 title VARCHAR(120) NOT NULL, template VARCHAR(50),
 content TEXT NOT NULL, deleted_at TIMESTAMPTZ,
 CONSTRAINT ck_latex_content_size CHECK (char_length(content) <= 200000));
CREATE INDEX IF NOT EXISTS idx_latex_documents_owner_updated
 ON latex_documents(owner_id, updated_at DESC) WHERE deleted_at IS NULL;
DO $$ BEGIN
 IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname='fk_latex_documents_owner') THEN
  ALTER TABLE latex_documents ADD CONSTRAINT fk_latex_documents_owner
   FOREIGN KEY(owner_id) REFERENCES users(id) ON DELETE CASCADE; END IF;
END $$;
