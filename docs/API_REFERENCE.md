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

Everything not listed as public requires authentication (default-deny).

## Authenticated (any valid JWT)

| Endpoint | Notes |
|---|---|
| `GET /api/v1/auth/me` | Current principal: id, username, email, principalType, roles |
| `GET /api/v1/auth/credential-metadata` | Admin only |
| `POST /api/v1/auth/change-password` | User or admin; current password required; revokes refresh tokens |
| `GET/PUT /api/v1/me/profile` | Own profile (`ROLE_USER`); created on first access |
| `GET/POST /api/v1/me/projects`, `GET/PUT/DELETE /api/v1/me/projects/{id}` | Own projects only; cross-user id = 404; always DRAFT until Phase 4 |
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

## Planned multi-user API (Phase 2–4, not built yet)

- Media library CRUD; draft + `POST /api/v1/me/portfolio/publish|unpublish`,
  `GET /api/v1/me/portfolio/preview` (Phase 4).
- Public: `GET /api/v1/public/u/{username}` (published snapshot only) and
  the HTML route `/u/{username}` with SEO/OG metadata.
- Templates/billing: `GET /api/v1/templates`, `POST /api/v1/me/template`,
  checkout + provider webhooks, `GET /api/v1/me/entitlements`.
- Super-admin: `/api/v1/super-admin/**` (users, templates, pricing,
  transactions, coupons, audit, health), permission-checked + audited.
