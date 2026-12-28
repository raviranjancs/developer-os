-- Social Phase C+D (docs/VEYRA_SOCIAL_CD.md): blocks, mutes, reports,
-- notification actor. Flyway disabled; ddl-auto=update creates tables
-- from entities. Idempotent manual DDL, same style as V21/V26.
-- Apply after a Neon backup.
CREATE TABLE IF NOT EXISTS social_blocks (
 blocker_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 blocked_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 created_at TIMESTAMPTZ NOT NULL,
 PRIMARY KEY (blocker_id, blocked_id),
 CONSTRAINT chk_social_blocks_no_self CHECK (blocker_id <> blocked_id));
CREATE INDEX IF NOT EXISTS idx_social_blocks_blocked ON social_blocks(blocked_id);
CREATE TABLE IF NOT EXISTS social_mutes (
 muter_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 muted_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 created_at TIMESTAMPTZ NOT NULL,
 PRIMARY KEY (muter_id, muted_id),
 CONSTRAINT chk_social_mutes_no_self CHECK (muter_id <> muted_id));
CREATE INDEX IF NOT EXISTS idx_social_mutes_muted ON social_mutes(muted_id);
CREATE TABLE IF NOT EXISTS social_reports (
 id UUID PRIMARY KEY, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 reporter_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 target_type VARCHAR(20) NOT NULL,
 post_id UUID REFERENCES social_posts(id) ON DELETE SET NULL,
 comment_id UUID REFERENCES social_comments(id) ON DELETE SET NULL,
 reported_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 reason VARCHAR(30) NOT NULL, details TEXT,
 status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
 reviewed_by VARCHAR(100), reviewed_at TIMESTAMPTZ, action VARCHAR(30),
 CONSTRAINT chk_social_reports_no_self CHECK (reporter_id <> reported_user_id));
CREATE INDEX IF NOT EXISTS idx_social_reports_status_created
 ON social_reports(status, created_at);
CREATE INDEX IF NOT EXISTS idx_social_reports_reporter
 ON social_reports(reporter_id, created_at DESC);
-- One OPEN report per reporter per target.
CREATE UNIQUE INDEX IF NOT EXISTS uq_social_reports_open_post
 ON social_reports(reporter_id, post_id)
 WHERE status = 'OPEN' AND target_type = 'POST';
CREATE UNIQUE INDEX IF NOT EXISTS uq_social_reports_open_comment
 ON social_reports(reporter_id, comment_id)
 WHERE status = 'OPEN' AND target_type = 'COMMENT';
CREATE UNIQUE INDEX IF NOT EXISTS uq_social_reports_open_user
 ON social_reports(reporter_id, reported_user_id)
 WHERE status = 'OPEN' AND target_type = 'USER';
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS actor_id UUID;
CREATE INDEX IF NOT EXISTS idx_notifications_owner_created
 ON notifications(owner_id, created_at DESC);
