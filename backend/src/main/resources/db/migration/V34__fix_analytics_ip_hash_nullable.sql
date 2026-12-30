-- Fix: analytics beacon inserts failed live with
--   null value in column "ip_hash" of relation "analytics_events"
--   violates not-null constraint
--
-- Root cause: V1 created ip_hash VARCHAR(64) NOT NULL. The Phase 5
-- beacon (POST /api/v1/public/analytics/beacon) and the legacy
-- /api/analytics/track deliberately store ip_hash = NULL -- privacy
-- by construction, no IP is read, hashed, or stored. V24 contained
-- the ALTER ... DROP NOT NULL, but Flyway is disabled and the manual
-- migration never ran on the live DB; Hibernate ddl-auto=update adds
-- missing columns but never relaxes an existing column's nullability.
--
-- DatabaseSeeder now runs these same idempotent statements at startup
-- (ANALYTICS_IP_HASH_* constants), so deploying the fix repairs the
-- live schema without a manual run. This file is belt-and-braces for
-- manual runs / a future Flyway enablement. Safe to re-run: DROP NOT
-- NULL on an already-nullable column is a no-op in Postgres, and
-- legacy page-view rows keep their existing hash untouched.
ALTER TABLE analytics_events ADD COLUMN IF NOT EXISTS ip_hash VARCHAR(64);
ALTER TABLE analytics_events ALTER COLUMN ip_hash DROP NOT NULL;

-- Beacon rows also carry owner_id (added in V9, nullable); ensure it
-- exists so the same insert cannot fail on a DB where V9 never ran.
ALTER TABLE analytics_events ADD COLUMN IF NOT EXISTS owner_id UUID;
CREATE INDEX IF NOT EXISTS idx_analytics_owner_event_created
  ON analytics_events (owner_id, event_type, created_at);

COMMENT ON COLUMN analytics_events.ip_hash IS
  'Legacy page-view dedupe hash; NULL for beacon events (no IP stored, not even hashed)';
