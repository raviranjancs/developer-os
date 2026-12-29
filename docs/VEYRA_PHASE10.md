# VEYRA Phase 10 — Business Ecosystem

Business workspace linked to an organization, team edit roles, enquiry
status pipeline, real business analytics, and public-page SEO polish.
Personal and organization data stay separate: linking only grants
role-based access to that one business; nothing is copied or moved.

## Data model (migration V32, idempotent)

- `business_portfolios.organization_id` (nullable, unique where set —
  one business per organization, FK `ON DELETE SET NULL`).
- `contact_inquiries.business_id` (nullable, FK `ON DELETE SET NULL`),
  backfilled from legacy `source='BUSINESS'` rows via the owner's
  business. New enquiries are stamped at submit time.
- `InquiryStatus.CLOSED` added for the business pipeline
  (New → Contacted → Closed, plus Rejected). Legacy portfolio statuses
  (Interview/Negotiation/Completed) remain readable in the inbox.
- Indexes: partial unique on `organization_id`, enquiry
  `(business_id, status, created_at)`, analytics
  `(page_slug, event_type, created_at)`.
- Flyway still disabled: `ddl-auto` adds the columns; apply V32
  manually after a Neon backup for the indexes/FKs/backfill.

## Access model (tenant isolation)

| Caller | Read | Edit content/children | Enquiries (PII) | Publish | Link/unlink | Delete |
|---|---|---|---|---|---|---|
| Business owner | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Org OWNER/ADMIN | ✓ | ✓ | ✓ | ✓ | ✓ | — |
| Org EDITOR | ✓ | ✓ | ✓ | — | — | — |
| Org MEMBER/VIEWER | ✓ | — | — | — | — | — |
| Non-member / unlinked | 404 | 404 | 404 | 404 | 404 | 404 |

- Unknown business, unlinked business, non-member, and insufficient
  role are all the same 404 — existence never leaks.
- EDITORs cannot change the public slug (owner/ADMIN only).
- Linking requires managing the business AND being OWNER/ADMIN of the
  target organization; one business per organization.
- Product cap (Free 10 / Premium 100) follows the business owner's
  plan, not the editor's. Children keep `owner_id` = business owner
  and are always resolved inside the business, so foreign child ids 404.
- Deleting the business stays owner-only (existing endpoint).

## APIs

Existing `/api/v1/me/business` owner shortcuts are unchanged. New:

- `GET /api/v1/me/businesses` — own + org-linked accessible summaries
  with `accessRole`/`canEdit`.
- `GET|PUT /api/v1/me/business/{id}` — read (VIEWER+) / edit (EDITOR+).
- `POST /api/v1/me/business/{id}/publish|unpublish` — ADMIN+.
- `POST|DELETE /api/v1/me/business/{id}/link-organization`.
- `POST|PUT|DELETE /api/v1/me/business/{id}/{services|products|gallery|testimonials}[/{childId}]`,
  `PUT .../reorder/{kind}` — EDITOR+.
- `GET /api/v1/me/business/{id}/enquiries?status=` — EDITOR+,
  includes legacy un-backfilled rows of the same owner.
- `PUT /api/v1/me/business/{id}/enquiries/{enquiryId}/status`
  `{status: NEW|CONTACTED|CLOSED|REJECTED, notes?}` — EDITOR+.
- `GET /api/v1/me/business/{id}/analytics?days=30` — VIEWER+.

`BusinessDto` now carries `organizationId/Name/Slug`, `accessRole`,
`canEdit`, `canPublish`. The published snapshot includes
`organization {name, slug}` only when the org is PUBLIC.

## Analytics (real data only)

Views are Phase 5 beacon rows (`PAGE_VIEW`, `page_slug=/b/{slug}`,
no IP stored); enquiries are real pipeline rows. Response: total
views, zero-filled daily series (UTC), top referrers, enquiries in
window, counts by pipeline status, conversion rate (null when no
views — never invented), service/product counts. Window clamped 1–365.

## Frontend

- `/dashboard/business`: workspace selector when more than one
  business is accessible, team-role banner, read-only mode for
  MEMBER/VIEWER (editors hidden/disabled), organization link/unlink
  card (OWNER/ADMIN), analytics cards + daily bars + referrers,
  enquiry pipeline with counts and per-enquiry status select.
- Inbox gains the Closed status.
- Public `/b/{slug}` SEO: canonical, robots, Open Graph + Twitter
  cards with product/gallery image, `LocalBusiness` JSON-LD
  (escaped) with services as offers, aggregate rating from real
  testimonials only, `parentOrganization` when linked to a public
  org, and a visible "Part of {org}" link.

## Verification

- Backend `BusinessPhase10Test` (4): link rules, team role matrix +
  outsider 404s, pipeline editor-only + validation + foreign enquiry
  404, analytics from beacon/enquiry rows. Existing business tests
  unchanged and passing.
- Web typecheck, unit tests, `next build`.

## Caveats / next

- V32 manual apply after Neon backup (indexes/FKs/backfill);
  `ddl-auto` creates columns meanwhile, and legacy enquiries are
  matched by owner+source until backfilled.
- No live E2E yet: after deploy, link the test org, invite an editor,
  verify edit/publish gates, pipeline move, analytics, `/b` JSON-LD.
- Enquiry notifications still go to the business owner only.
