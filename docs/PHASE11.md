# Phase 11 — Render-style dashboard + premium multiple portfolios

Branch: `feat/phase11-render-dashboard-multi-portfolio`.
Backend commit `d5f673b`; frontend + this doc on top. Not pushed by the
build agent — owner reviews, then pushes/merges and deploys backend +
frontend together.

## What the user asked for

- Dashboard like the Render dashboard screenshot: left menubar, top bar
  with workspace switcher, **Search ⌘K**, **+ New** dropdown, Upgrade,
  help, avatar; Overview → Projects cards with a green
  "all services are up and running" strip and a dashed
  "+ Create new project" card.
- Admin panel stays the same as the raviranjan-os admin (same UI, same
  modules) — the two menubars (**Admin Panel** + **Extra Tools**) and
  every existing link are kept.
- Premium users can create **multiple portfolios**.
- Extra features where they fit (command palette, duplicate, copy link).

## Multi-portfolio rules

- **Free: 1 portfolio** — the default, public at `/u/{username}`.
- **Premium (active Pro subscription): up to 5 portfolios.** Additional
  portfolios are public at `/u/{username}/{slug}`.
- All portfolios render the **same owner content** (profile, projects,
  modules). Each portfolio has its own name, slug, template, theme
  (accent/mode), and publish state/snapshot — e.g. an engineering face
  and a design face over one dataset.
- Exactly one portfolio is the **default** (served at `/u/{username}`).
  The default cannot be deleted; make another portfolio default first.
- Creating beyond the plan: free → `403` code `PREMIUM_REQUIRED`;
  premium at 5 → `403` code `PORTFOLIO_LIMIT_REACHED`. The dashboard
  shows the premium upsell / limit message and links Billing; the
  server stays the source of truth for limits.
- Duplicate copies name/slug/template/theme as a new draft (counts
  toward the limit). Template entitlement rules still apply per
  portfolio (premium templates need purchase/subscription).

## API (owner from JWT, cross-user = 404)

- `GET /api/v1/me/portfolios` →
  `{portfolios:[{id,name,slug,isDefault,status,templateKey,themeOptions:{accent,mode},publishedAt,publicUrl,createdAt,updatedAt}], premium, limit, count}`
- `POST /api/v1/me/portfolios {name,slug,templateKey?,themeOptions?}` → 201
- `GET|PUT|DELETE /api/v1/me/portfolios/{id}` —
  `PUT {name,slug,templateKey,themeOptions,makeDefault}`
- `POST /api/v1/me/portfolios/{id}/duplicate|publish|unpublish`
- Public: `GET /api/v1/public/u/{username}` (default),
  `GET /api/v1/public/u/{username}/{slug}` (additional). Snapshot
  carries `portfolioSlug` / `portfolioName`.
- Contact: `POST /api/v1/public/u/{username}/contact` and
  `POST /api/v1/public/u/{username}/{slug}/contact` — same owner inbox,
  slug variant attributes the inquiry to that portfolio.
- Sitemap entries are now `{username, slug|null, updatedAt}`; slug
  entries become `/u/{username}/{slug}` sitemap URLs.

Existing single-portfolio endpoints (`/api/v1/me/portfolio` status /
publish / unpublish / preview) keep working against the default
portfolio; the Overview's PublishControls still uses them.

## Frontend

- `web/src/lib/api.ts` — `Portfolio` / `PortfolioList` types +
  `portfoliosApi` (list/create/get/update/remove/duplicate/publish/
  unpublish); `PublicPortfolio.portfolioSlug/portfolioName`;
  `contactApi.send(username, body, slug?)`.
- `web/src/app/dashboard/layout.tsx` — Render-style top bar:
  workspace switcher (`{username}'s Workspace`, My Workspace menu with
  public page / settings / billing), Search button opening the ⌘K
  palette, **+ New** dropdown (New Portfolio → `/dashboard?new=portfolio`
  create flow, New Article, New Project, Resume Builder, Browse
  Templates, Upgrade/Billing), **Upgrade** button → Billing (becomes a
  **Pro** badge when the portfolios list reports `premium`), help link,
  avatar menu (settings/billing/log out). Sidebar keeps both menubars
  on the dark `#0c0e14` admin shell with group labels, sky active
  state, and a plan card at the bottom.
- `web/src/components/command-palette.tsx` — ⌘K / Ctrl+K palette over
  all pages, modules, and create actions; arrow keys + Enter + Escape,
  mouse hover/click, `role="dialog"` + listbox semantics, focus trap
  via the existing `useDialog`.
- `web/src/components/portfolio-projects.tsx` — Overview **Projects**
  section: portfolio cards (name, public URL, status, template, theme,
  slug, published date, Default badge; green "Live — all services up
  and running" strip when PUBLISHED, draft strip otherwise), dashed
  "+ Create new portfolio" card opening the create form (name + slug
  auto-derived from name, optional template; free users see the Pro
  upsell and the server's `PREMIUM_REQUIRED` error links Billing;
  premium at limit sees the limit message). Card actions: Publish /
  Re-publish / Unpublish, Duplicate, Make default, Delete (non-default,
  inline confirm), Edit (modal: name/slug/template/accent/mode), Open
  public page, Copy link. If the portfolios endpoint fails, an error
  alert shows and the rest of the Overview still renders. Existing
  profile completion, default PublishControls, and module sections stay
  below; PublishControls remounts after card actions so statuses agree.
- Public slug route `web/src/app/u/[username]/[slug]/page.tsx` reusing
  the shared `components/showcase/public-portfolio-page.tsx` (extracted
  from the default route): per-slug canonical URL, title includes the
  portfolio name, JSON-LD `url` points at the slug page, 60s ISR,
  parent segment not-found/error boundaries. Contact forms pass
  `portfolioSlug` through the shared template contact section.
- `web/src/lib/public-portfolio.ts` — `fetchPublicPortfolio(username, slug?)`,
  `SitemapUsername.slug`; `web/src/app/sitemap.ts` emits slug URLs.

## ⚠️ V17 manual migration (Flyway still disabled)

`backend/src/main/resources/db/migration/V17__phase11_multi_portfolio.sql`

Flyway is still **disabled**. Hibernate `ddl-auto=update` adds the new
nullable columns automatically and the app keeps working before this
file runs (the service layer backfills name/slug/is_default on access,
so existing users see their single default portfolio immediately).
**But** the old `UNIQUE(owner_id)` constraint/index blocks a second
portfolio row, so apply V17 manually to the live DB (after a backup)
**before premium users create additional portfolios**:

```bash
psql "$DATABASE_URL" -f backend/src/main/resources/db/migration/V17__phase11_multi_portfolio.sql
```

The script is idempotent and safe to re-run; safe under Flyway on a
fresh DB. It backfills the existing portfolio as the default `main`
portfolio, drops the one-per-owner uniqueness, and adds
`UNIQUE(owner_id, slug)` + at-most-one-default partial unique index.

Deploy order: backend + frontend together (frontend assumes the
portfolios endpoint exists; it degrades to an error alert if not),
then apply V17 before announcing multi-portfolio to premium users.

## Verification

- Backend (previous step): `MultiPortfolioServiceTest` added with the
  backend commit; suite results recorded there.
- Frontend: `cd web && npm ci && npm run typecheck && npm run build`
  — see the build report for this branch (typecheck + production build
  must both pass; `/u/[username]/[slug]` appears in the route table).
- Manual checks after deploy: free account sees Pro upsell and
  `PREMIUM_REQUIRED` on create; premium account creates a 2nd
  portfolio, publishes it, `/u/{username}/{slug}` renders with correct
  canonical/title, contact from the slug page lands in the inbox,
  sitemap contains both URLs, ⌘K palette navigates, + New → New
  Portfolio opens the create form.
