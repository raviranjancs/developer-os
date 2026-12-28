# Shilp — Deployment Guide & Production Runbook

Topology: **Vercel** (`web/` Next.js) + **Render** (Spring Boot backend,
Docker) + **Neon** PostgreSQL + **Upstash** Redis. The legacy static
`frontend/` (Template #1 reference) is optional and not part of the SaaS
stack. CI workflow (`.github/workflows/ci.yml`: backend `mvn test` on JDK 21,
web typecheck + build on Node 20) is prepared in the Phase 8 branch
but could not be pushed by the GitHub App (no workflows permission,
403) — the owner must add that one file via the GitHub UI or grant
the app workflows permission, after which CI runs on push/PR.

## 1. Environment variables

### Backend (Render)

| Variable | Required | Purpose |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | yes | `prod` (default in Docker image). `dev`/`test` allow an ephemeral JWT secret — never in production. |
| `JWT_SECRET` | **yes** | 32+ random chars (`openssl rand -base64 48`). Prod refuses to start without a strong, unpublished secret. Also derives the credential-encryption key: rotating it requires re-connecting integrations and users re-entering BYOK AI keys. |
| `SPRING_DATASOURCE_URL` | yes | Neon JDBC URL (`jdbc:postgresql://…-pooler.…neon.tech/neondb?sslmode=require`) |
| `SPRING_DATASOURCE_USERNAME` / `SPRING_DATASOURCE_PASSWORD` | yes | Neon credentials (no defaults) |
| `CORS_ALLOWED_ORIGINS` | yes | Exact web origin(s), comma-separated, e.g. `https://shilp.example.com`. Wildcard is rejected/ignored in prod. |
| `SHILP_WEB_BASE_URL` | yes | Public web origin for verify/reset email links |
| `SHILP_ADMIN_USERNAME` / `SHILP_ADMIN_EMAIL` / `SHILP_ADMIN_PASSWORD` | first boot only | Bootstraps the first super-admin when none exists. **Remove the password after first login.** |
| `SPRING_DATA_REDIS_HOST` / `SPRING_DATA_REDIS_PORT` / `SPRING_DATA_REDIS_USERNAME` / `SPRING_DATA_REDIS_PASSWORD` / `SPRING_DATA_REDIS_SSL_ENABLED` | recommended | Upstash Redis (SSL `true`). App degrades to in-memory cache without it (single instance only). |
| `RESEND_API_KEY` + `SHILP_MAIL_FROM` | for public signup | Auth email via Resend; sender domain must be verified in Resend (SPF/DKIM). Unset = dev log-only, **no email sent**. |
| `GEMINI_API_KEY` (+ optional `GEMINI_MODEL`) | optional | AI Studio platform credits. Unset = AI 503 unless user BYOK. |
| `SHILP_BILLING_PROVIDER` + provider keys | optional | `razorpay` (`RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, `RAZORPAY_PLAN_ID_PRO`) or `stripe` (`STRIPE_SECRET_KEY/WEBHOOK_SECRET`, `STRIPE_PRICE_ID_PRO`). Unset = checkout 503. See `docs/BILLING.md`. **Never** set `SHILP_BILLING_SANDBOX=true` in prod (refused by code). |
| `GITHUB_TOKEN` (fallback `GITHUB_API_TOKEN`) | optional, recommended | Server-side GitHub token: official GraphQL `contributionsCollection` heatmap + higher REST limits. Fine-grained PAT, public repos read-only, no write scopes. Absent/invalid = labelled public fallback calendar. Setup: `docs/ACTIVITY_PHASE1.md`. Never `NEXT_PUBLIC_*`. |
| `GITHUB_USERNAME` / `LEETCODE_USERNAME` / `GFG_USERNAME` | optional | Signals integrations for the platform-owner profile |
| `APP_SEED_DEMO_CONTENT` | set `false` | Prevents demo rows reappearing once real content exists |
| `PORT` | auto | Set by Render |

Full template: `config.env.example`. Never commit a real `.env`.

### Web (Vercel, root directory `web/`)

| Variable | Purpose |
|---|---|
| `NEXT_PUBLIC_API_BASE_URL` | Backend origin, e.g. `https://shilp-api.onrender.com` (no trailing path). Baked in at build time. |
| `NEXT_PUBLIC_SITE_URL` | Canonical site origin for SEO/sitemap/OG, e.g. `https://shilp.example.com` |

Backend `CORS_ALLOWED_ORIGINS` must contain the web origin exactly
(including any custom domain).

## 2. Database & Flyway enablement

Flyway ships **disabled**; Hibernate `ddl-auto=update` has created tables
so far, and migrations V1–V14 in
`backend/src/main/resources/db/migration/` are the reviewed schema record
(V9 multi-user, V10 skill uniqueness, V11 public engine, V12 templates,
V13 billing, V14 AI Studio).

Before first production launch, in order:

1. **Back up**: Neon branch/snapshot + `pg_dump "$DATABASE_URL" > backup.sql`.
2. Apply any missing migrations manually, in version order, once:
   `psql "$DATABASE_URL" -f backend/src/main/resources/db/migration/V9__multiuser_foundation.sql`
   … through `V14__ai_studio.sql`. They are written idempotently
   (`IF NOT EXISTS` style) where they touch existing tables; verify each
   file before running against a database with real user data.
3. To enable Flyway properly afterwards: set a baseline version equal to
   the highest manually-applied migration, enable
   `spring.flyway.enabled=true` with `baseline-on-migrate` only on the
   existing database, deploy once, confirm `flyway_schema_history`, then
   set `spring.jpa.hibernate.ddl-auto=validate`. Test the whole sequence
   on a Neon branch first — never first on production.
4. Fresh empty database: enabling Flyway from V1 is the clean path;
   validate against a throwaway database before relying on it.

## 3. Deploy steps

1. Merge to `main` only via reviewed PR; CI must be green.
2. Back up the database (above) before any schema-affecting deploy.
3. Render: deploy backend from `backend/Dockerfile` (prod profile by
   default; health check path `/actuator/health`). First prod deploy
   **fails to start** if `JWT_SECRET` is missing/weak — intentional.
4. Vercel: deploy `web/`; set `NEXT_PUBLIC_*`; add the web origin to
   backend `CORS_ALLOWED_ORIGINS` and redeploy backend if changed.
5. Register payment webhooks (if billing enabled):
   `POST https://<backend>/api/v1/billing/webhooks/razorpay` or
   `…/stripe`, with the matching webhook secret in env.
6. Verify Resend domain (SPF/DKIM) and send a real signup verification
   email to yourself.
7. Smoke test:
   `SHILP_API_BASE_URL=https://<backend> node scripts/smoke-test.mjs`
   (health → register → login → profile/project → publish → public
   `/u/{username}` → unpublish). Then manually check landing, dashboard,
   template gallery, billing page state, AI Studio state.

## 4. Backup, restore, rollback

- **Backup**: Neon point-in-time restore/branching plus a scheduled
  `pg_dump` retained outside Neon before each release.
- **Restore**: restore dump into a new Neon branch/database, point
  `SPRING_DATASOURCE_URL` at it, redeploy, smoke test. Practice this
  once before launch.
- **Code rollback**: redeploy the previous Render/Vercel deployment.
  `main` only moves by reviewed merges; never force-push.
- **Schema rollback**: prefer forward-fix migrations; restoring a backup
  is the last resort and loses writes since the backup.
- **Secret rotation**: rotate `JWT_SECRET` = all sessions invalidated +
  integration/BYOK credentials must be re-entered. Never restore a
  published/old secret.

## 5. Health & observability

- `GET /actuator/health` (+ liveness/readiness groups) is public;
  other actuator endpoints are locked down. Health details are not
  exposed to anonymous callers.
- Structured logs in prod; no secrets, tokens, OTPs, or passwords in
  log lines. Audit logs in DB cover admin, publish, billing, AI apply.
- Alert on: health failures, 5xx rate, webhook failures
  (`webhook_events` status), auth-email failures.

## 6. Go-live checklist (owner)

- [ ] Domain bought, DNS + SSL on Vercel (web) and Render (backend)
- [ ] `JWT_SECRET` generated fresh; **old published admin password and
      JWT secret rotated on any live original raviranjan-os deployment**
- [ ] Neon prod database + backup taken; migrations applied (section 2)
- [ ] Upstash Redis created; env set; SSL on
- [ ] Resend domain verified (SPF/DKIM); test verification email received
- [ ] Payment provider chosen (Razorpay and/or Stripe); keys, plan/price
      IDs, webhook secret + registration done; test purchase + refund
- [ ] `GEMINI_API_KEY` set if platform AI credits are offered
- [ ] First super-admin bootstrapped; `SHILP_ADMIN_PASSWORD` removed
- [ ] `APP_SEED_DEMO_CONTENT=false`; sandbox billing off in prod
- [ ] CI green on `main`; smoke test passed against production URLs
- [ ] Legal basics: terms, privacy policy, refund policy pages
