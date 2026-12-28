# Phase 2 — Full-screen public page

- Navbar, status strip, main sections and footer: `w-full px-6 lg:px-12`; all `max-w-7xl` wrappers removed from `/u/{username}`.
- Boxed border removed: TemplateRenderer no longer wraps the page in a rounded bordered card; the template's negative-margin full-bleed hack removed with it. Hero/sections sit directly on the page background (grid+glow, both themes unchanged).
- Long paragraphs readable: hero bio, experience details, contact description capped at `max-w-prose`; contact form `max-w-3xl`.
- Grids use wide screens: projects/module sections `sm:2 lg:3 2xl:4`, skills `2xl:4`, activity counts `2xl:10` (one row), internships `2xl:3`. Activity provider cards stay max 3 across (only 3 providers).
- Side section dots kept at ≥1600px, moved to `right-3` inside the `lg:px-12` gutter so they never overlap content.
- Overflow guards: `overflow-x-clip` on the public shell plus existing min-w-0/overflow-wrap rules; heatmap keeps its own horizontal scroll.
- Resume page unchanged (readable A4 sheet, print layout).
- Last-synced fix: root cause was `MeIntegrationDto` not exposing `lastSyncAt` (backend stored it, frontend never received it). DTO + mapper now include it; Integration Hub also shows the sync response `fetchedAt` immediately without waiting for reload.

Responsive audit (code-level; live visual check after deploy): mobile px-6 single column, laptop lg:px-12 with 3-col grids, wide/2xl 4-col grids + dots; light/dark via existing tokens, no new colors. Typecheck + next build pass; MeModulesServiceTest pass.
