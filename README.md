# Shilp — Craft your proof of work

Shilp is a multi-user portfolio SaaS being built from
[raviranjan-os](https://github.com/raviranjankrmaurya/raviranjan-os) by
Raviranjan Kumar. The original single-user portfolio design becomes
**Template #1**; the platform around it is new.

> **Status (2026-12-27): Phase 8 — production readiness — complete on
> branch `feat/phase8-production-readiness`** (Phases 1–7 merged to
> `main`). All eight master-spec phases are built: multi-user auth,
> dashboard, public `/u/{username}` publishing, 6 templates, billing/
> entitlements (sandbox + Razorpay/Stripe adapters, keys pending),
> AI Studio (Gemini + BYOK, key pending), and production hardening —
> **full backend suite green (160/160)**, CI workflow prepared (owner to add the file — GitHub App lacks workflows permission),
> security headers, locked-down actuator/Swagger, per-user analytics,
> super-admin overview, Docker/compose stack, E2E smoke script, and a
> deployment runbook. What remains is owner-only go-live: domain,
> production secrets/credential rotation, Neon/Upstash/Resend setup,
> payment keys, and Flyway enablement on the real database — see the
> checklist in `docs/DEPLOYMENT_GUIDE.md`.
> Phases 9–10 (design system, all legacy modules + Workspace) merged
> after that status. **Phase 11** (Render-style dashboard top bar +
> ⌘K palette, premium multiple portfolios — free 1 / Pro 5) is on
> branch `feat/phase11-render-dashboard-multi-portfolio`; see
> `docs/PHASE11.md`, including the manual V17 migration note.

## Product shape

```
 /                  public landing page (login / sign up)          [web/, Phase 3]
 /signup, /login    account creation + email verification          [web/, Phase 3]
 /dashboard         per-user dashboard, fill in details, no code   [web/, Phase 3]
 /u/{username}      public page, published data only, per template [web/, Phase 4]
 /u/{username}/{slug} additional portfolio page (premium, Phase 11)
 /super-admin       platform owner: overview, templates, billing  [Phases 5-8]
```

### Modules (one account, one dataset)

| Module | What it is | Status |
|---|---|---|
| **Showcase** | Public portfolio at `/u/{username}`, templates, publish/unpublish | Live (Phase 4): Template #1 multi-user, publish/preview/inbox |
| Billing | Template purchases, subscription, coupons, entitlements | Backend live (Phase 6): sandbox/Razorpay/Stripe providers, verified webhooks; real keys pending |
| Resume Studio | Resume builder/PDF from the same profile data | Planned |
| Writing | Articles/blog on the public page | Backend exists (articles), per-user later |
| Lab | Experiments, DSA/coding notes, research | Backend exists, per-user later |
| Signals | GitHub / LeetCode / GFG integrations + activity | Exists (single-user), per-user later |
| Inbox | Contact inquiries from the public page | Live (Phase 4): per-user dashboard inbox with status triage |
| AI Studio | Bio/headline/project/skill/SEO suggestions + portfolio review, user-approved only | Live (Phase 7): Gemini + BYOK, quotas; platform key pending |
| Templates | Free + one-time purchase + subscription templates | Backend live (Phases 5–6): registry, catalogue, selection/theme, premium preview, super-admin CRUD, purchases/subscriptions/entitlements/coupons (sandbox + Razorpay/Stripe, keys pending) |
| Analytics | Real views/referrers per user | Live (Phase 8): dashboard analytics from recorded page views |

## Stack (verified from code)

- **Backend:** Java 21, Spring Boot 3.3.4, Spring Security + JWT, Spring Data
  JPA, PostgreSQL, Redis, Flyway (present, currently disabled — see
  `docs/DATABASE_ARCHITECTURE.md`), Actuator, springdoc/OpenAPI.
- **Frontend:** `web/` is the Shilp app (Next.js App Router + TypeScript +
  Tailwind + Lucide): landing, auth, dashboard, public `/u/{username}`
  pages with SEO/sitemap/robots. `frontend/public/` remains
  the static Template #1 site served by a small Node server with Vercel API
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
