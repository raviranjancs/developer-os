# VEYRA Phase 3 — Dashboard Shell

Frontend only. **No database or auth changes** — preferences persist in
`localStorage` (`veyra_sidebar_collapsed`, `veyra_workspace`, theme).

## What was inspected
Existing shell (single sidebar, workspace switcher, notification bell,
mobile bottom nav), the dormant ⌘K palette (pointed at removed
workspace/templates/AI-Studio routes, hard-coded dark colours), and the
overview page (real module counts only). APIs reused: `/me`,
`/me/profile`, `/me/portfolio`, `/me/posts`, `/me/projects`,
`/me/organizations`, `/me/billing`, `/me/ai/usage`.

## Implemented
- **Navigation groups** per master spec: Workspace / Identity / Create /
  Developer / Business / Manage / Account (+ Platform for super-admin).
  Only real routes are linked. Explore, Media Studio, Business
  Analytics and Templates are honest **Soon** items linking to Premium.
- **Collapsible sidebar** (desktop): icon rail with tooltips, preference
  persisted in localStorage. Mobile keeps the drawer.
- **Workspace switcher** (Phase 2, unchanged honest scope: selection
  only, dashboard data stays personal until org-scoped modules).
- **Global search + Cmd/Ctrl+K palette**: topbar Search button and
  keyboard shortcut open the palette; items regrouped to the new nav
  groups, dormant routes removed, theme-token colours (light + dark).
- **Notification center**: existing bell/drawer in the topbar.
- **Create menu**: New post / project / article / organization /
  business portfolio. **Avatar menu**: account, public page,
  subscription, log out. Both close on outside click / Escape.
- **Breadcrumbs**: Brand › Group › Page from the active nav item.
- **Overview widgets (real data only)**: welcome, quick actions,
  publication status, recent posts (likes/comments), recent projects,
  organizations (role + member count), subscription status, AI usage
  (used/limit this month, BYOK state). Each widget loads independently;
  a failed fetch shows "unavailable" — never invented numbers. Existing
  stat cards, profile-completion checklist, publish controls and inbox
  card kept.
- **Mobile bottom nav**: Home / Create / Inbox / Profile / Menu.

## Verification
- `npm run typecheck` clean; `npm run build` passed.
- Backend untouched, so backend tests not re-run.
- Live visual check after deploy: collapse persistence, ⌘K, create/avatar
  menus, breadcrumbs, overview widgets with real account data, mobile
  bottom nav, light + dark.

## Known limitations
- Workspace switching is selection-only (org tenant data arrives with
  org-scoped modules in later phases).
- Global search covers dashboard pages/actions; people/post discovery
  search is Social Phase C.
- Collapsed preference also applies to the mobile drawer (icon rail).
- No dashboard-preference table yet (localStorage per device, by design
  for this phase — DB change needs owner approval).

## Next phase proposal
Phase 4 — Portfolio & Publishing (incl. pending CRUD audit +
multiple-portfolios report), stop for review.
