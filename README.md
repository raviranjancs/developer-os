# Shilp — Craft your proof of work

Shilp is a multi-user portfolio SaaS being built from
[raviranjan-os](https://github.com/raviranjankrmaurya/raviranjan-os) by
Raviranjan Kumar. The original single-user portfolio design becomes
**Template #1**; the platform around it is new.

> **Status (2026-12-27): Phase 7 — AI Studio — complete on branch
> `feat/phase7-ai-studio`** (Phases 1–6 merged to `main`).
> Publishing is live end to end: owners preview their draft, publish /
> re-publish / unpublish from the dashboard, and get a public Showcase at
> `/u/{username}` (server-rendered from the published snapshot, SEO +
> OpenGraph + JSON-LD Person, contact form into the owner Inbox,
> `sitemap.xml` / `robots.txt`). Phase 5 adds the template registry
> (3 free + 2 premium templates, public catalogue, owner template/theme
> selection, preview-before-applying incl. premium, super-admin template
> management with audit logs). Phase 6 adds billing/entitlements:
> one-time template purchases (permanent) and a ₹199/mo subscription
> via sandbox (dev/test only, refused in prod), Razorpay or Stripe —
> granted only from signature-verified webhooks, never from a frontend
> redirect; checkout is 503 until a real provider's keys are set
> (see `docs/BILLING.md`). Phase 7 adds AI Studio: suggestion-only
> bio/headline/project/skill/SEO generation + deterministic portfolio
> review, Gemini provider, encrypted bring-your-own-key, free/pro
> usage quotas; 503 until `GEMINI_API_KEY` is set or a user adds
> their own key (see `docs/AI_STUDIO.md`).
> The Next.js app in `web/` also provides the landing page,
> signup/login/forgot/reset/verify flows, and the dashboard (overview,
> Showcase editor, experience, education, skills,
> achievements/certifications, Inbox, settings) wired to owner-scoped
> `/api/v1/me/**` APIs. Auth email sends via Resend when `RESEND_API_KEY`
> + `SHILP_MAIL_FROM` are set, otherwise it stays dev log-only.

## Product shape

```
 /                  public landing page (login / sign up)          [web/, Phase 3]
 /signup, /login    account creation + email verification          [web/, Phase 3]
 /dashboard         per-user dashboard, fill in details, no code   [web/, Phase 3]
 /u/{username}      public page, published data only, per template [web/, Phase 4]
 /super-admin       platform owner: templates (users, billing later) [Phase 5 backend]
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
| Analytics | Real views/referrers per user | Events exist; per-user later |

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

- Shilp web app: `cd web && cp .env.example .env.local && npm install && npm run dev` → http://localhost:3000
- Template #1 static site (compose): http://localhost:3000
- Admin CMS: http://localhost:3000/admin
- API / Swagger UI: http://localhost:8080/swagger-ui.html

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
- `docs/DEPLOYMENT_GUIDE.md` — env vars, Render/Vercel/Neon/Redis, rollback

## Attribution

Based on **raviranjan-os** by Raviranjan Kumar
(https://github.com/raviranjankrmaurya/raviranjan-os), imported 2026-12-27
with credentials scrubbed on import. The original portfolio content and design
are Raviranjan's and ship as Shilp Template #1.
