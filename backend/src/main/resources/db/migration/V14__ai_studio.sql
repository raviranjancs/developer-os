-- Shilp Phase 7: AI Studio (BYOK keys + usage logs).
--
-- Flyway is still DISABLED (see V9/V13 headers). Hibernate
-- ddl-auto=update creates these tables automatically in dev. Against an
-- existing database, apply this file manually once
-- (psql "$DATABASE_URL" -f V14__ai_studio.sql) after a backup; it is
-- idempotent (IF NOT EXISTS) and safe to re-run, and safe under Flyway
-- on a fresh database once V9 has run. See docs/AI_STUDIO.md.
--
-- user_ai_keys stores only AES-GCM ciphertext + a masked hint; the raw
-- key is never persisted. ai_usage_logs stores NO prompt/response
-- content; platform quota counts byok = FALSE AND status = 'SUCCESS'.

CREATE TABLE IF NOT EXISTS user_ai_keys (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    provider VARCHAR(30) NOT NULL DEFAULT 'gemini',
    encrypted_key TEXT NOT NULL,
    masked_hint VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_user_ai_keys_user_id
    ON user_ai_keys (user_id);

CREATE TABLE IF NOT EXISTS ai_usage_logs (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    feature VARCHAR(50) NOT NULL,
    provider VARCHAR(30) NOT NULL,
    model VARCHAR(100),
    approx_tokens INTEGER NOT NULL DEFAULT 0,
    byok BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL
        CHECK (status IN ('SUCCESS', 'ERROR')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_ai_usage_logs_user_created
    ON ai_usage_logs (user_id, created_at);
