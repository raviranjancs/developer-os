-- Social Phase B (docs/SOCIAL.md §1B, docs/VEYRA_SOCIAL_B.md): interests
-- catalogue, user interests (signup/settings), post interest tags.
-- Flyway disabled; ddl-auto=update creates tables from entities.
-- Idempotent manual DDL, same style as V21. Apply after Neon backup.
CREATE TABLE IF NOT EXISTS interests (
 id UUID PRIMARY KEY, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 slug VARCHAR(60) NOT NULL UNIQUE, label VARCHAR(80) NOT NULL,
 sort_order INT NOT NULL DEFAULT 0);
CREATE TABLE IF NOT EXISTS user_interests (
 user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 interest_id UUID NOT NULL REFERENCES interests(id) ON DELETE CASCADE,
 created_at TIMESTAMPTZ NOT NULL,
 PRIMARY KEY (user_id, interest_id));
CREATE TABLE IF NOT EXISTS post_interests (
 post_id UUID NOT NULL REFERENCES social_posts(id) ON DELETE CASCADE,
 interest_id UUID NOT NULL REFERENCES interests(id) ON DELETE CASCADE,
 created_at TIMESTAMPTZ NOT NULL,
 PRIMARY KEY (post_id, interest_id));
CREATE INDEX IF NOT EXISTS idx_user_interests_interest ON user_interests(interest_id);
CREATE INDEX IF NOT EXISTS idx_post_interests_interest ON post_interests(interest_id);
CREATE INDEX IF NOT EXISTS idx_social_posts_created_id
 ON social_posts(created_at DESC, id DESC) WHERE deleted_at IS NULL;
-- Provisional catalogue seed (slugs stable; labels owner-editable).
INSERT INTO interests (id, created_at, updated_at, slug, label, sort_order) VALUES
 (gen_random_uuid(), now(), now(), 'web-development', 'Web Development', 0),
 (gen_random_uuid(), now(), now(), 'backend', 'Backend', 1),
 (gen_random_uuid(), now(), now(), 'frontend', 'Frontend', 2),
 (gen_random_uuid(), now(), now(), 'ai-ml', 'AI / ML', 3),
 (gen_random_uuid(), now(), now(), 'data', 'Data', 4),
 (gen_random_uuid(), now(), now(), 'devops', 'DevOps', 5),
 (gen_random_uuid(), now(), now(), 'mobile', 'Mobile', 6),
 (gen_random_uuid(), now(), now(), 'open-source', 'Open Source', 7),
 (gen_random_uuid(), now(), now(), 'careers', 'Careers', 8),
 (gen_random_uuid(), now(), now(), 'startups', 'Startups', 9),
 (gen_random_uuid(), now(), now(), 'design', 'Design', 10),
 (gen_random_uuid(), now(), now(), 'security', 'Security', 11)
ON CONFLICT (slug) DO NOTHING;
