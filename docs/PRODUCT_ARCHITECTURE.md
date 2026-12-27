# Shilp — Product Architecture

Shilp (शिल्प = craft) — "Craft your proof of work." A multi-user platform
where anyone registers, fills in their details through a dashboard, and gets
a public professional page at `/u/{username}`. Built from raviranjan-os;
its design is Template #1.

## User flow

1. `/` — public landing page: what Shilp is, template previews, pricing,
   Login / Sign up.
2. `/signup` → email verification → `/login`.
3. `/dashboard` — module picker; **Showcase** first. Users edit profile,
   projects, experience, education, skills, achievements, social links,
   media — forms only, no code. Draft vs published states; preview before
   publishing.
4. `/u/{username}` — public page. Published data only, selected template,
   SEO/Open Graph metadata, canonical URL, sitemap entry. Private email,
   phone, account ids and billing data never appear.
5. `/super-admin` — platform owner only: users, templates, pricing,
   subscriptions, purchases, transactions, coupons, entitlements, audit
   logs, system health, announcements, support.

## Modules

One account, one normalized dataset; modules are views/tools over it.

- **Showcase** — public portfolio (the former "Portfolio-OS"), templates,
  publish/unpublish. First module.
- **Resume Studio** — resume builder/PDF generated from profile data.
- **Writing** — articles/blog (backend `Article` exists today).
- **Lab** — experiments, DSA/coding notes, research (entities exist today).
- **Signals** — GitHub/LeetCode/GFG integrations and activity telemetry
  (providers exist today, single-user).
- **Inbox** — contact inquiries from the public page (exists today).
- **AI Studio** — bio/project/resume/headline suggestions; user reviews and
  approves, nothing is overwritten silently; usage limits and logs.
- **Templates** — registry + marketplace: free, one-time purchase
  (permanent entitlement), subscription (access while active).
- **Analytics** — real page views, unique visitors, referrers, devices.
  No fabricated numbers, ever.

## Roles

- `USER` — own dashboard and content only.
- `SUPER_ADMIN` — platform control panel; every action permission-checked
  and audit-logged.
- `STAFF` (designed for, not built) — limited support permissions without
  full super-admin.

## Tenancy model (the core rule)

Modular monolith, shared database, row-level ownership:

- Every private content row carries `owner_id` (FK to `users.id`).
- Ownership is derived from the authenticated identity on the server.
  A `user_id` sent by the browser is never trusted.
- Every read/write of user content is scoped by `owner_id`; cross-user
  access is tested explicitly (Phase 8).
- Public rendering reads a published snapshot for one username; cache keys
  are per-user and invalidated on publish. Private dashboard responses are
  never shared-cached.

## Current state vs target

Today (Phase 2 complete): registration/login/refresh, email verification
and password-reset APIs, `users` + `owner_id` ownership, and an
owner-scoped `/api/v1/me/profile` + `/api/v1/me/projects` API. Dashboard
UI is Phase 3, the public `/u/{username}` engine Phase 4; the public site
still serves the single-owner portfolio. Auth email is dev log-only until
Phase 3 wires a provider. See `IMPLEMENTATION_PLAN.md`.

## Architecture

- Backend: Java 21 / Spring Boot modular monolith. Target packages:
  `auth, users, profiles, portfolio, projects, experience, education,
  skills, achievements, templates, publishing, billing, subscriptions,
  entitlements, media, analytics, notifications, ai, admin, audit,
  integrations`. Business logic in services, not controllers.
  (Today's code is layered `controller/service/repository/domain`; packages
  are reorganized incrementally as modules become multi-user, not in a
  big-bang rewrite.)
- Frontend: current static site = Template #1. Landing/auth/dashboard will
  be Next.js + TypeScript (Phase 3). Templates are trusted components that
  consume normalized portfolio data; user-uploaded JS is never executed.
- Infra: Vercel (frontend), Render (backend), Neon PostgreSQL, Redis/Upstash
  (cache + rate limiting), S3-compatible/Cloudinary (media), Resend (email).
