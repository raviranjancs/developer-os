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

## Phase 5 — Template marketplace (backend ✅ 2026-12-27, branch `feat/phase5-templates`)

Backend complete; marketplace/dashboard/super-admin frontend in progress
on the same branch. Registry (`templates`, `template_versions`,
`user_template_preferences`, V12 idempotent + `TemplateSeeder`, Flyway
still disabled) seeded with 5 PUBLISHED templates: `showcase-default`
(Signature, FREE), `minimal-developer` (Minimal, FREE),
`modern-professional` (Professional, FREE), `editorial` (Editorial,
ONE_TIME ₹499), `technical-engineer` (Technical, SUBSCRIPTION ₹199).
Templates are trusted frontend components identified by key — metadata
only, never user/seller code.

Public catalogue `GET /api/v1/templates[/{key}]` (PUBLISHED only,
draft/archived/unknown 404, `entitled=true` iff FREE). Owner
`GET/PUT /api/v1/me/template` (auto-default `showcase-default`, theme
allowlists accent `ink|teal|amber|crimson|forest|slate` / mode
`auto|light|dark`, invalid = 400) syncing preference + portfolio row.
Premium selection/publish gated by `TemplateEntitlementService` (FREE
entitled; premium entitled for nobody until Phase 6 billing) with 403 +
code `TEMPLATE_ENTITLEMENT_REQUIRED`; publish-time check is defence in
depth, and an archived/removed selection falls back to
`showcase-default` at publish (preference retained) instead of breaking.
Preview before applying: `GET /api/v1/me/portfolio/preview?template=key`
renders the owner's draft with any published template (incl. premium)
without changing selection or the published snapshot; switching never
duplicates or destroys content (one dataset, template = presentation).
Public payload/snapshot/preview carry `themeOptions {accent, mode}`
(always present; pre-Phase-5 snapshots normalize to `{}` on read).
Super-admin `GET/POST/PUT /api/v1/super-admin/templates[/{key}]` +
`publish|unpublish|archive` (SUPER_ADMIN only, USER 403, unauthenticated
401; key immutable; publish creates/bumps `template_versions`), every
mutation audit-logged.

Tests: backend `mvn test` 110 run / 102 passed / 8 pre-existing WebMvcTest
errors (baseline 94/86/8; 16 new Phase 5 tests pass: catalogue visibility,
selection/theme validation, entitlement gate at selection and publish,
premium preview without side effects, switch preserves content,
super-admin CRUD/versioning/audit + USER 403, seeder idempotency,
old-snapshot compatibility).

## Phase 6 — Billing and entitlements (backend ✅ 2026-12-27, branch `feat/phase6-billing-core`)

Billing core complete without real payment keys (owner decision):
sandbox provider for dev/test (refused in the prod profile, simulate
endpoint pushes a signed webhook through the real pipeline) plus
Razorpay and Stripe providers behind `PaymentProvider`
(`java.net.http` + Jackson, no SDK), env-selected via
`SHILP_BILLING_PROVIDER`; unconfigured checkout = 503
`PAYMENTS_NOT_CONFIGURED`, never fake success. Schema V13
(`subscription_plans` seeded `pro-monthly` ₹199/mo, `transactions`,
`entitlements`, `subscriptions`, `coupons`, `webhook_events`; Flyway
still disabled, idempotent manual apply — see `docs/BILLING.md`).
Template prices are major units (₹499.00) converted to minor units
server-side; client amounts ignored. One-time purchase = permanent
entitlement; subscription = access while active (cancel keeps access
to period end; expiry blocks select/publish but the published
snapshot stays live and permanent purchases survive). Grants only
from signature-verified webhooks (replay-safe unique
`(provider, event_id)`, amount-mismatch rejection) or audited
super-admin grants — never from a frontend redirect. Coupons
(percent/amount, expiry, max redemptions counted only on PAID
webhook), checkout idempotency keys, refund revocation, owner
`/api/v1/me/billing/**`, webhook `/api/v1/billing/webhooks/{provider}`,
super-admin `/api/v1/super-admin/billing/**` (transactions,
subscriptions, entitlements grant/revoke, coupon CRUD). Billing
frontend in progress on the same branch. Going live needs only the
owner's Razorpay/Stripe keys + webhook registration
(`docs/BILLING.md` go-live checklist).

Tests: backend `mvn test` 134 run / 126 passed / 8 pre-existing
WebMvcTest errors (baseline 110/102/8; 24 new Phase 6 tests pass:
sandbox/Razorpay/Stripe HMAC valid+invalid incl. Stripe timestamp
tolerance and sandbox prod refusal, webhook replay grants once,
amount-mismatch rejection, permanent purchase surviving subscription
expiry with published snapshot staying live, refund revocation,
coupon math/expiry/max-redemptions, client amount ignored,
unconfigured 503, already-entitled 409, super-admin USER 403).

## Phase 7 — AI Studio (✅ 2026-12-27, branch `feat/phase7-ai-studio`)

Suggestions only, user approves before anything is saved (apply
allowlist: bio/headline; project/skills applied via existing CRUD).
Gemini provider abstraction (`GEMINI_API_KEY`/`GEMINI_MODEL`, 503
`AI_NOT_CONFIGURED` without a key — never fake output), encrypted
bring-your-own-key (AES-GCM, masked, bypasses platform quotas),
free/pro daily+monthly quotas + rate limiting (429), usage logs with
no prompt/response content. Features: bio writer, headline generator,
project description (owner-scoped), skill suggestions, SEO suggestions,
portfolio review (deterministic 0–100 score from real checks + AI
narrative; review works unconfigured). Dashboard at
`/dashboard/ai-studio` with usage meter + BYOK settings. V14 migration
(manual apply while Flyway disabled). Tests 148 run/140 passed/8
pre-existing WebMvcTest errors (baseline 134/126/8); web build passed.
See `docs/AI_STUDIO.md`.

## Phase 8 — Production readiness (✅ 2026-12-27, branch `feat/phase8-production-readiness`)

- **Full test suite green**: 160 run / 160 passed / 0 errors. The 8
  long-standing `@WebMvcTest` errors were root-caused (JPA annotations
  on the application class broke web slices) and fixed, plus 3 stale
  tests corrected and 12 new tests (analytics/overview, isolation gaps,
  security headers/CORS/actuator).
- **Security hardening**: strict CSP + frame/nosniff/referrer/HSTS/
  permissions headers (API + web), actuator locked to public health
  probes only, Swagger disabled in prod / admin-only elsewhere, CORS
  wildcard fails fast in prod, request/multipart size caps, repo
  secrets scan clean. No upload endpoints exist (media library remains
  unbuilt — see gaps).
- **Isolation sweep**: spec list verified across phases 2–8 suites
  (cross-user profile/projects/experience/skills/inbox/entitlements/AI
  usage, no self-admin, unpublished never public, expired subscription
  vs permanent purchase, webhook replay single grant, cache isolation).
- **Analytics + super-admin overview**: `GET /api/v1/me/analytics`,
  dashboard analytics page (real recorded views only),
  `GET /api/v1/super-admin/overview` + minimal `/super-admin` page.
- **Ops**: GitHub Actions CI workflow prepared (backend tests JDK 21, web
  typecheck+build Node 20; file itself needs owner to add it — the
  GitHub App lacks workflows permission and got 403), backend Dockerfile prod-by-default with healthcheck,
  `web/Dockerfile`, local compose stack (Postgres+Redis+backend+web),
  `scripts/smoke-test.mjs` E2E smoke, JSON prod logging, graceful
  shutdown, Hikari pool config, deployment runbook with Flyway
  enablement + backup/rollback + go-live checklist
  (`docs/DEPLOYMENT_GUIDE.md`). Accessibility pass on web (skip link,
  contrast, dialog focus trap, labels/alt/aria).

### Remaining owner-only go-live items (not code)

Domain + SSL; fresh `JWT_SECRET` and rotation of the old published
admin password/JWT secret on any live original deployment; Neon prod
DB + backup + migration apply/Flyway enablement on the real database;
Upstash Redis; Resend domain verification; payment provider choice +
keys/webhook registration; `GEMINI_API_KEY` for platform AI credits;
legal pages (terms/privacy/refund). See the checklist in
`docs/DEPLOYMENT_GUIDE.md`.

### Honest gaps vs the master spec

Media library/uploads, Resume Studio, per-user Writing/Lab/Signals
modules, super-admin user management/audit viewer/support, account
deletion UI, dunning/invoices/tax, live-provider verification
(Razorpay/Stripe/Resend/Gemini untested without keys), browser E2E
against a live backend, Flyway still disabled until the documented
baselining is done on a real database.

## Definition of done (product)

Multiple users register; isolated dashboards; unique public URLs; original
design available as a template; preview + publish; template switching
without data loss; permanent purchases and expiring subscriptions behave;
super-admin manages the platform; private data protected; media uploads,
SEO and real analytics work; mobile + desktop; isolation tests pass;
production deployment succeeds; docs match reality.
