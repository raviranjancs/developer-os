# Shilp — API Reference

Current API verified from controllers (2026-12-27). Interactive docs:
`/swagger-ui.html` (springdoc). Responses use the `ApiResponse` envelope.
Auth is `Authorization: Bearer <JWT>` unless marked public.

## Public (no auth)

| Endpoint | Notes |
|---|---|
| `GET /`, `GET /admin` | Static site / admin CMS shell |
| `GET /api`, `GET /api/profile` | Site + profile summary |
| `GET /api/projects`, `GET /api/projects/{slug}` | Published projects |
| `GET /api/skills`, `GET /api/experiences`, `GET /api/education`, `GET /api/achievements`, `GET /api/certifications` | Career content |
| `GET /api/articles`, `GET /api/articles/{slug}` | Writing |
| `GET /api/research`, `GET /api/research/{slug}` | Research |
| `GET /api/lab`, `GET /api/lab/{slug}` | Lab experiments |
| `GET /api/stories` | Contribution stories |
| `GET /api/dsa/problems`, `GET /api/coding/problems` | DSA problems |
| `GET /api/activity`, `GET /api/activity/telemetry`, `GET /api/activity/stream` (SSE), `POST /api/activity/sync` | Developer activity |
| `GET /api/settings` | Public site settings |
| `POST /api/contact` | Contact inquiry (rate-limited, moderated) |
| `POST /api/analytics/track` | Page-view event |
| `POST /api/ai/chat`, `POST /api/ai/ask`, `POST /api/ai/chat/stream` | Portfolio AI assistant |
| `POST /api/integrations/webhook/github` | GitHub webhook; signature mandatory |
| `POST /api/v1/billing/webhooks/{provider}` | Payment webhook (`sandbox\|razorpay\|stripe`, Phase 6). No JWT — provider signature over the raw body is verified before anything is granted; invalid = 401 `INVALID_WEBHOOK_SIGNATURE`, replay = 200 `{status:"duplicate"}` (grants once), unmatched = 200 `{status:"ignored"}`. See `docs/BILLING.md` |
| `GET /actuator/health` | Health check |
| `POST /api/v1/auth/register` | Create Shilp user (always `ROLE_USER`; client role fields ignored). 201 + tokens |
| `POST /api/v1/auth/login` | User or admin login. Generic errors, rate-limited |
| `POST /api/v1/auth/refresh` | Rotate opaque refresh token (reuse revokes the family) |
| `POST /api/v1/auth/logout` | Revoke refresh-token family |
| `POST /api/v1/auth/verify-email` | Single-use verification token |
| `POST /api/v1/auth/forgot-password` | Generic response; reset token emailed when account exists |
| `POST /api/v1/auth/reset-password` | Single-use reset token; revokes all sessions |
| `POST /api/v1/auth/request-otp`, `POST /api/v1/auth/reset-credentials` | Legacy admin credential recovery (OTP) |
| `GET /api/v1/public/u/{username}` | Published Showcase snapshot only (Phase 4); case-insensitive; unknown/unpublished/suspended/deleted = 404. Cached per username 60s, invalidated on publish/unpublish; records a deduped page-view analytics event (SHA-256 IP hash, no raw IP) |
| `POST /api/v1/public/u/{username}/contact` | Contact the portfolio owner; only when published (else 404, checked before body validation). `{name, email, subject?, message}`; shared validator + per-IP rate limit (3/10 min) + moderation. 201 `{id, status, createdAt}` |
| `GET /api/v1/public/sitemap-usernames` | `[{username, updatedAt}]` for published + active users only |
| `GET /api/v1/templates` | Published Showcase templates only (Phase 5), sorted by `sortOrder`: `[{key, name, category, description, previewImageUrl, pricingType: FREE\|ONE_TIME\|SUBSCRIPTION, priceAmount, currency, status, version, compatibility, sortOrder, entitled, selected}]`. Public `entitled=true` iff FREE; `selected=false`. Draft/archived never listed |
| `GET /api/v1/templates/{key}` | One published template; draft/archived/unknown = 404 |

### Public portfolio payload (`GET /api/v1/public/u/{username}`, also owner preview)

```jsonc
{
  "username": "alice", "templateKey": "showcase-default",
  "themeOptions": { "accent": "ink", "mode": "auto" },  // Phase 5; always present
  "publishedAt": "2026-12-27T10:00:00Z",   // null in owner draft preview
  "profile": { "fullName", "headline", "bio", "avatarUrl", "location",
               "email",            // null unless profiles.email_public opt-in
               "availableForHire", "resumeUrl" },
  "projects":       [{ "slug", "title", "shortSummary", "fullDescription", "category",
                       "featuredImageUrl", "liveDemoUrl", "githubRepoUrl",
                       "featured", "displayOrder" }],
  "experiences":    [{ "company", "role", "employmentType", "location", "startDate",
                       "endDate", "current", "description", "responsibilities",
                       "technologies", "achievements", "displayOrder" }],
  "education":      [{ "institution", "degree", "field", "startDate", "endDate",
                       "grade", "description", "displayOrder" }],
  "skills":         [{ "name", "category", "description", "icon", "proficiency",
                       "featured", "displayOrder", "yearsExperience" }],
  "achievements":   [{ "title", "category", "organization", "date", "description",
                       "proofUrl", "certificate", "featured", "displayOrder" }],
  "certifications": [{ "title", "issuer", "issueDate", "expiryDate", "credentialUrl",
                       "featured", "displayOrder" }],
  "socialLinks":    [{ "platform", "url", "handle", "iconKey", "displayOrder" }]  // visible only
}
```

Dates are ISO (`yyyy-MM-dd` / instant). No entity/account/owner ids, no
phone, no billing/settings, no experience offer-letter/certificate URLs,
no certification credential ids — private by construction. The payload
is the publish-time snapshot: draft edits are invisible until re-publish.
`themeOptions.accent` ∈ `ink|teal|amber|crimson|forest|slate`,
`themeOptions.mode` ∈ `auto|light|dark`. Snapshots published before
Phase 5 have no `themeOptions`; the public API normalizes those to `{}`
on read, so the field is always present.

Everything not listed as public requires authentication (default-deny).

## Authenticated (any valid JWT)

| Endpoint | Notes |
|---|---|
| `GET /api/v1/auth/me` | Current principal: id, username, email, principalType, roles |
| `GET /api/v1/auth/credential-metadata` | Admin only |
| `POST /api/v1/auth/change-password` | User or admin; current password required; revokes refresh tokens |
| `GET/PUT /api/v1/me/profile` | Own profile (`ROLE_USER`); created on first access. Includes `email` + `emailPublic` (opt-in public email; profile email wins, account email is fallback when public) |
| `GET/POST /api/v1/me/projects`, `GET/PUT/DELETE /api/v1/me/projects/{id}` | Own projects only; cross-user id = 404; row status stays DRAFT — the portfolio snapshot is the public gate |
| `GET /api/v1/me/portfolio` | `{username, status: DRAFT\|PUBLISHED, templateKey, publishedAt, publicUrl: "/u/{username}"}`; `publishedAt` = last publish, retained after unpublish |
| `POST /api/v1/me/portfolio/publish` | Snapshot current draft (selected `templateKey` + `themeOptions` included) and go live at `/u/{username}`; 400 unless profile has fullName + headline; suspended account = 400; selected premium template without entitlement = 403 `TEMPLATE_ENTITLEMENT_REQUIRED`; selected template archived/removed falls back to `showcase-default` (preference retained) |
| `POST /api/v1/me/portfolio/unpublish` | Public page 404s until re-published (idempotent) |
| `GET /api/v1/me/portfolio/preview` | Owner-only draft in the public payload shape (`publishedAt: null`), current template + theme |
| `GET /api/v1/me/portfolio/preview?template={key}` | Preview own draft rendered with any **published** template, including premium ones the owner is not entitled to; unknown/draft/archived = 404. Never changes the selection or the published snapshot; `themeOptions` = current preferences/defaults |
| `GET /api/v1/me/template` | `{template: TemplateDto (selected=true, entitled per owner), themeOptions: {accent, mode}}`; auto-defaults to `showcase-default` + `{ink, auto}` with no portfolio/preference row |
| `PUT /api/v1/me/template` | `{templateKey, themeOptions?: {accent, mode}}` → same shape as GET. Unknown/draft/archived key = 404; premium without entitlement = 403 with `code: "TEMPLATE_ENTITLEMENT_REQUIRED"`; invalid accent/mode = 400; missing/partial `themeOptions` keeps current/defaults. Selection syncs `user_template_preferences` + `portfolios.template_key`; the live snapshot changes only on re-publish. Premium templates are selectable/publishable with a Phase 6 entitlement (one-time purchase, active subscription or admin grant) |
| `GET /api/v1/me/inbox?page&size&status` | Own contact inbox, newest first, paged (`PageResponse`); items `{id, name, email, company, subject, message, status, notes, spam, moderationStatus, createdAt, updatedAt}` — no IP/UA/geo |
| `PATCH /api/v1/me/inbox/{id}` | `{status?, notes?}`; status = `NEW\|CONTACTED\|INTERVIEW\|NEGOTIATION\|COMPLETED\|REJECTED`, aliases `READ`/`REPLIED` → `CONTACTED`, `ARCHIVED` → `COMPLETED`; cross-user id = 404 |
| `GET/PATCH /api/v1/me` | Account summary (username, email, displayName, roles, emailVerified, profileCompletionPercent, counts) / update displayName |
| `GET/POST /api/v1/me/{experiences,education,skills,achievements,certifications,social-links}` + `GET/PUT/DELETE …/{id}` | Own content only; cross-user id = 404; PUT = full replacement; dates `yyyy-MM-dd` |
| `GET /api/v1/me/billing` | Billing overview (Phase 6): `{providerConfigured, provider, sandbox, entitlements: [{id, templateKey, source, status, grantedAt, expiresAt}], subscription: {planKey, status, currentPeriodEnd, cancelAtPeriodEnd} \| null, transactions: [{id, purpose, templateKey, planKey, amountMinor, currency, status, provider, createdAt}]}` (latest 20). Amounts are minor units (paise) |
| `POST /api/v1/me/billing/checkout` | `{templateKey}` XOR `{planKey: "pro-monthly"}`, optional `couponCode`, optional `Idempotency-Key` header (duplicate returns the existing transaction). Price is server-side (template `priceAmount` major → minor; client amounts ignored). → `{transactionId, provider, sandbox, amountMinor, currency, status, checkout: {providerOrderId, keyId?, checkoutUrl?, simulateUrl?}}`. FREE template = 400 `TEMPLATE_IS_FREE`; already owned = 409 `ALREADY_ENTITLED`; already subscribed = 409 `ALREADY_SUBSCRIBED`; payments unconfigured = 503 `PAYMENTS_NOT_CONFIGURED`. Checkout grants nothing — entitlements come from verified webhooks |
| `POST /api/v1/me/billing/subscription/cancel` | Cancel at period end (access continues until `currentPeriodEnd`); none active = 409 `NO_ACTIVE_SUBSCRIPTION` |
| `POST /api/v1/me/billing/sandbox/simulate` | Sandbox only (dev/test, never prod; else 404): `{transactionId}` simulates a successful signed webhook through the real pipeline for an own transaction → billing overview. Idempotent per transaction |

## Admin (`SUPER_ADMIN` / `ADMIN` role required)

CRUD under `/api/admin/**`, including: `profile`, `projects` (+ milestones,
tasks, changelogs, decisions), `skills` (+ categories), `experiences`,
`education`, `achievements`, `certifications`, `articles`, `research`,
`lab`, `stories`, `dsa`/`coding/problems`, `inquiries` (+ retention
cleanup), `notifications` (+ SSE stream, unread count), `integrations`
(connect/disconnect/sync, GFG import), `ai` (config, logs, reindex),
`dashboard/metrics`, `audit-logs`, `analytics/export-csv`, `settings`,
`activity/{id}`.

## Super-admin (`SUPER_ADMIN` only; USER = 403, unauthenticated = 401)

Phase 5 template registry management. Every mutation is audit-logged
(`TEMPLATE_CREATE|UPDATE|PUBLISH|UNPUBLISH|ARCHIVE`, entity `Template`,
entityId = key, old/new state summary, no secrets). In admin responses
`entitled` is `true` for FREE and `null` for premium (no owner context),
`selected=false`.

| Endpoint | Notes |
|---|---|
| `GET /api/v1/super-admin/templates` | All templates, any status, sorted by `sortOrder` |
| `POST /api/v1/super-admin/templates` | Create (starts `DRAFT`, version 1), 201. `key` required, `^[a-z0-9]+(-[a-z0-9]+)*$`, max 100, unique (duplicate = 400); `name` + `pricingType` required; premium requires `priceAmount >= 0` (FREE stores null); `currency` 3-letter, default `INR` |
| `PUT /api/v1/super-admin/templates/{key}` | Update name/category/description/previewImageUrl/pricingType/priceAmount/currency/compatibility/sortOrder. Key immutable (differing body key = 400); null fields keep current values, so full-object and partial PUTs both work |
| `POST /api/v1/super-admin/templates/{key}/publish` | Publish/re-publish; optional `{changelog}`. First publish creates the `template_versions` row, re-publish bumps `version` and appends a row. Publishing an archived template restores it |
| `POST /api/v1/super-admin/templates/{key}/unpublish` | Back to `DRAFT` (hidden from public/selection) |
| `POST /api/v1/super-admin/templates/{key}/archive` | `ARCHIVED` (hidden; owners who selected it fall back to `showcase-default` on publish, preference retained) |

Templates are trusted frontend components identified by key — the
registry stores metadata only; no user/seller code is stored or executed.
Seeded catalogue: `showcase-default` (Signature, FREE),
`minimal-developer` (Minimal, FREE), `modern-professional`
(Professional, FREE), `editorial` (Editorial, ONE_TIME ₹499),
`technical-engineer` (Technical, SUBSCRIPTION ₹199).

Phase 6 billing management (see `docs/BILLING.md`): every mutation is
audit-logged (`ENTITLEMENT_GRANTED_ADMIN|REVOKED_ADMIN`,
`COUPON_CREATE|UPDATE|DEACTIVATE`).

| Endpoint | Notes |
|---|---|
| `GET /api/v1/super-admin/billing/transactions` | Latest 100 transactions |
| `GET /api/v1/super-admin/billing/subscriptions` | Latest 100 subscriptions |
| `GET /api/v1/super-admin/billing/entitlements` | Latest 100 entitlements |
| `POST /api/v1/super-admin/billing/entitlements/grant` | `{userId, templateKey, expiresAt?}` → 201, source `ADMIN_GRANT` (null expiry = permanent) |
| `POST /api/v1/super-admin/billing/entitlements/{id}/revoke` | Revoke (idempotent) |
| `GET /api/v1/super-admin/billing/coupons` | All coupons |
| `POST /api/v1/super-admin/billing/coupons` | `{code, percentOff XOR amountOffMinor, currency?, maxRedemptions?, expiresAt?, active?}` → 201; code stored upper-case, duplicate = 409 `COUPON_EXISTS` |
| `PUT /api/v1/super-admin/billing/coupons/{id}` | Update (code immutable; null fields keep current values; setting one discount kind clears the other) |
| `DELETE /api/v1/super-admin/billing/coupons/{id}` | Deactivate (soft delete; redemption history preserved) |

Error bodies are `{success:false, status, error, message, path,
timestamp}` plus a stable `code` where defined
(`TEMPLATE_ENTITLEMENT_REQUIRED` on 403; billing codes include
`PAYMENTS_NOT_CONFIGURED` 503, `ALREADY_ENTITLED` /
`ALREADY_SUBSCRIBED` / `NO_ACTIVE_SUBSCRIPTION` 409,
`INVALID_WEBHOOK_SIGNATURE` 401, `COUPON_INVALID|EXPIRED|EXHAUSTED`
400, `AMOUNT_MISMATCH` 400, `PROVIDER_ERROR` 502).

## Phase 8 — analytics & super-admin overview

| Endpoint | Notes |
|---|---|
| `GET /api/v1/me/analytics?days=30` | Owner only (JWT). Real `PAGE_VIEW` events for the caller's published page: `{days,totalViews,uniqueVisitors,series:[{date,views,uniqueVisitors}],topReferrers:[{referrer,views}]}`. Uniques = distinct SHA-256 IP hash (no raw IP stored); series zero-filled per UTC day; `days` clamped 1–365 |
| `GET /api/v1/super-admin/overview` | `SUPER_ADMIN` only (USER 403, anonymous 401). Real counts: `{totalUsers,activeUsers,publishedPortfolios,totalTransactions,paidTransactions,totalEntitlements,aiCallsLast30Days}` |

Actuator: only `/actuator/health` (+ liveness/readiness) is public;
other actuator endpoints require `SUPER_ADMIN` and exposure is limited
to `health,info`. Swagger/OpenAPI is disabled in the `prod` profile and
admin-only elsewhere.

## Planned multi-user API (not built yet)

- Media library CRUD (no upload endpoints exist yet; multipart size
  caps are configured as defence-in-depth).
- Super-admin beyond templates/billing/overview: user management,
  audit-log viewer, announcements, support tickets.
