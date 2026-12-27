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

### Public portfolio payload (`GET /api/v1/public/u/{username}`, also owner preview)

```jsonc
{
  "username": "alice", "templateKey": "showcase-default",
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
| `POST /api/v1/me/portfolio/publish` | Snapshot current draft and go live at `/u/{username}`; 400 unless profile has fullName + headline; suspended account = 400 |
| `POST /api/v1/me/portfolio/unpublish` | Public page 404s until re-published (idempotent) |
| `GET /api/v1/me/portfolio/preview` | Owner-only draft in the public payload shape (`publishedAt: null`) |
| `GET /api/v1/me/inbox?page&size&status` | Own contact inbox, newest first, paged (`PageResponse`); items `{id, name, email, company, subject, message, status, notes, spam, moderationStatus, createdAt, updatedAt}` — no IP/UA/geo |
| `PATCH /api/v1/me/inbox/{id}` | `{status?, notes?}`; status = `NEW\|CONTACTED\|INTERVIEW\|NEGOTIATION\|COMPLETED\|REJECTED`, aliases `READ`/`REPLIED` → `CONTACTED`, `ARCHIVED` → `COMPLETED`; cross-user id = 404 |
| `GET/PATCH /api/v1/me` | Account summary (username, email, displayName, roles, emailVerified, profileCompletionPercent, counts) / update displayName |
| `GET/POST /api/v1/me/{experiences,education,skills,achievements,certifications,social-links}` + `GET/PUT/DELETE …/{id}` | Own content only; cross-user id = 404; PUT = full replacement; dates `yyyy-MM-dd` |

## Admin (`SUPER_ADMIN` / `ADMIN` role required)

CRUD under `/api/admin/**`, including: `profile`, `projects` (+ milestones,
tasks, changelogs, decisions), `skills` (+ categories), `experiences`,
`education`, `achievements`, `certifications`, `articles`, `research`,
`lab`, `stories`, `dsa`/`coding/problems`, `inquiries` (+ retention
cleanup), `notifications` (+ SSE stream, unread count), `integrations`
(connect/disconnect/sync, GFG import), `ai` (config, logs, reindex),
`dashboard/metrics`, `audit-logs`, `analytics/export-csv`, `settings`,
`activity/{id}`.

## Planned multi-user API (not built yet)

- Media library CRUD.
- The HTML route `/u/{username}` with SEO/OG metadata (Phase 4 frontend;
  backend snapshot API above is live).
- Templates/billing: `GET /api/v1/templates`, `POST /api/v1/me/template`,
  checkout + provider webhooks, `GET /api/v1/me/entitlements`.
- Super-admin: `/api/v1/super-admin/**` (users, templates, pricing,
  transactions, coupons, audit, health), permission-checked + audited.
