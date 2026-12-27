# Phase 13 — Full clone functionality, per user

User direction (2026-12-27, Hindi): *"clone karo ye mera hi project
hai same code rhega same functionality rhega tum apne se code mat add
karo notification, ai agent etc sab rhega profile picture upload add
kar dena bas agar tum username email verification add karna chahte ho
to dusra tab add kar dena"* — clone it, same code, same
functionality, don't invent features; notifications, AI agent etc.
all stay; just add profile picture upload; username/email
verification as another tab.

Phase 12 had removed extra surface; Phase 13 restores every legacy
raviranjan-os function that was missing, owner-scoped per user, in
the same legacy admin/public UI. No invented features.

## Feature parity (legacy → Shilp)

| Legacy function | Shilp now |
|---|---|
| Admin sidebar (Operating system / Engineering / Knowledge & career / Writing & research / Operations & integration) | Same groups/items/order, plus **Account** tab (user-requested) |
| Dashboard telemetry stat cards | Real per-user counts |
| Profile & Bio | Per-user profile CRUD + **profile picture upload** (new, user-requested) |
| Homepage Builder | Section order/visibility/title editor; order+visibility now in published snapshot and honoured on public page |
| AI Assistant Config | Per-user config (enabled, system prompt, model, temperature, max tokens) + BYOK key |
| Site Settings | Per-user settings editor (theme, accent, site title/description) |
| Projects + Project Editor | Project CRUD + milestones/tasks/decisions/changelog per project |
| Engineering Lab, Skills Matrix, Internships & Career, Achievements & Certs, DSA Notes Repo, Technical Writing, Research Papers, Contribution Stories | Per-user CRUD tabs (Phase 10) |
| GeeksforGeeks / LeetCode Sync / GitHub Sync / Integration Hub | Username connect + profile links; **Sync Now returns honest 501** (see gaps) |
| Activity Stream | Real content counts |
| Contact & CRM | Contact form → owner inbox; inquiry creates owner notification |
| Analytics | Real per-user page-view analytics (7/30/90d) |
| Audit Logs | Own audit entries (publish, profile, avatar, username change), newest 50 |
| Notification bell + drawer | Unread badge, list, mark read/all, delete; notifications on contact inquiry + publish |
| Ask AI (public drawer) | Per-user: answers grounded only in that user's published snapshot; honest unavailable when disabled/no key |
| Public panel sections | Clone sections, homepage-builder order/visibility applied |
| Account (new tab, user-requested) | Username display/change, email + verified status, resend verification, display name, change password |

## New owner-scoped APIs

- `GET /api/v1/me/notifications`, `/unread-count`, `POST /{id}/read`,
  `POST /read-all`, `DELETE /{id}` (cross-user 404)
- `GET /api/v1/me/audit-logs`
- `GET/PUT /api/v1/me/homepage-sections`, `GET/PUT /api/v1/me/site-settings`
- `GET/PUT /api/v1/me/ai-config`
- `POST /api/v1/public/u/{username}/ai/chat` (404 unpublished;
  `available:false` when disabled/no key; 10/min/IP+username limit)
- `POST/DELETE /api/v1/me/profile/avatar` (jpeg/png/webp, ≤2MB,
  magic-byte checked, stored as data URL)
- `POST /api/v1/me/account/resend-verification`,
  `PUT /api/v1/me/account/username`
- `GET/POST/PUT/DELETE /api/v1/me/projects/{id}/milestones|tasks|decisions|changelog`
- `POST /api/v1/me/integrations/{provider}/sync` → honest 501

## Migration V18 (manual, Flyway disabled)

`backend/src/main/resources/db/migration/V18__phase13_full_clone_functionality.sql`
— owner columns/indexes, per-owner unique keys, `avatar_url` → TEXT.
**Apply to prod before avatar uploads** (old VARCHAR(500) rejects
data URLs): `psql "$DATABASE_URL" -f backend/src/main/resources/db/migration/V18__phase13_full_clone_functionality.sql`
Code is pre-migration safe for sections/settings (owner-suffixed
stored keys, canonical keys in API).

## Verification

- Backend: `mvn -s settings.xml -o test` → **193/193 pass**
  (15 new Phase 13 tests: notification/audit isolation, avatar
  validation, AI unavailable + grounded + isolation, username change,
  resend verification, sub-resource isolation, sync 501).
- Web: typecheck clean, `next build` passed (39 routes).
- Not runtime-tested against live backend.

## Honest gaps

- **Integration sync (GitHub/LeetCode/GFG stats) not per-user yet**:
  legacy providers are platform singletons and synced tables have no
  owner scoping; sync endpoint returns 501 with reason instead of
  overwriting shared data. Needs owner-scoped synced tables +
  stateless providers.
- AI chat: default portfolio only; needs `GEMINI_API_KEY` env or
  owner BYOK key, else honest unavailable. Rate limiter in-memory
  (single instance, consistent with existing code).
- Username change moves public URL immediately; republish needed for
  snapshot username; session may show old username until re-login.
- Section title/subtitle edits stored; public clone headings not
  overridden by them.
- Dormant Phase 5–11 backend code (templates/billing/multi-portfolio)
  remains, not surfaced in UI (Phase 12 decision).
