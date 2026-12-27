# Shilp — Design System

Direction: premium, editorial, engineered — comparable in care to Linear,
Framer, Raycast, Vercel. Original decisions, not copies. The existing
raviranjan-os design is preserved as **Template #1**; the SaaS dashboard
gets its own refined system in Phase 3. This document is the contract both
must satisfy.

## Non-negotiables

- No generic purple-blue gradients everywhere, excessive glassmorphism,
  floating circles, neon borders, repetitive rounded cards, emoji as icons,
  default browser fonts, inconsistent spacing, or animation that hurts
  usability. Premium = typography, hierarchy, spacing, micro-interactions,
  speed, accessibility, empty states, responsive layouts.
- Real data only: no fake metrics, no decorative dashboards. Unavailable
  data is labelled unavailable.

## Typography

- UI/body: Geist Sans (fallback Inter). Display/editorial headings:
  Instrument Serif or Space Grotesk — pick one per surface. Technical
  metadata/numbers: Geist Mono.
- Max two families per surface. Define weights, tracking, line-height and
  responsive scale as tokens; no ad-hoc font sizes.

## Iconography

Lucide (or Phosphor/Tabler — one set, consistently). Consistent stroke
weight, sizing and optical alignment; icons are semantic, not decorative;
tooltips for unfamiliar actions; professional empty-state illustrations.

## Color and surfaces

Semantic tokens, not raw hex in components: deep ink/charcoal, warm
off-white, muted neutral gray, one strong accent, plus success / warning /
danger / info. Light and dark mode, accessible contrast (WCAG AA),
visible focus indicators, consistent hover/disabled states. Shape tokens
for buttons, inputs, cards, dialogs, navigation, badges — subtle radii,
refined borders, layered surfaces; not everything is a pill.

The current static frontend already tokenizes color in
`frontend/public/design-system.css` — extend that system rather than
forking it, and carry the tokens into the Phase 3 Next.js app.

## Motion

Meaningful only: page transitions, dropdowns, hover states, chart entry,
loading skeletons. CSS transitions first; Framer Motion where compatible.
Respect `prefers-reduced-motion`. No performance-heavy effects on public
portfolio pages (they must load fast and rank).

## Surfaces

- **Landing** (`/`): editorial, product-led, template previews, pricing,
  clear signup path. Not a generic AI SaaS layout.
- **Dashboard**: sidebar + top bar (search, notifications, preview, publish
  status, account). Dense but calm; works on desktop, tablet, mobile.
- **Public portfolio** (`/u/{username}`): template-defined identity,
  semantic HTML, fast render, share-ready metadata. Template #1 keeps the
  original Raviranjan.OS look and content structure.
- **Super-admin**: utilitarian, table-first, audit-friendly.
