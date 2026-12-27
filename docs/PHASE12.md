# Phase 12 — Simplification: clone admin panel + clone public panel, multiuser only

User final direction (2026-12-27): *"admin panel clone use now not do
extra anything and public panel same use not do extra only make
multiple user means use clone of raviranjan-os repo only add multiuser
code also same not do extra things"* — confirmed: **exact clone UI +
multiuser only, remove extra features.**

## Product now

| Route | What it is |
|---|---|
| `/` | Simple landing: name, one line, **Sign up / Log in** only |
| `/signup`, `/login`, `/forgot-password`, `/reset-password`, `/verify-email` | Auth, unchanged |
| `/dashboard` | Clone of the legacy admin panel dashboard view ("Platform Executive Telemetry" stat cards, real per-user counts) + publish controls |
| `/dashboard/*` | Clone admin-panel tabs (below), per-user |
| `/u/{username}` | Clone of the legacy public panel, that user's published snapshot |
| `/u/{username}/{slug}` | Redirects to `/u/{username}` (single portfolio) |
| `/super-admin` | Minimal platform totals (users, active users, published pages) |

## Dashboard = legacy admin panel clone

Source of truth: `frontend/public/admin_cms.html` +
`frontend/public/design-system.css` (dark tokens: canvas `#0a0a12`,
subtle `#0f0f1a`, card `#141421`, brand indigo `#5e5ce6`).

Same sidebar menubar groups, items and order as the clone:

- **Operating system** — Dashboard, Profile & Bio, Homepage Builder
  (draft preview + publish), Site Settings
- **Engineering** — Projects, Project Editor, Engineering Lab
- **Knowledge & career** — Skills Matrix, Internships & Career,
  Achievements & Certs, DSA Notes Repo
- **Writing & research** — Technical Writing, Research Papers,
  Contribution Stories
- **Operations & integration** — GeeksforGeeks (GFG), LeetCode Sync,
  GitHub Sync, Activity Stream, Integration Hub, Contact & CRM

Same brand header (`ADMIN` badge, "Personal Developer OS"), footer
user pill with Lock (logout), breadcrumb top header, stat-card grid.
Every tab is backed by the existing owner-scoped `/me` APIs (JWT owner
only); data shown is always the signed-in user's own.

Legacy items with **no per-user backend** are omitted instead of
faked: AI Assistant Config, Audit Logs, and the legacy dashboard
telemetry cards that needed external sync (GitHub commits, LeetCode
solved, GFG score, AI queries, resume downloads, health %). Their
slots show the user's real module counts. Education and social links
keep their existing pages/forms (Education under Internships &
Career navigation; social links inside Profile & Bio).

## Public panel = legacy public page clone

Source of truth: `frontend/public/index.html`. One design for every
user — there is no template selection anymore:

sticky nav (Projects / Activity / Experience / Coding / Research /
Contact) → status strip → hero (name pill, headline, bio, View
Projects / Contact / Resume / socials, `$ whoami` terminal strip) →
**01 · Identity / 02 · Core Tech Matrix / 03 · Availability** bento →
Featured Projects → Developer Activity (real snapshot counts) →
Skills → Internships, Experience & Credentials → Contribution
Stories → Coding Journey & DSA Notes → Research Hub → Engineering
Lab → Engineering Notes & Writing → Connected Profiles →
Let's Connect (contact form → owner's inbox).

Empty sections are omitted; no external GitHub/LeetCode numbers are
invented. A snapshot's stored `templateKey`/theme from the removed
template marketplace is ignored at render time.

## Removed from the product surface (UI/routes/nav only)

- Extra Tools menubar, Workspace, Platform / Deploy
- Render-style top bar, ⌘K command palette, + New menu, Upgrade/Pro
- Templates gallery + template/theme selection
- Billing UI, AI Studio UI, Analytics page
- Resume Builder / Resume Studio
- Multiple-portfolio UI (create/duplicate/premium upsell); one
  portfolio per user in the UI, `/u/{username}/{slug}` redirects
- Landing-page module/template/pricing marketing

Removed dashboard routes (`/dashboard/workspace`, `templates`,
`templates/preview`, `billing`, `ai-studio`, `analytics`, `platform`,
`resume-studio`) redirect to `/dashboard`.

## Honest scope note: backend dormant, not deleted

Phase 12 is a **frontend simplification only**. Backend billing, AI,
template-registry, analytics and multi-portfolio code — and all
existing user data, entitlements and additional portfolios — are
**not deleted**; they are dormant (no UI reaches them) so nothing is
destroyed and the simplification is reversible. The V16/V17 manual
migration notes from Phases 10–11 still apply to that dormant code
only; the single-portfolio product does not need them.

## Verification

- `web`: `npm run typecheck` clean; `npm run build` passed
  (36 routes; removed routes are 160 B redirects).
- Backend: **unchanged** in this phase (no Java files touched), so
  the Phase 11 suite result (178/178) stands; not re-run.
- Not runtime-tested against a live backend in this phase.
