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

See `config.env.example` for the full template. Never commit a real `.env`.

## Deploy steps (Render + Vercel)

1. Back up the production database before any schema-affecting deploy.
2. Set/rotate env vars above on Render. First deploy after Phase 1
   **will fail to start** if `JWT_SECRET` is missing or still the old
   published default — that is intentional.
3. Deploy backend (Docker, `backend/Dockerfile`). Verify
   `GET /actuator/health`, admin login at `/admin`, and a public page load.
4. Deploy frontend on Vercel (`frontend/`). Verify public sections render
   from cache and refresh live (see `docs/CACHE_ARCHITECTURE.md`).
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
