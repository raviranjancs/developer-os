# Shilp — Implementation Plan

Work is phased and incremental. Never commit to `main`; feature branches
with small logical commits. A phase is done only with evidence: tests run,
results recorded, docs updated.

## Phase 0 — Repository audit ✅ (2026-12-27)

Audited raviranjankrmaurya/raviranjan-os from code, not docs. Findings:
Spring Boot 3.3.4/Java 21 backend with a rich single-user domain; static
HTML/CSS/JS frontend (no React/Next in practice); admin-only auth; no
per-user ownership; published default credentials and JWT secret; duplicate
Flyway V5 migrations. Product named **Shilp**, portfolio module **Showcase**.

## Phase 1 — Security baseline ✅ (2026-12-27, this branch)

- Removed published default super-admin credentials, stealth admin entry
  points (secret keywords, keyboard shortcut, triple-tap), hard-coded
  personal contact defaults, fallback JWT/encryption secrets, and the
  known-password database fallback. First admin bootstraps from env only.
- `SecurityConfig`: admin-auth kill-switch removed; CORS defaults to local
  origins (wildcard ignored); default-deny (`anyRequest().authenticated()`)
  with explicit public matchers; `/me`, `/change-password` and
  credential-metadata now require authentication.
- JWT/encryption secret: no default; `prod` refuses to start with a
  missing/weak/previously-published secret; dev/test uses an ephemeral one.
- Flyway duplicate V5 reconciled (contact migration renumbered to V8 — it
  depends on a column added by the other V5). Flyway itself stays disabled
  until Phase 2 enables it against a backed-up database.
- Auth hardening: no username-alias login, no auto-created admin, no
  default-password repair, inactive accounts cannot log in, current
  password required to change password, OTP codes never written to audit
  logs, recovery identity read from the DB record only.
- Docs + README rewritten for Shilp with honest status.

**Owner action still required:** rotate the old admin password and
`JWT_SECRET` everywhere the original site is deployed; they were public.
See `SECURITY_ARCHITECTURE.md`.

## Phase 2 — Multi-user foundation ✅ (2026-12-27, branch `feat/phase2-multiuser-foundation`)

Backend slice complete: `users` + roles, registration (always `ROLE_USER`,
reserved usernames), login for users + admin, opaque hashed rotating
refresh tokens with family reuse revocation, logout, email verification
and forgot/reset password (hashed single-use tokens; mail is dev log-only
behind `AuthMailService` until Resend in Phase 3), change password
revoking refresh tokens, auth rate limiting, `owner_id` on 21 content
tables (null = legacy platform-owner content, backfill documented in
`DATABASE_ARCHITECTURE.md`), owner-scoped `/api/v1/me/profile` +
`/api/v1/me/projects` (cross-user = 404, user projects forced DRAFT until
Phase 4), V9 migration (Flyway still disabled — enabling requires backup
+ baseline, see database doc). Critical fix included: the JWT filter's
fallback to the primary admin was removed, and the `__tunnel` forwarder
now enforces admin/me authorization.

Tests: `mvn test` 66 run, 58 passed, 0 failures, 8 errors — the same 8
pre-existing `@WebMvcTest` context-load errors as the Phase 1 baseline
(53 run / 45 passed / 8 errors); 13 new Phase 2 tests all pass.

Still open from the original Phase 2 list: enabling Flyway against prod
(backup + baseline decision), account deletion UI/flow, session-management
UI, replacing admin DB-OTP recovery, real email delivery.

- `users` table: unique username + email, password hash (BCrypt/Argon2),
  status, `email_verified_at`, soft delete. Roles `USER` / `SUPER_ADMIN` /
  `STAFF` with explicit permissions.
- Registration, email verification, login, refresh-token rotation (hashed,
  revocable), forgot/reset password, change password, session management,
  account deletion, rate limiting + login-attempt protection.
- `owner_id` on every content table; backfill existing content to
  Raviranjan's user; all queries owner-scoped; ownership tests.
- Enable Flyway (after backup + baseline decision), `ddl-auto=validate`.
- Replace DB-OTP credential recovery with emailed reset tokens.

## Phase 3 — User dashboard ✅ (2026-12-27, branch `feat/phase3-dashboard`)

Backend: owner-scoped CRUD `/api/v1/me/{experiences,education,skills,
achievements,certifications,social-links}` (cross-user = 404, PUT = full
replacement), `GET/PATCH /api/v1/me` account summary with real
profile-completion + counts, Resend-backed auth email when
`RESEND_API_KEY` + `SHILP_MAIL_FROM` are set (dev log-only otherwise,
clearly logged), V10 migration for per-owner skill/category uniqueness
(Flyway still disabled). Legacy public queries scoped to
`owner_id IS NULL` so user content cannot leak onto the public site.

Frontend: new `web/` Next.js (App Router) + TypeScript + Tailwind +
Lucide app — landing, signup/login/forgot/reset/verify, dashboard
(overview, Showcase profile/projects/social links, experience, education,
skills, achievements/certifications, settings), refresh-rotation client,
light/dark, responsive. Coming-soon modules labelled, no fake metrics.
Existing static Template #1 in `frontend/` untouched.

Tests: backend `mvn test` 81 run / 73 passed / 8 pre-existing WebMvcTest
errors (baseline 66/58/8; 15 new tests pass). Frontend: `npm install`
ok, `tsc --noEmit` clean, `next build` succeeds (14 routes).
Draft/publish and `/u/{username}` remain Phase 4.

## Phase 4 — Public portfolio engine (✅ 2026-12-27, branch `feat/phase4-public-engine`)

Backend and frontend complete in the same branch. `portfolios` (one per user, DRAFT/PUBLISHED, `showcase-default`)
+ append-only `portfolio_publications` JSON snapshots (V11, Flyway still
disabled, manual apply documented), `profiles.email_public` opt-in
(exposed via `/me/profile` with `email`). Owner: `GET
/api/v1/me/portfolio`, `POST …/publish|unpublish`, `GET …/preview`
(draft in public shape), inbox `GET /api/v1/me/inbox` + `PATCH
…/inbox/{id}` (InquiryStatus + READ/REPLIED/ARCHIVED aliases, cross-user
404). Public: `GET /api/v1/public/u/{username}` (snapshot only,
case-insensitive, unknown/unpublished/suspended/deleted 404, private
fields excluded by construction), `POST …/contact` (published-only,
shared validator/rate-limit/moderation, owner-scoped inquiry),
`GET /api/v1/public/sitemap-usernames`. Cache: in-memory per-username
TTL 60s + publish/unpublish invalidation (existing cache config is a
plain ConcurrentMapCacheManager, not Redis; move to Redis/CDN before
multi-instance). Page views recorded as owner-scoped `PAGE_VIEW`
analytics with SHA-256 IP hash and per-IP+username minute dedupe.

Tests: backend `mvn test` 94 run / 86 passed / 8 pre-existing WebMvcTest
errors (baseline 81/73/8; 13 new Phase 4 tests pass: publish visibility,
draft isolation, unpublish/unknown/suspended 404, private fields/email
opt-in, cache isolation + invalidation, contact + inbox isolation,
sitemap, analytics dedupe).

Frontend: `/u/{username}` server-rendered Showcase (Template #1 design,
ISR revalidate 60s, graceful 404/error states, empty sections hidden,
featured-first projects, grouped skills, contact form with
success/error/rate-limit states), SEO via `generateMetadata` (title,
description, canonical, OpenGraph + Twitter, avatar OG image), JSON-LD
Person (email only when opted in), `sitemap.ts` (published usernames,
static-route fallback when the API is down so builds never fail) and
`robots.ts` (allow `/` + `/u/`, disallow `/dashboard` + `/api`);
`NEXT_PUBLIC_SITE_URL` for the canonical origin. Dashboard: publish
controls (status badge, publish/re-publish/unpublish with backend 400
surfaced, public URL copy/open) on overview + Showcase, draft preview at
`/dashboard/preview` reusing the exact public components, profile
email + `emailPublic` toggle, and `/dashboard/inbox` (status filter,
triage select, private notes, pagination, spam flag). Verified:
`tsc --noEmit` clean, `next build` passes with no backend running
(20 routes), runtime smoke against a mock API (SSR content, metadata,
JSON-LD, sitemap, robots, 404). Not yet verified against the live
Spring backend end to end.

Still open after Phase 4: publish audit-log entries, Redis/CDN cache.

## Phase 5 — Template marketplace

Registry (`templates`, `template_versions`, `user_template_preferences`),
categories (Minimal Developer, Modern Professional, Editorial, Creative,
Technical, 3D Interactive, AI/Futuristic, Executive), preview before
applying, switching never duplicates or destroys data.

## Phase 6 — Billing and entitlements

One-time template purchase = permanent entitlement. Subscription = access
while active; expiry preserves data and the published page safely.
Server-verified signed webhooks, idempotency, transactions, coupons,
refunds/revocations. Provider modular (Razorpay + Stripe is the expected
pairing; decision at phase start). Never grant entitlements from a
frontend redirect.

## Phase 7 — AI Studio

Suggestions only (bio, headline, project descriptions, resume, SEO,
quality score), user approves before anything is saved. Provider
abstraction, platform credits and/or user API keys, usage limits/logs,
cost tracking.

## Phase 8 — Production readiness

Cross-user isolation tests (A cannot read/edit/delete B's data, no
self-admin escalation, unpublished never public, expired subscription loses
template access, permanent purchase survives, webhook replay grants once,
cache isolation), security tests, performance, accessibility, browser
tests (mobile + desktop), deployment smoke tests, backup/rollback drills.

## Definition of done (product)

Multiple users register; isolated dashboards; unique public URLs; original
design available as a template; preview + publish; template switching
without data loss; permanent purchases and expiring subscriptions behave;
super-admin manages the platform; private data protected; media uploads,
SEO and real analytics work; mobile + desktop; isolation tests pass;
production deployment succeeds; docs match reality.
