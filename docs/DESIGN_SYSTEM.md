# Shilp — Design System

**Premium Enterprise SaaS** (Phase 9). Clean, restrained interface;
consistent spacing; strong typography hierarchy; subtle transitions; no
unnecessary gradients or decorative elements. Real data only — no fake
metrics, no decorative dashboards; unavailable data is labelled as such.

## Typography

Loaded via `next/font/google` in `web/src/app/layout.tsx`:

| Role | Family | Token |
|---|---|---|
| Headings | **Lexend** | `font-heading` (legacy `font-serif` aliases to it) |
| Interface (nav, buttons, inputs, labels, tables) | **Inter** | `font-sans` |
| Body copy | **Open Sans** | `font-body` (body default) |
| Technical data (stats, eyebrows, badges, code) | **Roboto Mono** | `font-mono` |

Headings get Lexend globally (`h1–h6` in `globals.css`); interface chrome
gets Inter; long-form copy inherits Open Sans from `body`.

## Iconography

- **Lucide React only** — never mix icon libraries, never emoji icons.
- Outline style, stroke width **1.75px** (`.lucide` rule in globals.css;
  2px maximum where a component sets it explicitly).
- Consistent sizes: **20px** in navigation/controls, **24px** for module
  and feature icons. Icons are semantic, with `aria-hidden` when a text
  label is present.

## Color and surfaces

Semantic tokens (`--bg/--surface/--raised/--ink/--muted/--faint/--line/
--accent…`) in `web/src/app/globals.css`, mapped in `tailwind.config.ts`.
Components use tokens, not raw hex (template specimens excepted).

- **Light**: slate-50 canvas, white surfaces, slate-900 ink, sky-600 accent.
- **Dark / admin**: the OneAIOS admin-panel palette from the legacy
  `admin_cms.html` — canvas `#10121a`, panel `#161924`, raised `#1f2430`,
  border `#232938`, accent sky `#38bdf8`.
- **Dashboard** always renders in the dark admin shell (`.admin-shell`
  token scope): grouped sidebar (Workspace / Modules / Content / Account),
  dense enterprise panels, flat cards (no heavy shadows), 6–10px radii.
- Template accents (ink/teal/amber/crimson/forest/slate) still scope via
  `data-accent`; light/dark template modes still force via `.light/.dark`.
- WCAG AA contrast, visible focus rings, `prefers-reduced-motion` honored.

## Surfaces

- **Landing** (`/`): restrained, product-led, template catalogue with
  honest pricing, clear signup path. No gradients.
- **Auth**: same tokens/typography, focused single-column panels.
- **Dashboard**: OneAIOS-style admin panel (above). Tabs: Overview,
  Showcase, Preview, Templates · Activity, Writing, Lab, Research,
  AI Studio, Inbox, Analytics · Experience, Education, Skills,
  Achievements · Billing, Settings (+ Super admin for super-admins).
  Module tabs show real owner data or an honest coming-soon state.
- **Public portfolio** (`/u/{username}`): template-defined identity,
  semantic HTML, fast render. Templates: Showcase Default, Minimal
  Developer, Modern Professional, Editorial (one-time), Technical
  Engineer (subscription), and **OneAIOS Developer** (free, Phase 9) —
  dark developer panels, numbered mono sections (01 · Identity,
  02 · Core Tech Matrix, 03 · Availability…), terminal motif, stat
  readouts counted from the published snapshot only.
- **Super-admin**: utilitarian, table-first, audit-friendly.

## Motion

Subtle CSS transitions only (hover, focus, disclosure). No decorative
animation on public pages; they must load fast and rank.
