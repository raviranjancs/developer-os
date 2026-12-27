# Shilp — clone admin panel + clone public panel, multiuser

Shilp is [raviranjan-os](https://github.com/raviranjankrmaurya/raviranjan-os)
made multiuser, and nothing else (Phase 12 simplification, user
direction 2026-12-27): the **admin panel is the clone** of the legacy
admin panel, the **public panel is the clone** of the legacy public
page, and the only addition is multiuser — sign up, fill in your own
admin panel, publish at `/u/{username}`.

> **Status: Phase 12 — simplification** on branch
> `feat/phase12-clone-multiuser-only`. Extra features built in
> Phases 5–11 (templates marketplace, billing UI, AI Studio UI,
> Workspace/Extra Tools, Resume Builder, Render-style dashboard,
> premium multiple portfolios) are **removed from the product
> surface** (routes redirect to `/dashboard`); their backend code and
> all user data remain dormant for safety — see `docs/PHASE12.md`.

## Product shape

```
 /                  simple landing (sign up / log in)              [web/]
 /signup, /login    account creation + email verification          [web/]
 /dashboard         clone admin panel, per-user tabs               [web/]
 /u/{username}      clone public panel, published snapshot only    [web/]
 /u/{username}/{slug} redirects to /u/{username} (single portfolio)
 /super-admin       platform owner: minimal totals
```

Dashboard tabs (legacy admin menubar): Dashboard, Profile & Bio,
Homepage Builder (preview + publish), Site Settings, Projects,
Project Editor, Engineering Lab, Skills Matrix, Internships &
Career, Achievements & Certs, DSA Notes Repo, Technical Writing,
Research Papers, Contribution Stories, GeeksforGeeks / LeetCode /
GitHub, Activity Stream, Integration Hub, Contact & CRM.

## Stack (verified from code)

- **Backend:** Java 21, Spring Boot 3.3.4, Spring Security + JWT, Spring Data
  JPA, PostgreSQL, Redis, Flyway (present, currently disabled — see
  `docs/DATABASE_ARCHITECTURE.md`), Actuator, springdoc/OpenAPI.
- **Frontend:** `web/` is the Shilp app (Next.js App Router + TypeScript +
  Tailwind + Lucide): landing, auth, dashboard, public `/u/{username}`
  pages with SEO/sitemap/robots. `frontend/public/` remains
  the legacy static site (clone source for the admin/public panels) served by a small Node server with Vercel API
  proxy/cache functions.

## Run locally

Prerequisites: Docker + Docker Compose.

```bash
cp config.env.example .env   # fill in POSTGRES_PASSWORD at minimum
docker compose up --build
```

- Shilp web app (compose or `cd web && npm install && npm run dev`): http://localhost:3000
- Backend health: http://localhost:8080/actuator/health
- Smoke test: `node scripts/smoke-test.mjs` (register → publish → public page → unpublish)
- Legacy Template #1 static site: `docker compose --profile legacy up` → http://localhost:3001
- Swagger UI: dev profile only, admin login required; disabled in prod

The compose stack runs the `dev` profile, so a missing `JWT_SECRET` gets an
ephemeral random secret (logins don't survive restarts). Any real deployment
must set `JWT_SECRET` (`openssl rand -base64 48`) and run the default `prod`
profile, which refuses to start without a strong secret.

## First super-admin

There is **no default admin account or password**. When no admin exists, the
backend bootstraps one from the environment, once:

```bash
SHILP_ADMIN_USERNAME=you
SHILP_ADMIN_EMAIL=you@example.com
SHILP_ADMIN_PASSWORD=<at least 12 characters>
# optional, for credential recovery:
SHILP_ADMIN_RECOVERY_EMAIL=you@example.com
SHILP_ADMIN_MOBILE=<mobile number>
```

Restart once, log in at `/admin`, then **remove `SHILP_ADMIN_PASSWORD` from
the environment**. Existing admins are never modified by the seeder.

## Documentation

- `docs/PRODUCT_ARCHITECTURE.md` — product, modules, routes, tenancy model
- `docs/IMPLEMENTATION_PLAN.md` — phases 0–8, what is done, what is next
- `docs/DESIGN_SYSTEM.md` — design direction and rules
- `docs/DATABASE_ARCHITECTURE.md` — current schema, ownership design, migrations
- `docs/SECURITY_ARCHITECTURE.md` — auth, secrets, Phase 1 fixes, rotation guide
- `docs/API_REFERENCE.md` — current endpoints and planned multi-user API
- `docs/DEPLOYMENT_GUIDE.md` — env vars, Render/Vercel/Neon/Upstash runbook, Flyway enablement, backup/rollback, go-live checklist
- `docs/BILLING.md`, `docs/AI_STUDIO.md` — provider setup for payments and AI

## Attribution

Based on **raviranjan-os** by Raviranjan Kumar
(https://github.com/raviranjankrmaurya/raviranjan-os), imported 2026-12-27
with credentials scrubbed on import. The original portfolio content and design
are Raviranjan's and ship as Shilp Template #1.
