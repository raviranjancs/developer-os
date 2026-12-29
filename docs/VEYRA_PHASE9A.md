# VEYRA Phase 9A — Snippets + GitHub Studio + Technical Lab

## Snippets
- Table `code_snippets` (migration V30, idempotent; Flyway disabled so
  ddl-auto creates it, apply manually after Neon backup).
- Owner CRUD `/api/v1/me/snippets`, cross-user = 404, soft delete,
  max 200/user, code ≤100k chars, title/language/description/tags validated.
- Visibility PRIVATE by default. PUBLIC snippets resolve at
  `GET /api/v1/public/snippets/{shareSlug}` and web `/s/{shareSlug}`
  (noindex, unlisted). Share slug is 16-char random, unguessable;
  private/missing/deleted are indistinguishable 404s.
- Dashboard `/dashboard/snippets`: search, visibility filter,
  create/edit editor, copy code, copy share link (public only),
  delete confirm, empty states. Account-level (no X-Portfolio-Id).

## GitHub Studio
- `GET /api/v1/me/github-studio` over the existing integration stats
  cache (no duplicate GitHub fetching): connected username, enabled,
  health, last sync, stats payload (repos/stars/recent/heatmap labels).
- Honest token state: `tokenConfigured` boolean only, value never
  exposed. Without server `GITHUB_TOKEN`, UI explains unauthenticated
  rate limits + labelled heatmap fallbacks; numbers are never invented
  (unknown = —).
- `/dashboard/integrations` retitled GitHub Studio with repositories,
  recent activity, totals, Sync Now.

## Technical Lab polish
- Heading/description updated; summary cards (total/active/completed/
  average progress) from real lab data above experiments/backlog tabs.

## Verification
- Backend: CodeSnippetServiceTest 4/4; full suite result in phase report.
- Web: typecheck + build in phase report.
- Caveats: V30 manual after backup; no live E2E yet; GitHub stats still
  depend on owner adding GITHUB_TOKEN on Render for reliable data.
