-- Social Phase A (docs/SOCIAL.md): posts, follows, likes, comments, saves,
-- auto-share settings (opt-in, default OFF; absent row = off).
-- Flyway disabled; ddl-auto=update creates these from entities.
-- Idempotent manual DDL, same style as V20.
CREATE TABLE IF NOT EXISTS social_posts (
 id UUID PRIMARY KEY, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 author_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 type VARCHAR(20) NOT NULL CHECK (type IN ('TEXT','IMAGE','CODE','PROJECT_LINK')),
 body TEXT, image_url TEXT, code_language VARCHAR(50), code_body TEXT,
 project_id UUID REFERENCES projects(id) ON DELETE SET NULL,
 link_url VARCHAR(2048),
 visibility VARCHAR(20) NOT NULL DEFAULT 'PUBLIC'
   CHECK (visibility IN ('PUBLIC','FOLLOWERS')),
 like_count INT NOT NULL DEFAULT 0 CHECK (like_count >= 0),
 comment_count INT NOT NULL DEFAULT 0 CHECK (comment_count >= 0),
 save_count INT NOT NULL DEFAULT 0 CHECK (save_count >= 0),
 deleted_at TIMESTAMPTZ);
CREATE TABLE IF NOT EXISTS social_follows (
 follower_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 followee_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 created_at TIMESTAMPTZ NOT NULL,
 PRIMARY KEY (follower_id, followee_id),
 CHECK (follower_id <> followee_id));
CREATE TABLE IF NOT EXISTS social_likes (
 user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 post_id UUID NOT NULL REFERENCES social_posts(id) ON DELETE CASCADE,
 created_at TIMESTAMPTZ NOT NULL,
 PRIMARY KEY (user_id, post_id));
CREATE TABLE IF NOT EXISTS social_comments (
 id UUID PRIMARY KEY, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 post_id UUID NOT NULL REFERENCES social_posts(id) ON DELETE CASCADE,
 author_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 body TEXT NOT NULL, deleted_at TIMESTAMPTZ);
CREATE TABLE IF NOT EXISTS social_saves (
 user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 post_id UUID NOT NULL REFERENCES social_posts(id) ON DELETE CASCADE,
 created_at TIMESTAMPTZ NOT NULL,
 PRIMARY KEY (user_id, post_id));
CREATE TABLE IF NOT EXISTS social_autoshare_settings (
 user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 source VARCHAR(40) NOT NULL
   CHECK (source IN ('GITHUB_ACTIVITY','PORTFOLIO_PUBLISH','PROJECT_UPDATE')),
 enabled BOOLEAN NOT NULL DEFAULT FALSE,
 created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 PRIMARY KEY (user_id, source));
CREATE INDEX IF NOT EXISTS idx_social_posts_author_created
 ON social_posts(author_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_social_posts_visibility_created
 ON social_posts(visibility, created_at DESC) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_social_follows_followee
 ON social_follows(followee_id);
CREATE INDEX IF NOT EXISTS idx_social_likes_post ON social_likes(post_id);
CREATE INDEX IF NOT EXISTS idx_social_comments_post_created
 ON social_comments(post_id, created_at);
CREATE INDEX IF NOT EXISTS idx_social_saves_user_created
 ON social_saves(user_id, created_at DESC);
