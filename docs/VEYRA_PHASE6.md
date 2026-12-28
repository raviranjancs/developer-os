# VEYRA Phase 6 — Foundation Production Hardening

## Security fixes
- Legacy `/api/**` public prefixes are now GET-only; public writes limited to contact intake, analytics track, Ask AI, signature-verified GitHub webhook. Previously every HTTP method was permitAll on those prefixes.
- Existing verified controls: JWT + rotating refresh, BCrypt 12, default-deny, CORS explicit origins (prod wildcard fail-fast), CSP frame-ancestors none on API, HSTS, nosniff, referrer/permissions policy, auth/contact/AI/avatar rate limits, SSRF guard for BYOK custom providers, upload magic-byte/size checks, XSS-safe text rendering, correlation IDs.
- Remaining risks: refresh token in localStorage (documented tradeoff), BYOK encryption derives from JWT secret, legacy static admin pages still served by backend, Flyway disabled (ddl-auto drift), CI workflow exists in repo but GitHub App could not push workflow changes — owner must confirm Actions enabled.

## Performance
- V25 composite indexes (notifications owner+created, inbox owner+created, refresh user+revoked_at, projects/articles owner+portfolio). Idempotent, manual apply after backup; Flyway NOT enabled.
- Render free tier cold starts remain; keep health check `/actuator/health`.

## Deployment / monitoring / backup runbook
1. Backup Neon DB (branch/snapshot) before applying V23/V24/V25 manually.
2. Deploy backend (Render Docker) + frontend (Vercel) together; verify `/actuator/health` UP, landing, `/u/shilptest`, `/search`, dashboard login.
3. Monitor: Render logs (requestId MDC), Vercel analytics, Neon storage/connections, Upstash usage.
4. Restore: Neon point-in-time restore to new branch, point `SPRING_DATASOURCE_*` at it, redeploy, verify health + login + publish.
5. Secrets rotation: JWT secret, admin password, provider keys — rotate in dashboards only, never chat. Delete `SHILP_ADMIN_PASSWORD` after first super-admin login.
6. Owner go-live: GITHUB_TOKEN, Razorpay keys+webhook, Resend domain, legal text, custom domain, CI Actions enable.

## Flyway baseline proposal (approval required, not done)
Baseline at current prod schema, mark V1–V25 applied, then enable Flyway with validate-on-migrate in staging first. Do not enable directly in prod.
