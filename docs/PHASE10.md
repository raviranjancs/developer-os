# Phase 10 — All legacy modules + Workspace panel

Every legacy raviranjan-os module is now multi-user in Shilp, inside ONE
new dashboard tab: **Workspace** (`/dashboard/workspace`), a Render-style
panel. Existing tabs (Showcase, Templates, AI Studio, Billing, Inbox,
Analytics, Experience, Education, Skills, Achievements, Settings) are
unchanged. Old Writing/Lab/Research/Activity routes redirect into
Workspace sections.

## Workspace sections

- **Overview** — service cards from real data only: frontend origin,
  backend `/actuator/health`, publish status/template/public URL,
  30-day analytics, account/plan, inbox counts.
- **Writing** — Articles CRUD with Drafts/Published views.
- **Engineering Lab** — experiments CRUD, backlog view.
- **Research** — papers CRUD, in-progress/published views.
- **DSA** — problems + solution notes CRUD, progress counts from own data.
- **Contribution Stories** — CRUD + by-repository view.
- **Integrations** — GitHub / LeetCode / GeeksforGeeks username connect,
  profile links. No stats sync yet (honest state, no invented numbers).
- **Resume Builder** — generated from real Showcase data, section
  toggles, print/Save-as-PDF view.
- **Platform / Deploy** — analytics, publish/deploy status, plan summary.

## API (owner from JWT, cross-user = 404)

`GET/POST /api/v1/me/{articles,lab,research,dsa-problems,dsa-notes,stories}`,
`GET/PUT/DELETE /api/v1/me/<module>/{id}`,
`GET /api/v1/me/integrations`, `PUT|DELETE /api/v1/me/integrations/{provider}`
(GITHUB/LEETCODE/GFG only; credentials never exposed).

## Public page

Publish snapshot now includes published articles, lab (ACTIVE/COMPLETED),
research (not ARCHIVED), DSA problems+notes (no solution code), stories,
and connected profile links. OneAIOS Developer and Showcase Default
templates render these sections when present; empty sections omitted.
Pre-Phase-10 snapshots still deserialize (missing lists → empty).

## Migration

`V16__phase10_integration_per_owner.sql` drops the legacy global unique
constraint on `integration_accounts.provider` (it blocked a second user
connecting GitHub) and adds per-owner uniqueness. Flyway is disabled:
apply V16 manually to the live DB before a second user connects a
provider that already has a row.

## Verification

Backend: 172 tests passed (12 new: owner isolation, slug/publish rules,
snapshot visibility/privacy, old-snapshot compatibility).
Web: typecheck + build passed (36 routes). Not yet runtime-tested
against the live backend.

## Gaps

- Integration stats sync (GitHub/LeetCode/GFG numbers) not wired per-user.
- Clearing a field in an edit form does not clear it server-side
  (existing compact() behaviour).
- Signals module remains coming soon.
