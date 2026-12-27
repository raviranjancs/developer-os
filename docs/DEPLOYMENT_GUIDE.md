# Shilp — Deployment Guide

Current topology: Vercel (frontend static + API proxy/cache functions),
Render (Spring Boot backend, Docker), Neon PostgreSQL, Redis/Upstash.
Local: `docker compose up --build` (see README).

## Required environment (backend, production)

| Variable | Purpose |
|---|---|
| `JWT_SECRET` | **Required.** 32+ random chars (`openssl rand -base64 48`). Prod refuses to start without a strong, unpublished secret. Also encrypts stored integration credentials — rotating it requires re-connecting integrations. |
| `SPRING_DATASOURCE_URL` / `DATABASE_URL` / `NEON_DB_URL` | PostgreSQL JDBC/connection URL |
| `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | DB credentials (no defaults) |
| `SPRING_PROFILES_ACTIVE` | `prod` (default). `dev`/`test` only locally — they allow an ephemeral JWT secret. |
| `CORS_ALLOWED_ORIGINS` | Exact frontend origin(s), comma-separated. Wildcard is ignored. |
| `SHILP_ADMIN_USERNAME`, `SHILP_ADMIN_EMAIL`, `SHILP_ADMIN_PASSWORD` | First super-admin bootstrap only, when no admin exists. Remove the password after first login. |
| `SPRING_DATA_REDIS_HOST/PORT/USERNAME/PASSWORD`, `SPRING_DATA_REDIS_SSL_ENABLED` | Redis (Upstash: SSL `true`) |
| `GEMINI_API_KEY` | AI assistant (optional; features degrade without it) |
| `GITHUB_USERNAME`, `LEETCODE_USERNAME`, `GFG_USERNAME`, `GITHUB_API_TOKEN` | Signals integrations (optional; sync skips when unset) |
| `APP_SEED_DEMO_CONTENT` | `false` once real content exists, so deleted demo rows don't reappear |
| `PORT` | Set by Render automatically |
| `RESEND_API_KEY`, `SHILP_MAIL_FROM` | Auth email via Resend. Both required; if either is unset, mail is dev log-only and **no email is sent**. Sender domain must be verified in Resend. |
| `SHILP_WEB_BASE_URL` | Public web origin used in verify/reset links (e.g. `https://shilp.example.com`). Default `http://localhost:3000`. |

## Web app (`web/`, Phase 3)

Next.js landing/auth/dashboard. Deploy as a **separate Vercel project**
with root directory `web/` (the existing `frontend/` Vercel project keeps
serving Template #1 until Phase 4 routing decides otherwise).

| Variable | Purpose |
|---|---|
| `NEXT_PUBLIC_API_BASE_URL` | Backend origin, e.g. `https://<backend>.onrender.com` (no trailing path). |

Backend `CORS_ALLOWED_ORIGINS` must include the web origin exactly.
Local: `cd web && cp .env.example .env.local && npm install && npm run dev`.

See `config.env.example` for the full template. Never commit a real `.env`.

## Deploy steps (Render + Vercel)

1. Back up the production database before any schema-affecting deploy.
   Flyway is still disabled: apply new migrations manually once, in
   order, e.g. Phase 4: `psql "$DATABASE_URL" -f
   backend/src/main/resources/db/migration/V11__public_portfolio_engine.sql`
   (idempotent; adds `portfolios`, `portfolio_publications`,
   `profiles.email_public`). Hibernate `ddl-auto=update` also creates
   them, but the manual apply is the reviewed path for production.
2. Set/rotate env vars above on Render. First deploy after Phase 1
   **will fail to start** if `JWT_SECRET` is missing or still the old
   published default — that is intentional.
3. Deploy backend (Docker, `backend/Dockerfile`). Verify
   `GET /actuator/health`, admin login at `/admin`, and a public page load.
4. Deploy frontend on Vercel (`frontend/`). Verify public sections render
   from cache and refresh live (see `docs/CACHE_ARCHITECTURE.md`).
   Deploy `web/` as its own Vercel project (root `web/`,
   `NEXT_PUBLIC_API_BASE_URL` set) and add its origin to backend
   `CORS_ALLOWED_ORIGINS`; set `RESEND_API_KEY`/`SHILP_MAIL_FROM`/
   `SHILP_WEB_BASE_URL` on the backend before opening public signup.
5. Smoke test: public portfolio, contact form, AI chat, admin CRUD,
   GitHub webhook delivery (signature secret must be configured).

## Rollback

- Code: redeploy the previous Render/Vercel deployment; branches are never
  force-pushed, and `main` only moves by reviewed merges.
- Database: restore from the pre-deploy backup. Phase 1 makes no schema
  changes (migration renumbering only; Flyway remains disabled), so
  rollback is code-only. From Phase 2 (Flyway enabled), every migration
  ships with a documented down/forward-fix path.
- Secrets: if a rotation breaks logins, the fix is setting the intended
  new secret — never restoring a published one.

## Health and observability

- `GET /actuator/health` for liveness/readiness (keep details unexposed).
- Structured logs; no secrets, OTPs, or tokens in log lines.
- Audit logs in DB for admin and (Phase 2+) publish/billing actions.
