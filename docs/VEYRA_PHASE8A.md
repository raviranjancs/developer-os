# VEYRA Phase 8A — Resume templates/persistence + Writing Studio

Branch: `feat/phase8a-studios` (backend + frontend + snapshot-gap commits, not pushed).

## Backend contract (already on this branch)

- `GET|PUT /api/v1/me/resume-preferences` — per active portfolio
  (`X-Portfolio-Id`, absent = default). Body/response:
  `{ template: "classic"|"modern"|"minimal", sectionOrder: string[],
  hiddenSections: string[] }` over the six sections
  `summary, skills, experience, projects, education, credentials`.
  GET returns defaults when unset; unknown/duplicate values are 400.
- Articles (`/api/v1/me/articles`) gain `tags: string[]` (max 10, each
  max 50 chars; `null` = unchanged on update, `[]` = clear) alongside
  the existing `DRAFT|PUBLISHED|ARCHIVED` status.
- `GET /api/v1/public/u/{username}/articles/{slug}` — PUBLISHED only;
  draft/archived, private profile, locked/deleted portfolio and
  another user's slug are all 404. Read live, not from the snapshot.
- Migration `V28__phase8a_resume_preferences_article_tags.sql`
  (idempotent; Flyway still disabled — apply manually after backup,
  same as V23–V27).

## Frontend — Resume (`/dashboard/resume`)

- Three templates on the shared sheet (`components/resume-sheet.tsx`,
  `template` prop + `data-resume-template`): **Classic** (original
  Phase 17 look, default), **Modern** (tinted headings, headline pill,
  skill chips), **Minimal** (black-and-white, centred header, ATS-safe).
  All single-column so order/hide and print pagination are identical.
- Template picker (radio group with swatches), existing section
  toggles/order, and Reset layout all persist via
  `resumePreferencesApi` with a 500 ms debounced autosave of the whole
  preference object. Rapid edits coalesce, PUTs never race, failures
  keep the local layout and show "Couldn't save — Retry". Status line:
  Saving… / Saved ✓. Load failure falls back to defaults with a note.
- Responses are normalized defensively (`lib/resume-preferences.ts`:
  unknown template → classic, unknown/duplicate keys dropped, missing
  sections appended in default order) — unit-tested.
- Print/PDF: existing A4 print isolation plus heading
  `break-after: avoid`, orphans/widows, and `print-color-adjust: exact`
  on sheet descendants so Modern tints print. The print handler sets
  `document.title = "{name} - Resume"` (restored on `afterprint`) so
  the saved PDF is named after the owner.
- Snapshot gap closed: publish/preview payloads now carry
  `resumePreferences` (that portfolio's saved template/order/hidden,
  defaults when unset — a non-default portfolio never inherits the
  default's), so the public `/u/{username}/resume` honours the saved
  layout after the next (re-)publish; dashboard copy says to re-publish
  from Homepage Builder. Snapshots published before this carry no
  field and render the classic default, exactly as before.

## Frontend — Writing Studio (`/dashboard/writing`)

- `components/writing-studio.tsx` replaces the generic CRUD form for
  articles only (other modules keep `CrudSection`; the old
  `WritingSection` was deleted). List with All/Drafts/Published/
  Archived filter tabs + counts, status badges, dates, reading time,
  tag chips, slug. Unsaved-changes guard when switching articles.
- Editor: title (200), slug (150, blank = auto-generated; warns when
  changing a published slug), summary (2000), cover URL (500, live
  thumbnail when the URL passes the allowlist), computed reading time
  (200 wpm — the manual field is gone).
- Markdown: toolbar (bold/italic/heading/link/inline code/code block/
  list/quote) + live preview (side-by-side on xl, Write/Preview tabs
  below). Renderer is `lib/markdown.ts` (pure parser) +
  `components/markdown.tsx` (React nodes) — **no
  `dangerouslySetInnerHTML`, no new dependency**. Raw HTML renders as
  literal text; links/images only become elements when
  `safeHttpUrl` accepts them (`javascript:` etc. stay inert text).
  Supported: `#`–`####`, paragraphs, bold/italic, code spans/fences,
  links, images, bullet/numbered lists, blockquotes, rules. Tables
  render as text. Legacy plain-text articles render unchanged.
  Parser + XSS cases unit-tested (`lib/markdown.test.mjs`).
- Tags chip input: Enter/comma commits, Backspace removes last,
  comma-separated paste splits, `#` stripped, case-insensitive
  dedupe, capped at the backend limit of 10 × 50 chars.
- Draft/Published segmented toggle, Archive action, Delete with
  confirm. Save sends the full body including `tags` and computed
  `readingTimeMinutes`; cleared optional fields go as `null`.
- Public link row for saved PUBLISHED articles: full
  `/u/{username}/articles/{slug}` URL, Copy (with Copied ✓ state) and
  Open. Draft/archived/unsaved show a hint instead. Publish notice
  states the article page is live immediately and that portfolio
  writing cards refresh after re-publish from Homepage Builder.

## Frontend — Public article page

- New route `/u/[username]/articles/[slug]` (matching the backend
  path segment), server-rendered from the live endpoint
  (`fetchPublicArticle`, 30 s revalidate), 404 via `notFound()` for
  anything the backend hides. Cover, title, summary, date · reading
  time, tag chips, markdown body, back link to `/u/{username}#writing`,
  Article JSON-LD (escaped via `jsonLdScriptContent`), OG/Twitter
  metadata, noindex for test accounts.
- `articles` is a reserved portfolio slug on both sides: frontend
  `RESERVED_PORTFOLIO_SLUGS` and backend `PortfolioService.RESERVED_SLUGS`
  (alongside `resume`/`posts`), so create (explicit or name-derived
  slug) and rename to `articles` are rejected with 400. A portfolio
  that already used slug `articles` before this is not renamed
  automatically and would be shadowed by this route — check existing
  data before deploy.
- Public writing cards (`templates/module-sections.tsx`) now link the
  title and a "Read article →" affordance to the article page, show
  tag chips when present, and render slug-less legacy content through
  the markdown renderer. Snapshot articles now carry their Phase 8A
  `tags` (sorted display names, captured at publish/preview; empty on
  older snapshots), so the cards show tag chips after a re-publish.

## Verification

- Backend: full suite 333/333 pass, incl. new
  `PortfolioSnapshotPhase8ATest` (snapshot+preview carry saved
  preferences, defaults when unset, no cross-portfolio inheritance,
  legacy null-portfolio row = default only, article tags sorted,
  pre-8A snapshot JSON still deserializes) and the extended
  reserved-slug test (`articles`/`Articles`/name-derived/rename).
- `npm run typecheck` — pass.
- `npm test` — 7/7 pass (incl. new `markdown.test.mjs` and
  `resume-preferences.test.mjs`).
- `npm run build` — pass; `/u/[username]/articles/[slug]` in route table.
- Not done: live browser QA (template print previews, PDF filename,
  publish → public link round-trip, mobile layout) — needs the
  backend running with V28 applied and a signed-in session.

## Follow-ups

1. ~~Snapshot `resumePreferences` + article `tags`~~ — done (above);
   owners re-publish once so live snapshots pick them up.
2. ~~Backend reserved portfolio slug `articles`~~ — done (above);
   still check existing data for a pre-existing `articles` slug
   before deploy.
3. Sitemap: article URLs need slugs from the backend usernames feed.
4. Apply V28 manually on deploy (after Neon backup), like V23–V27.
   Note publish/preview now read `resume_preferences`, so V28 (or
   ddl-auto creating the table) must be in place before this backend
   serves publish/preview traffic.
