# VEYRA Phase 2 — Identity + Organizations (report)

Branch `feat/veyra-phase2-organizations`. Backend commit `61dc1c1`
(organizations, memberships, invites, profile cover/visibility) plus
this frontend + docs commit. Nothing pushed; deploy is owner-gated.

## Inspected

- Phase 0 audit + Phase 1 report (`docs/VEYRA_PHASE1.md`): brand config,
  solid teal tokens (`#007A74` accent, `#3DDC97` dark highlight), module
  registry (`organizations` was `soon`), correlation IDs.
- Backend contract as committed in `61dc1c1`:
  `OrganizationController` / `OrganizationDtos` / `OrganizationService`
  permission matrix, migration `V22__veyra_phase2_organizations.sql`,
  `MeProfileDto` (`coverImageUrl`, `profileVisibility`; `headline`
  already existed).
- Existing frontend patterns: envelope-unwrapping `apiFetch` in
  `web/src/lib/api.ts`, dashboard sidebar/topbar in
  `app/dashboard/layout.tsx`, public page + SEO pattern in
  `app/b/[slug]/page.tsx`, profile editor in
  `app/dashboard/showcase/page.tsx` (headline field already present).

## Implemented

Backend (`61dc1c1`, not touched by this commit): organization CRUD,
memberships with roles OWNER/ADMIN/EDITOR/MEMBER/VIEWER, invites by
username XOR email to existing users with a SHA-256-hashed token (raw
token returned once), accept/decline/revoke, 7-day expiry,
leave/transfer-ownership with sole-owner protection, public org read,
profile cover + PUBLIC/PRIVATE visibility (PRIVATE hides public
portfolio/activity/Ask AI/contact/sitemap behind 404).

Frontend (this commit):

1. API client (`web/src/lib/api.ts`): `Organization`, `PublicOrganization`,
   `OrganizationMember`, `OrganizationInvite`, `CreatedOrganizationInvite`
   types + `organizationsApi` covering every endpoint below; `Profile`
   gains `coverImageUrl` + `profileVisibility`.
2. Dashboard → Organizations (`/dashboard/organizations`, new sidebar
   entry under Business; module registry flipped to `live`):
   - List of my organizations (logo/monogram, role, visibility, member
     count) + create form (name, slug, description, logo, cover,
     website, location, email, visibility, with image preview).
   - Edit profile (EDITOR+); slug/visibility locked below ADMIN and not
     sent for EDITORs; MEMBER/VIEWER see a read-only profile.
   - Delete (OWNER only) with type-the-slug confirmation.
   - Members roster: role change + remove with two-step confirm,
     options filtered to the backend matrix (admins only manage/grant
     below ADMIN); own row is not self-managed (use leave/transfer).
   - Invites (ADMIN+): by username XOR email toggle, role picker
     (OWNER not invitable), created token shown once with copy button
     and a cannot-be-shown-again warning, invite list + revoke.
   - My invites: all statuses, accept/decline pending ones, plus
     accept-by-token paste form.
   - Leave (two-step confirm; sole-owner error surfaced) and transfer
     ownership (OWNER, member picker + confirm; caller becomes ADMIN).
   - Backend errors shown verbatim; solid teal tokens, mobile-first
     stacking, no gradients.
3. Workspace switcher (sidebar, below brand): Personal + my
   organizations, selection persisted in `localStorage`
   (`veyra_workspace`), stale selection falls back to Personal, links to
   the public org page / management screen. Honest scope, stated in the
   UI: selection only — dashboard data stays personal this phase; this
   is not tenant switching.
4. Public page `/org/[slug]`: server-rendered, full-width cover
   (solid teal band when none), logo/monogram overlapping the cover,
   member count, location, website, email, description; SEO metadata
   (title/description/canonical/OpenGraph/Twitter, cover-or-logo image),
   schema.org `Organization` JSON-LD, 60s revalidation. PRIVATE and
   unknown slugs render the same not-found page (noindex). Only
   http(s) URLs are rendered as images/links.
5. Profile editor (`/dashboard/showcase`): cover image URL with
   preview + profile visibility select (PUBLIC/PRIVATE with an honest
   hint about what PRIVATE hides). Headline field already existed and
   is unchanged.

## Decisions

- UI role gating mirrors the backend matrix but never replaces it;
  every action still goes through the API and surfaces its errors.
- Destructive actions use inline two-step confirms (delete needs the
  slug typed) instead of `window.confirm`, matching mobile use.
- Invite token is kept only in component state, never in storage, and
  disappears on dismiss/navigation — matching the shown-once contract.
- Workspace selection is device-local (`localStorage`), not an account
  setting, because there is no org-scoped data to switch yet.
- No org sitemap entries: there is no public list endpoint, and
  inventing one client-side would leak nothing useful; revisit with a
  discovery module.

## Files

Frontend (this commit):

- `web/src/lib/api.ts` — org types + `organizationsApi`, profile fields.
- `web/src/app/dashboard/organizations/page.tsx` — organizations UI.
- `web/src/app/org/[slug]/page.tsx`, `not-found.tsx` — public org page.
- `web/src/components/workspace-switcher.tsx` — basic switcher.
- `web/src/app/dashboard/layout.tsx` — Organizations menu entry +
  switcher in sidebar.
- `web/src/app/dashboard/showcase/page.tsx` — cover/visibility fields.
- `web/src/lib/modules.ts` — organizations module `live`.
- `docs/VEYRA_PHASE2.md` — this report.

Backend (`61dc1c1`, for reference): `OrganizationController`,
`OrganizationService`, `Organization`/`OrganizationMember`/
`OrganizationInvite` entities, `OrganizationEnums`,
`ProfileVisibility`, `OrganizationDtos`, repositories, `V22` migration,
profile/portfolio visibility handling, `OrganizationServiceTest` +
`ProfileVisibilityTest`.

## Database

Migration `V22__veyra_phase2_organizations.sql` (idempotent; Flyway is
disabled and `ddl-auto=update` creates tables from entities, so every
statement is safe to re-run and DO blocks add FK/check constraints when
ddl-auto created the tables first):

- `profiles`: `cover_image_url VARCHAR(1000)`,
  `profile_visibility VARCHAR(20) NOT NULL DEFAULT 'PUBLIC'` + check.
- `organizations`: id, slug (unique index), name, description,
  logo/cover/website URLs, location, email, visibility
  (PUBLIC/PRIVATE, default PUBLIC), `created_by_id` FK → users
  (cascade), timestamps.
- `organization_members`: org + user FKs (cascade), role check
  (OWNER/ADMIN/EDITOR/MEMBER/VIEWER), unique (organization_id, user_id).
- `organization_invites`: org/invited/invited-by FKs (cascade), role
  check (no OWNER), status check
  (PENDING/ACCEPTED/DECLINED/REVOKED/EXPIRED), `token_hash`
  (unique), `expires_at`, `responded_at`, partial unique index for one
  pending invite per (org, user).

## API

All responses use the standard envelope; the client reads `data`.
Member API is under `/api/v1/me/**` (caller id always from the JWT):

| Method | Path | Notes |
|---|---|---|
| POST | `/me/organizations` | Create; caller becomes OWNER (201) |
| GET | `/me/organizations` | My organizations with `myRole`, `memberCount` |
| GET | `/me/organizations/{id}` | Member only; non-member 404 |
| PUT | `/me/organizations/{id}` | EDITOR+; slug/visibility ADMIN+; partial |
| DELETE | `/me/organizations/{id}` | OWNER only |
| POST | `/me/organizations/{id}/leave` | Sole OWNER cannot leave |
| POST | `/me/organizations/{id}/transfer-ownership` | `{userId}`; caller → ADMIN |
| GET | `/me/organizations/{id}/members` | Any member role |
| PATCH | `/me/organizations/{id}/members/{userId}` | `{role}`; matrix below |
| DELETE | `/me/organizations/{id}/members/{userId}` | Matrix below |
| POST | `/me/organizations/{id}/invites` | ADMIN+; `{username XOR email, role}` → `{invite, token}` once (201) |
| GET | `/me/organizations/{id}/invites` | ADMIN+ |
| DELETE | `/me/organizations/{id}/invites/{inviteId}` | Revoke pending invite |
| GET | `/me/organization-invites` | Invites addressed to me, all statuses |
| POST | `/me/organization-invites/{inviteId}/accept` | Joins with invited role |
| POST | `/me/organization-invites/{inviteId}/decline` | |
| POST | `/me/organization-invites/accept-by-token` | `{token}`; must be the invited user |
| GET | `/public/org/{slug}` | PUBLIC only; PRIVATE/unknown 404 |

Org fields: `id, slug, name, description, logoUrl, coverImageUrl,
websiteUrl, location, email, visibility, myRole, memberCount`
(public view omits `myRole`/`visibility`). Profile `PUT /me/profile`
additionally accepts `coverImageUrl` + `profileVisibility`.

Permission matrix (backend-enforced): OWNER everything incl.
delete/transfer/granting OWNER; ADMIN edits profile+slug+visibility,
invites/revokes, manages members below ADMIN (cannot grant ADMIN/OWNER
or touch OWNER/ADMIN members); EDITOR edits profile content only;
MEMBER/VIEWER read org + members.

## Security

- Tenant isolation: non-members get 404 for private and public orgs
  alike on the member API; members without the role get 403. PRIVATE
  orgs are indistinguishable from missing on the public endpoint.
- Caller identity comes only from the JWT; no user/owner ids accepted
  in bodies (transfer/member targets are path/body ids checked against
  membership server-side).
- Invite tokens: only the SHA-256 hash is stored; the raw token is
  returned exactly once at creation, expires in 7 days, and
  accept-by-token still requires being logged in as the invited user.
  Frontend keeps it in memory only.
- Slug rules server-side: 3–60 chars, pattern-checked, reserved slugs
  rejected, unique. Frontend additionally renders only http(s)
  logo/cover/website URLs (no `javascript:`/`data:` injection via
  profile fields) and escapes JSON-LD via `JSON.stringify`.
- PRIVATE profile visibility hides public portfolio/activity/Ask
  AI/contact/sitemap behind 404 (backend); the editor hint says so.

## Tests

- Backend (in `61dc1c1`): `OrganizationServiceTest` (14 tests) +
  `ProfileVisibilityTest` (3 tests) cover the permission matrix,
  tenant isolation, invites/token/expiry, sole-owner protection and
  private-profile hiding. Not re-run in this frontend commit.
- Frontend (this commit): `npm run typecheck` clean; `npm run build`
  passed — `/dashboard/organizations` (10.5 kB) and dynamic
  `/org/[slug]` present in the route table.
- Not done: live end-to-end run against a deployed backend (create →
  invite → accept → public page), visual/mobile check in a browser,
  clipboard behaviour on insecure origins (copy falls back to manual
  selection with an error message).

## Limitations

- Workspace switcher is selection + links only; no org-scoped
  dashboard data, permissions-aware navigation, or tenant context yet.
- Invites only reach existing accounts (by username/email); no email
  delivery, no invite links for non-users, no resend (revoke +
  re-invite instead).
- Logo/cover are URL fields only — no upload/crop for organizations.
- Public org page shows profile + member count only: no member roster,
  posts, projects or jobs; no org discovery/search or sitemap entries.
- One pending invite per (org, user); changing an invited role means
  revoke + re-invite.
- Frontend role gating is cosmetic; a stale `myRole` (e.g. demoted in
  another tab) shows controls that then fail with the backend's error.

## Deployment

- Ship backend + frontend together: the UI calls `/me/organizations*`
  and `/public/org/{slug}`, so frontend-first would show errors, and
  the profile editor sends `coverImageUrl`/`profileVisibility`.
- No new env vars. `NEXT_PUBLIC_API_BASE_URL` / `NEXT_PUBLIC_SITE_URL`
  already drive API + canonical URLs.
- Database: apply `V22` (idempotent) or rely on `ddl-auto=update` +
  the migration's constraint guards; existing profiles default to
  PUBLIC, so no visibility surprises for current users.
- Rollback: frontend-only revert is safe (new routes/menu simply
  disappear); backend revert leaves the new tables/columns harmless.

## Risks

- Slug squatting/reserved-name gaps are policy, not code — review the
  reserved list before public launch.
- Invite-by-email confirms account existence to org admins (needed for
  the flow); acceptable for existing-user invites, note for privacy
  review.
- Public org email/website are owner-supplied and shown verbatim;
  spam/scraping exposure is the org's choice, same as business pages.
- `memberCount` and profile data are cached up to 60s on the public
  page (ISR), so joins/edits may lag briefly.

## Next

Stop for owner review. Suggested Phase 3 candidates: org-scoped
content (posts/projects under an organization), real tenant switching
in the dashboard, invite emails + non-user invite links, org
discovery/search + sitemap, logo/cover upload, audit-log entries for
membership changes.
