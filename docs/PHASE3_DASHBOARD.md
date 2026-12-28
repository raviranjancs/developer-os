# Phase 3 — Dashboard UI (single menu, solid blue, live preview)

Branch `feat/phase3-dashboard-blue-single-menu`, built on Phase 2
full-screen. No DB/auth changes. Stop after this phase for user testing.

## One solid blue #2563EB
- Dashboard (`.admin-shell`) accent token is now #2563EB in BOTH
  themes; public page accent unchanged. Buttons (`.btn-primary`),
  active menu item, brand mark, avatar, public-page topbar button and
  Live Preview controls are solid #2563EB with white text
  (contrast ≈5.2:1), hover #1D4ED8.
- Blue text on light surfaces; in dark theme small accent-coloured
  text uses #93c5fd for readable contrast (solid buttons/active keep
  white-on-#2563EB).
- No gradients/glow in the dashboard: `shadow-glow` removed from
  primary buttons, active nav and resume actions; billing indigo
  buttons/highlights converted to the same blue. Semantic warning
  amber (email-verify, payments notice) kept.

## One clear menu
- Removed the Zoho icon rail, second admin sidebar and far-right
  action rail. One left sidebar (w-72), grouped:
  Portfolio (Dashboard, Profile & Bio, Homepage Builder, Live
  Preview, Resume, Projects, Project Editor, Skills, Internships &
  Career, Achievements & Certs, DSA, Lab, Writing, Research,
  Stories) · Connect & activity (GitHub/LeetCode/GFG Sync,
  Integration Hub, Activity Stream, Contact & CRM, Analytics, Audit
  Logs) · Coming soon (Growth, Customers, Tasks — Soon badge, link to
  Premium) · Account & settings (Premium ₹199/mo, AI Assistant
  Config, Site Settings, Account) · Platform (Super Admin, if role).
- All previous routes/functions kept; query/hash-aware single active
  item preserved.
- Topbar: breadcrumb, notifications, Ask AI, theme toggle, blue
  `/u/{username}` button, profile avatar → Account. Sidebar footer:
  user + Lock/logout.
- Mobile: hamburger drawer (same single menu) + bottom nav
  Home / Preview / Inbox / Profile / Menu.

## Live Preview (`/dashboard/live-preview`)
- Published mode: iframe of the real `/u/{username}` page — exact
  visitor view. Draft mode: unpublished draft payload rendered with
  the same template, clearly labelled "visitors cannot see this".
- Desktop/mobile (390px) device toggle, Refresh, Publish shortcut,
  Open live. Live/Draft status badge from the real publish status;
  Published toggle disabled with explanation when not published.
- Honest note: draft mobile frame is width-constrained; exact mobile
  breakpoints apply on the published iframe/page.

## Verification
- `npm run typecheck` clean, `npm run build` passed
  (`/dashboard/live-preview` route included).
- Live visual check after deploy: single sidebar both themes,
  active item solid blue, topbar actions, mobile drawer/bottom nav,
  Live Preview published iframe + draft + device toggle.
