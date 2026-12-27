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
| `POST /api/v1/auth/login`, `POST /api/v1/auth/refresh` | Admin auth |
| `POST /api/v1/auth/request-otp`, `POST /api/v1/auth/reset-credentials` | Credential recovery (Phase 2: replaced by emailed reset tokens) |

Everything not listed as public requires authentication (default-deny).

## Authenticated (any valid JWT)

| Endpoint | Notes |
|---|---|
| `GET /api/v1/auth/me` | Current admin identity |
| `GET /api/v1/auth/credential-metadata` | Credential update metadata |
| `POST /api/v1/auth/change-password` | Current password required (or OTP flow) |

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

- `POST /api/v1/auth/register`, `POST /api/v1/auth/verify-email`,
  `POST /api/v1/auth/forgot-password`, `POST /api/v1/auth/reset-password`,
  `POST /api/v1/auth/logout` (refresh-token revocation).
- User-scoped dashboard CRUD: `/api/v1/me/profile`, `/api/v1/me/projects`,
  `/api/v1/me/experiences`, … — owner derived from the JWT, never from the
  request body. Draft + `POST /api/v1/me/portfolio/publish|unpublish`,
  `GET /api/v1/me/portfolio/preview`.
- Public: `GET /api/v1/public/u/{username}` (published snapshot only) and
  the HTML route `/u/{username}` with SEO/OG metadata.
- Templates/billing: `GET /api/v1/templates`, `POST /api/v1/me/template`,
  checkout + provider webhooks, `GET /api/v1/me/entitlements`.
- Super-admin: `/api/v1/super-admin/**` (users, templates, pricing,
  transactions, coupons, audit, health), permission-checked + audited.
