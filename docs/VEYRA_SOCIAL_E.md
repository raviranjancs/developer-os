# VEYRA Social Phase E — Premium limits

Owner decision (2026-12-29): *"post free always free, premium me GIF
post, abhi image upload coming soon rakho only text rehne do, baki tum
khud decide kar lo."*

## Limits (server-enforced, single source: `EntitlementService`)

| Feature | Free | Premium | Enforcement |
|---|---|---|---|
| Text posts | Unlimited, always free | Unlimited | No plan cap; Phase D safety rate caps stay (30 posts/h etc.) |
| GIF posts | — (403 `PREMIUM_REQUIRED`) | Yes | `SocialService.validGifPost` |
| Image upload/posts | Coming Soon | Coming Soon | Non-GIF image rejected 400 for every plan; UI button disabled "Image — Coming soon" |
| Portfolios | 1 | 5 | Existing (Phase 4) |
| AI generations | 100/month (10/day) | 1,000/month (100/day) | Existing `app.ai.*` config, defaults already 100/1000 |
| Organization members | 5 | 50 | Owner's plan; checked at invite and accept; pending invites may exceed, membership never does (`ORG_MEMBER_LIMIT_REACHED`) |
| Business products | 10 | 100 | Owner's plan at add time (`BUSINESS_PRODUCT_LIMIT_REACHED`) |

## GIF post rules

- Post type stays `IMAGE` in the API/DB (no migration); UI labels it
  "GIF (Premium)".
- Accepted: https URL whose path ends `.gif`, or
  `data:image/gif;base64,...` ≤ 2MB with GIF magic bytes.
- Free user + GIF → 403 `PREMIUM_REQUIRED`. Anyone + non-GIF image →
  400 "Image upload is coming soon…".
- Grandfathering: editing a pre-Phase-E image post without changing
  its image stays allowed (also after Premium downgrade). Existing
  content is never deleted by a downgrade; only new adds are capped
  (org invites, business products, GIF posts).

## API / UI

- `GET /api/v1/me/entitlements` now also reports
  `limits.orgMembers`, `limits.businessProducts` and features
  `GIF_POSTS` (premium) / `IMAGE_UPLOAD` (false = Coming Soon).
- Create-post page: GIF (Premium) type, disabled
  "Image — Coming soon" button, free users see upgrade note;
  server remains the authority.
- Billing page Free/Premium lists updated with the numbers above.

## Not changed

- No DB migration, no auth change. Payments still not live
  (checkout honestly disabled until keys/webhook configured), so
  Premium is currently grantable only via existing
  subscription/entitlement rows.
