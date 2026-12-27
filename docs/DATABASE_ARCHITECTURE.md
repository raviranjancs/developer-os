# Shilp — Database Architecture

PostgreSQL (Neon in production), Spring Data JPA, Redis for cache/rate
limiting. This document describes what exists today and the multi-user
design it evolves into.

## Current schema (single-owner, verified from entities/migrations)

Content: `profiles`, `social_links`, `projects` (+ `project_tasks`,
`project_milestones`, `project_decisions`, `project_changelogs`),
`experiences`, `education`, `skills`, `skill_categories`, `achievements`,
`certifications`, `articles` (+ `article_tags`), `research`
(+ `research_tags`), `lab_experiments`, `dsa_problems`, `dsa_notes`,
`contribution_stories`, `homepage_sections`, `site_settings`.

Platform: `admin_users`, `admin_credential_otps`, `roles`, `permissions`,
`contact_inquiries`, `notifications`, `analytics_events`, `audit_logs`,
`integration_accounts`, `integration_sync_logs`, `developer_activities`,
`github_repositories`, `github_commits`, `github_pull_requests`,
`leetcode_profiles`, `gfg_profiles`, `ai_configurations`,
`ai_knowledge_chunks`, `ai_query_logs`.

There is **no `users` table and no owner column anywhere yet** — content is
global to the single owner. That is the central Phase 2 change.

## Migrations and the duplicate V5 (Phase 1 decision)

Migrations live in `backend/src/main/resources/db/migration/`:
V1 schema, V2 reference/demo seed, V3 activity/integrations, V4 AI/RAG,
V5 notifications/events, V6 CMS content seed, V7 project seed,
V8 contact intelligence/moderation.

Two files originally shared version **V5**. The contact migration creates
an index on `notifications(related_entity_id)`, a column added by the
notifications migration — so the contact migration is the later one in
dependency order and was renumbered **V5 → V8** (next free version).
V6/V7 depend on neither. All statements in both are idempotent
(`IF NOT EXISTS` / `ON CONFLICT DO NOTHING`).

Risk for existing databases: Flyway is currently **disabled**
(`spring.flyway.enabled: false`) and Hibernate `ddl-auto=update` plus
`DatabaseSeeder.ensureSchemaColumnsAligned()` evolve the schema, so most
deployments have no Flyway history to conflict. If a database does have
Flyway history recording the old V5 contact migration, enabling Flyway
will report a version/checksum mismatch — resolve with `flyway repair`
after a backup, or baseline, before Phase 2 turns Flyway on. **Never run
destructive migrations against production without a backup.**

Phase 2 plan: back up, baseline existing schema, enable Flyway,
`ddl-auto=validate`, all future schema change via migrations only. The
seeder's ad-hoc `ALTER TABLE` alignment is retired at that point.

## Multi-user design (Phase 2+)

Core additions:

- `users` — id, unique `username`, unique `email`, `password_hash`,
  `status` (active/suspended/deleted), `email_verified_at`, timestamps,
  soft delete. `user_roles` / `roles` / `permissions` for
  `USER` / `SUPER_ADMIN` / `STAFF`.
- `refresh_tokens` — hashed token, user, expiry, revoked/replaced-by for
  rotation + reuse detection. `password_reset_tokens`, `email_verification_tokens`
  — hashed, single-use, expiring.
- `owner_id` (FK `users.id`, indexed) on every content table:
  profiles, projects and children, experiences, education, skills,
  achievements, certifications, articles, research, lab, DSA, stories,
  social links, media, integrations, inquiries, notifications, analytics.
  Existing rows backfilled to Raviranjan's user in the same migration.
- `portfolios` + `portfolio_publications` — draft state vs published
  snapshot per user; publish is a transaction + audit log + cache
  invalidation. `portfolio_sections` for ordering/visibility.
- `templates`, `template_versions`, `user_template_preferences`.
- Billing: `subscription_plans`, `subscriptions`, `template_purchases`,
  `transactions`, `entitlements`, `coupons`. Entitlement rule:
  one-time purchase = permanent; subscription = while active.
- `media_assets` (object-storage keys, owner, type/size, thumbnails),
  `analytics_events` (owner-scoped), `audit_logs`, `notifications`.

Rules: unique username constraint; foreign keys + indexes on owner and
lookup columns; soft deletion where recovery matters; transactions for
publish/billing/entitlement changes; ownership always derived from the
authenticated principal; designed so organization/team accounts can be
added later without re-keying content.

## Phase 2 schema (V9, 2026-12-27)

`V9__multiuser_foundation.sql` (idempotent): `users` (case-insensitive
unique username/email indexes, status, `email_verified_at`, soft delete),
`user_roles` (reuses existing `roles`/`permissions`; seeds `ROLE_USER`,
`ROLE_STAFF`, `ROLE_SUPER_ADMIN`), `refresh_tokens` (hashed, family,
exactly one of `user_id`/`admin_user_id`), `password_reset_tokens`,
`email_verification_tokens` (hashed, single-use, expiring), and nullable
`owner_id` + index on 21 content tables (profiles, projects, experiences,
education, skills, skill_categories, achievements, certifications,
articles, research, lab_experiments, dsa_problems, dsa_notes,
contribution_stories, contact_inquiries, integration_accounts,
notifications, developer_activities, homepage_sections, analytics_events,
audit_logs). Social links and project children inherit ownership via
their parent profile/project. Partial unique indexes: one profile per
owner; project slug unique per owner (and among legacy rows).

**Backfill:** `owner_id IS NULL` = legacy platform-owner content; public
site and admin CMS scope to it. When Raviranjan creates his Shilp user
(Phase 3), a one-off reviewed `UPDATE ... SET owner_id = <his user id>`
moves legacy rows under his account. Until then nothing changes for the
live site. Note: on an existing DB the old global unique constraint on
`projects.slug` (Hibernate-generated name) must be dropped manually
before two users can reuse a slug.

**Enabling Flyway (not done in Phase 2):** Flyway remains disabled and
`ddl-auto=update` evolves the schema (new tables/columns appear
automatically in dev). Before enabling against production: (1) verified
backup, (2) decide baseline vs. confirming V1–V8 checksums (duplicate-V5
history above; `flyway repair` if needed), (3) apply V9, (4) switch
`ddl-auto` to `validate`, (5) retire the seeder's ad-hoc schema alignment.

## Phase 4 schema (V11, 2026-12-27)

`V11__public_portfolio_engine.sql` (idempotent, Flyway still disabled —
apply manually once against an existing database after a backup, or let
Hibernate `ddl-auto=update` create it in dev; see the file header):

- `profiles.email_public BOOLEAN NOT NULL DEFAULT FALSE` — opt-in public
  email. Phone is never exposed publicly.
- `portfolios` — one row per user (`owner_id` unique FK to `users`,
  cascade delete), `status` `DRAFT|PUBLISHED` (default `DRAFT`),
  `template_key` (default `showcase-default`), `published_at` (last
  publish, retained after unpublish), timestamps.
- `portfolio_publications` — append-only publish snapshots: `owner_id`,
  `portfolio_id` (FKs, cascade delete), `payload TEXT` (the exact public
  JSON), `published_at`. The public API serves the latest snapshot for a
  `PUBLISHED` portfolio only, so draft edits never leak until re-publish
  and history remains for audit/rollback.
- Index `contact_inquiries(owner_id, created_at DESC)` for the owner
  inbox. Public contact rows set `owner_id` to the portfolio owner;
  page-view `analytics_events` rows set `owner_id`, `event_type =
  PAGE_VIEW`, `page_slug = /u/{username}` and a SHA-256 `ip_hash`
  (no raw IP, no salt).
