# System Design — VEYRA (Phase 1 Foundation)

Modular monolith. No microservices, no rewrite. Existing layered packages
stay until a domain is touched; new code lands in feature packages.

## Brand configuration
- One place: `web/src/lib/brand.ts`. `NEXT_PUBLIC_BRAND_NAME` (default
  `VEYRA`), `NEXT_PUBLIC_BRAND_TAGLINE` (default "Your Work. Your
  Identity. Your Network."). Set `NEXT_PUBLIC_BRAND_NAME=Shilp` to
  restore the previous brand with no code change.
- User-visible brand strings import `brand`; do not hard-code the name.
  Remaining hard-coded mentions are example placeholder data, dormant
  workspace panels, and template catalogue copy (documented, not UI chrome).

## Design tokens
Dark: bg `#0B0F14`, surface `#141A20`, raised `#1B242C`, accent
`#007A74`, highlight `#3DDC97`, text `#F3F6F8`, muted `#9AA7B2`.
Light: teal-tinted neutrals (bg `#F7FAF9`, ink `#10201D`, muted
`#4B5B57`), same solid accent. Solid accent buttons with white text;
highlight only for dark-theme accent text. No gradients/glow.
Typography: Lexend headings, Inter UI, Open Sans body, Roboto Mono
technical (already wired in `web/src/app/layout.tsx`). Lucide icons.
User-chosen public-template accent variants are unchanged.

## Domain boundaries (target)
`auth, identity, organization, portfolio, social, discovery, resume,
writing, developer, business, ai, billing, notifications, media, admin`
— backend feature packages under `com.raviranjan.os.<domain>` for new
code, mirrored by `web/src/features/<domain>` when a domain is next
touched. Cross-domain calls go through service interfaces, never
another domain's repository. Tenant context (personal owner now,
organization membership in Phase 2) is resolved server-side from JWT;
browser-supplied owner ids are never trusted.

## Module registry & feature flags
`web/src/lib/modules.ts` lists every module with status
`live | soon | dormant`. Non-live modules must render Coming-soon or
stay hidden — never fake-operational UI. Build-time override:
`NEXT_PUBLIC_FEATURE_<ID>=on|off`.

## API conventions
- Versioned `/api/v1/...`; success envelope `{success, message, data,
  timestamp}` (`data` omitted when null — clients must treat a missing
  `data` key as null, see business-editor crash fix).
- Errors: `{success:false, status, error, message, path, timestamp,
  code?, validationErrors?, requestId}`. Stable machine `code` for
  client branching (e.g. entitlement limits). Never expose internals.
- Correlation: `X-Request-Id` honoured (safe token) or generated,
  echoed on every response, in log MDC as `requestId`, and in error
  bodies. Quote it when reporting a failure.
- Pagination: cursor-based for feeds (Social B); sorting via allowlists
  only. Idempotency: like/save/follow toggles are idempotent.
- Authorization: ownership from JWT; cross-user access returns 404.

## Observability
Actuator health (existing), structured request logs with `requestId`
MDC, audit logs (existing). Still missing (Phase 6 gate): CI on PRs
(owner must add workflow file), error tracking/alerts, staging,
backup-restore test, Flyway baseline plan (approval required — not
enabled in Phase 1).

## Not in Phase 1 (approval gates)
Database schema changes, auth changes (httpOnly refresh cookie, MFA),
organization model (Phase 2), Flyway enablement, deleting dormant code.
