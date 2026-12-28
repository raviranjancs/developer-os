# VEYRA Phase 4 — Step 1–2: CRUD audit + multi-portfolio report

Status: **implemented after owner approval (2026-12-28).** §3 expand-step:
portfolio_id partition (V23 idempotent backfill), X-Portfolio-Id content
scoping, deep-copy duplicate, Free 1/Premium 5 race-safe, downgrade
LOCKED preserving content, public /u/{username}/{slug}, My Portfolios UI.
Contract step (NOT NULL/composite FK) pending live-DB verification.

## 1. CRUD audit (all dashboard modules)

Legend: C R U D · ✓ present · ✗ missing · — n/a by design · ◐ partial.
Backend paths are `/api/v1/me/...` unless noted. Legacy `/api/admin/*`
controllers exist but the web dashboard does not use them.

Generic engine: `web/src/components/crud.tsx` (`CrudSection` +
`collectionApi()`) gives full create/list/update/delete with a
delete-confirmation modal for 13 segments. Read is list-only in the UI
(backend `GET /{id}` exists, unused).

| Module | Backend C R U D | Frontend | Gaps found |
|---|---|---|---|
| Profile + avatar | — ✓ ✓ ◐ | `/dashboard/showcase` | Avatar delete had no confirm → **fixed** |
| Projects | ✓✓✓✓ | showcase CrudSection | None |
| Project sub-resources (milestones/tasks/decisions/changelog) | ✓✓✓✓ | `project-subresources.tsx` | **Edit missing → fixed** (backend PUT was unused) |
| Skills / Experience (+internships) / Education / Achievements / Certifications / Social links | ✓✓✓✓ | CrudSection pages | None (internship = employmentType, by design) |
| Articles / Lab / Research / DSA (+notes) / Stories | ✓✓✓✓ | `module-crud.tsx` sections | None |
| Homepage builder | — ✓ ✓ — | `/dashboard/preview` | Singleton, C/D n/a |
| Site settings | — ✓ ✓ — | `/dashboard/settings` | Blank value clears; acceptable |
| Integrations (GitHub/LeetCode/GFG) | ◐ ✓ ✓ ✓ | ProviderCard, two-step disconnect confirm | None |
| AI config (BYOK) | — ✓ ✓ ◐ | `/dashboard/ai-config`, key removal staged with Undo | `DELETE /ai/key` unused; save-payload removal equivalent |
| Resume | — ◐ ◐ — | `/dashboard/resume`, generated + settings overrides | Section order/hide is local state, **not persisted** (open) |
| Account | — ✓ ✓ ✗ | `/dashboard/account` | **No email change, no account deletion** (open — auth change, needs approval) |
| Notifications | — ✓ ◐ ✓ | Bell slide-over | Delete had no confirm → **fixed** |
| Inbox (enquiries) | ◐ ✓ ✓ ✗→✓ | `/dashboard/inbox` | **Delete missing → fixed** (`DELETE /api/v1/me/inbox/{id}`, soft delete, owner-scoped, confirm in UI) |
| Analytics / Audit logs | — ✓ — — | read-only pages | Intentional |
| Organizations | ✓✓✓✓ | `/dashboard/organizations`, type-slug delete confirm | Invite revoke/decline had no confirm → **fixed** |
| Business portfolio | ✓✓✓✓ | `/dashboard/business` | Delete-business UI missing → **fixed** (confirm-guarded) |
| Business services/products/gallery/testimonials | ✓ ◐ ✓ ✓ (read embedded in GET `/business`) | ListEditor | **Edit missing + delete no confirm → fixed** for all four kinds (edit reuses draft form, Save/Cancel, re-publish note) |
| Social posts / comments | ✓✓✓✓ | `/social/create`, `/p/[id]`, delete confirms | Comment edit is a raw `prompt()` (open, minor) |
| Social likes/saves/follows/autoshare | toggles | PostCard / profile / `/social` | Unfollow immediate — reversible, fine |
| Billing | ◐ ✓ ◐ — | `/dashboard/billing`, cancel confirm | Super-admin coupons/entitlements backend has no UI (open) |
| Multi-portfolios | ✓✓✓✓ + duplicate/publish | `portfolio-projects.tsx` exists but **imported by no route** (dormant UI, live backend) | See §2 |

### Fixes shipped in this step

1. **Business items edit** — services, products, gallery, testimonials:
   Pencil edit pre-fills the form, Save changes / Cancel edit, wired to the
   existing backend `PUT /api/v1/me/business/{kind}/{id}`; delete now asks
   `window.confirm` with the item name. Delete-business button added
   (confirm-guarded, uses existing `DELETE /api/v1/me/business`).
2. **Project sub-resources edit** — milestones/tasks/decisions/changelog:
   edit state + `projectSubresourcesApi.update()` (PUT), Save/Cancel;
   delete confirm already existed.
3. **Inbox delete** — new owner-scoped soft delete:
   `PortfolioService.deleteInboxItem` (cross-user id = 404, sets
   `deletedAt`), `DELETE /api/v1/me/inbox/{id}`, `inboxApi.remove()`,
   Delete button with confirm; list updates without reload. Test:
   `inboxDeleteIsOwnerScopedSoftDelete`.
4. **Delete confirms** — avatar remove, notification delete, organization
   invite revoke and invite decline.

### Open CRUD gaps (not fixed here, by design/approval)

- Account email change + account deletion (auth change — ask first).
- Resume section order/hide persistence.
- Comment edit `prompt()` → inline form.
- Super-admin billing (coupons/entitlements) UI.
- Orphaned `portfolio-projects.tsx` / dormant templates, workspace,
  AI-studio routes (redirect to dashboard) — route or remove only after
  the §3 decision.

## 2. Multi-portfolio: does the backend separate content per portfolio?

**No.** Multiple `portfolios` rows exist and Free 1 / Premium 5 is
server-enforced at creation, but a portfolio is only a *publication shell*
(name, slug, template, theme, status). All content is owner-scoped and
shared across every portfolio of that user — stated in code
(`Portfolio.java`: "content stays in the owner-scoped content tables
(shared across a user's portfolios)").

Evidence:

- Across all entities, `portfolio_publications` is the **only** table with
  a `portfolio_id` column. Every content service signature is
  `(UUID ownerId, …)`; there is no portfolio parameter in content CRUD.
- Owner-scoped and shared: profile/avatar/cover/visibility, social links,
  projects (+ sub-resources via project), skills/categories,
  experiences (incl. internships), education, achievements,
  certifications, articles, lab, research, DSA + notes, stories, homepage
  sections, site settings + resume settings, integrations + activity
  cache, AI config, contact inbox (slug contact discards which portfolio),
  analytics (slug only in a `page_slug` string), template preference.
- User/global-scoped: social posts/comments/likes/saves/follows, business
  portfolio (separate aggregate, one per user, children carry
  `business_id` — the model to copy), organizations, templates/plans/
  coupons, legacy null-owner sync tables.
- Backend multi-portfolio API is **live**
  (`GET/POST /api/v1/me/portfolios`, duplicate/publish/unpublish,
  `GET /api/v1/public/u/{username}/{slug}`); the web UI is dormant
  (`portfolio-projects.tsx` imported nowhere, `/u/[username]/[slug]`
  redirects to `/u/{username}` — Phase 12 single-portfolio decision).
- Publish builds the snapshot from owner-scoped queries; only
  slug/name/template/theme differ per portfolio. Duplicate copies only
  name/theme/template. Preview exists only for the default portfolio.
- Limits: `FREE_PORTFOLIO_LIMIT=1`, `PREMIUM_PORTFOLIO_LIMIT=5`, enforced
  in `createPortfolio` (403 `PREMIUM_REQUIRED` /
  `PORTFOLIO_LIMIT_REACHED`); duplicate routes through create.
  `isPremium` = any subscription granting access (plan_key not checked).
  Gaps: count-then-insert race (concurrent creates can exceed 5), limit
  checked only on create, **downgrade does nothing** (extras stay
  published/editable), reserved slugs omit `resume`/`posts` which collide
  with real web routes.

## 3. DB design proposal — each portfolio owns its content (NOT implemented)

Principle: keep `owner_id` (auth/audit), add `portfolio_id` as the
content partition key, enforce `(portfolio_id, owner_id)` consistency in
the DB.

### 3.1 Schema

- `portfolios`: `UNIQUE(id, owner_id)`, `deleted_at`, `visibility`,
  `content_version`; unique `(owner_id, lower(slug))`, partial unique
  one-default; reserve `resume`/`posts` slugs.
- Add `portfolio_id` (+ index `(portfolio_id, display_order)`) to:
  `profiles` (unique), `projects`, `skill_categories`, `skills`,
  `experiences`, `education`, `achievements`, `certifications`,
  `articles`, `lab_experiments`, `research`, `dsa_problems`,
  `contribution_stories`, `homepage_sections`, `site_settings`,
  `ai_configurations` (unique). Denormalized on children: `social_links`,
  project sub-resources, `dsa_notes`, `user_avatars` (unique),
  `project_technologies` (same-portfolio composite FKs).
- Attribution (nullable, `ON DELETE SET NULL`): `contact_inquiries`,
  `analytics_events`, `ai_query_logs`, `notifications`, `social_posts`.
- Account-level, not duplicated: integration credentials + stats cache
  stay per owner; add `portfolio_integrations(portfolio_id,
  integration_account_id, enabled, display_order)`. BYOK key + AI quota
  stay per user; AI persona/config per portfolio.
  `user_template_preferences` retires into `portfolios.template_key`.
- Uniqueness rescoped to `(portfolio_id, slug/name/key)`; drop global
  slug uniques (articles/lab/research). Tags: global canonical taxonomy
  recommended.
- Business + organizations unchanged, excluded from the 5. Org-owned
  portfolios explicitly out of scope until asked.

### 3.2 Migration (expand → backfill → contract)

1. Preconditions: backup; confirm V11/V17 applied on live DB (Flyway is
   disabled, `ddl-auto=update` — consider enabling Flyway/baseline first).
2. Expand: nullable `portfolio_id` + indexes; dual-write code, reads
   still by owner.
3. Backfill: ensure default portfolio per user; batch-update
   `portfolio_id = default_portfolio(owner_id)`; verify zero nulls for
   owner-not-null rows; legacy null-owner rows reported, not guessed.
4. Contract: composite FK `(portfolio_id, owner_id) → portfolios(id,
   owner_id)` CASCADE for content / SET NULL for attribution; `NOT NULL`;
   swap unique indexes; switch reads to `findByPortfolioId…`.
5. Duplicate becomes deep-copy (new ids, remapped FKs) in one
   transaction; create offers blank / copy-from-default.

### 3.3 API / URL / publish

- Nest content under `/api/v1/me/portfolios/{portfolioId}/…` with one
  `requireOwnedPortfolio` guard (404 cross-user); legacy `/me/…` aliases
  to default for one release.
- URLs unchanged: default `/u/{username}`, others
  `/u/{username}/{slug}` (+ slug resume/activity/Ask-AI/contact, today
  default-only). Restore `[slug]` page + portfolio switcher so editing
  context is explicit. This replaces the Phase 12 single-portfolio
  decision in `docs/PHASE12.md`.
- Snapshot gains `schema_version`, `content_hash`, `published_by`;
  publish/preview per portfolio; sitemap/cache/analytics/inbox keyed by
  `portfolio_id`.

### 3.4 Entitlement (Free 1 / Premium 5, server-side)

- Single `PortfolioEntitlementService.limitFor(userId)` from subscription
  **plan_key**; checked at create, duplicate, restore, publish. Count
  non-deleted only.
- Concurrency: user-row `SELECT … FOR UPDATE` or advisory lock inside
  the create transaction before count+insert.
- Downgrade (recommended): never delete content; extras become `LOCKED`
  — last snapshot served for a grace period, then hidden; edit/publish
  blocked with `PREMIUM_REQUIRED`; restored on re-upgrade. Reconciled by
  billing webhook + periodic job. Needs owner decision (§3.5).

### 3.5 Decisions needed before implementing

1. Downgrade: grace-then-hide (recommended) vs immediate unpublish vs
   keep-live (current accidental behaviour).
2. New portfolio: blank / copy default / user chooses (recommended:
   choose, default copy profile only).
3. Identity fields per portfolio (recommended, account fallback) vs
   always shared.
4. Social + business stay user-level/outside the 5 (recommended)?
5. Legacy null-owner content: assign to default portfolio or retire?

## 4. Verification

- Backend tests, web typecheck and build: see phase report / commit.
- No DB schema or auth changes; inbox delete uses the existing
  `deleted_at` soft-delete column.
