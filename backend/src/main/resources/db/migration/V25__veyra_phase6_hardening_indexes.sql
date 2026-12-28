-- VEYRA Phase 6: composite indexes for hot owner-scoped queries.
-- Idempotent; safe to apply manually (Flyway remains disabled pending baseline approval).
CREATE INDEX IF NOT EXISTS idx_notifications_user_created ON notifications (owner_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_contact_inquiries_owner_created ON contact_inquiries (owner_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_user_revoked ON refresh_tokens (user_id, revoked_at);
CREATE INDEX IF NOT EXISTS idx_projects_owner_portfolio ON projects (owner_id, portfolio_id);
CREATE INDEX IF NOT EXISTS idx_articles_owner_portfolio ON articles (owner_id, portfolio_id);
