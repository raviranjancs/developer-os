# Shilp — Social Layer Design (for approval)

> **Status: Phase A + B + C + D implemented** (owner approved DB tables
> 2026-12-28; Phase B in docs/VEYRA_SOCIAL_B.md, C+D in
> docs/VEYRA_SOCIAL_CD.md), stopped for review before Phase E. Premium limit numbers are
> **TBD (owner)** — none are invented here.
>
> Phase A notes: image = https URL or data URL (png/jpeg/webp/gif,
> decoded ≤2MB, magic-byte checked); comment edit/delete is own-only
> (post author cannot delete others' comments — owner decision pending);
> auto-share settings exist, default OFF, no auto-posting yet; list
> endpoints unpaginated until Phase B cursor feed.

## 0. Principles (apply to every phase)

1. **Own content only.** A user can create/edit/delete only their own posts,
   comments and profile data. Ownership is derived server-side from the JWT,
   never from a client-sent `user_id`. Cross-user access returns 404 (not
   403) so existence is not leaked, except where a public resource is meant
   to be visible.
2. **Visibility is enforced in SQL/service layer**, never only in the UI:
   `PUBLIC` posts are visible to everyone; `FOLLOWERS` posts only to the
   author and accepted followers. Blocked users see nothing of the blocker
   and vice versa (Phase D).
3. **Auto-share is opt-in.** GitHub/portfolio activity is never posted
   automatically unless the user explicitly enables it per source, and every
   auto-shared post is deletable like a manual post. Default: OFF.
4. **No fake numbers.** Counts (likes/comments/followers) come from real
   rows/counters maintained transactionally.
5. **Mobile-first UI** with a bottom navigation bar on small screens
   (Home, Search, Create, Notifications, Profile); desktop keeps the
   existing sidebar/topbar pattern. Solid blue `#2563EB`, light/dark.
6. **Indexes + permission tests** ship with every phase (see §7).
7. **Reuse existing platform:** `users`, JWT auth, notifications table
   pattern, billing/entitlements (`docs/BILLING.md`), rate-limit approach
   used by contact/enquiry forms, avatar storage pattern.

## 1. Data model (proposed, per phase)

Conventions: `id` UUID/BIGSERIAL consistent with existing entities,
`created_at`/`updated_at` timestamps, FKs with `ON DELETE CASCADE` where
noted, soft-delete (`deleted_at`) for posts/comments/users where recovery
or moderation audit matters.

### Phase A tables

| Table | Key columns | Notes |
|---|---|---|
| `social_posts` | `id`, `author_id` FK users, `type` (`TEXT\|IMAGE\|CODE\|PROJECT_LINK`), `body` text, `image_url` nullable, `code_language` nullable, `code_body` nullable, `project_id` FK nullable (author's own project), `link_url` nullable, `visibility` (`PUBLIC\|FOLLOWERS`), `like_count`, `comment_count`, `save_count` (denormalised counters), `deleted_at` | Exactly the fields for its type are populated; validated server-side |
| `social_follows` | `follower_id`, `followee_id`, `created_at`, PK (follower, followee) | No self-follow (check constraint) |
| `social_likes` | `user_id`, `post_id`, `created_at`, PK (user, post) | Toggle = insert/delete |
| `social_comments` | `id`, `post_id`, `author_id`, `body`, `deleted_at` | Flat comments v1 (no threading) |
| `social_saves` | `user_id`, `post_id`, `created_at`, PK (user, post) | Private to saver |

Indexes: `social_posts(author_id, created_at DESC)`,
`social_posts(visibility, created_at DESC) WHERE deleted_at IS NULL`,
`social_follows(followee_id)`, `social_likes(post_id)`,
`social_comments(post_id, created_at)`, `social_saves(user_id, created_at DESC)`.

Counters updated in the same transaction as like/comment/save insert/delete
(or recomputed by query if load is low — decide at implementation; counters
must never drift silently, add a reconciliation job note).

### Phase B tables

| Table | Key columns | Notes |
|---|---|---|
| `interests` | `id`, `slug` unique, `label` | Seeded catalogue, owner-approved list |
| `user_interests` | `user_id`, `interest_id`, PK both | Chosen at signup, editable in settings |
| `post_interests` | `post_id`, `interest_id`, PK both | Author tags post (bounded count, TBD owner) or derived from project tags — decide at implementation |

Feed uses cursor pagination on `(created_at, id)` — no offset scans.
Index: `social_posts(created_at DESC, id DESC) WHERE deleted_at IS NULL`.

### Phase C

- Reuse/extend `notifications`: `type` (`FOLLOW\|LIKE\|COMMENT\|MENTION?`),
  `actor_id`, `recipient_id`, `post_id` nullable, `read_at`.
  Index `notifications(recipient_id, created_at DESC)`.
- Search: Postgres `ILIKE`/trigram (`pg_trgm`) on username/display name and
  post body; index decision at implementation (extension availability on
  Neon to verify). No external search service in v1.
- Suggested people: query over shared interests + follow-of-follow, excluding
  self/already-followed/blocked.

### Phase D tables

| Table | Key columns | Notes |
|---|---|---|
| `social_reports` | `id`, `reporter_id`, `post_id`/`comment_id`/`reported_user_id`, `reason`, `status` (`OPEN\|ACTIONED\|DISMISSED`), `reviewed_by`, `reviewed_at` | One open report per reporter per target (unique partial index) |
| `social_blocks` | `blocker_id`, `blocked_id`, PK both | Blocking also removes follow edges both ways |

Moderation actions reuse super-admin role + `audit_logs`.

### Phase E

No new billing tables. Social limits check existing entitlement/subscription
state server-side (`docs/BILLING.md` rule: entitlements only from verified
webhooks/admin grants). Limit values **TBD (owner)** — e.g. posts/day, image
posts, saved items, follow cap: all TBD, stored as server config/plan data,
never hardcoded in the client.

### Auto-share (opt-in, any phase it lands)

`social_autoshare_settings(user_id, source, enabled)` — source
`GITHUB_ACTIVITY|PORTFOLIO_PUBLISH|PROJECT_UPDATE`; default disabled rows
absent = off. Auto posts are normal `social_posts` with `source` marker.

## 2. APIs (proposed, `/api/v1`)

All authenticated endpoints derive the user from JWT. Public reads respect
visibility + blocks.

### Phase A
- `POST /me/posts` · `GET /me/posts` · `PATCH /me/posts/{id}` ·
  `DELETE /me/posts/{id}` (own only)
- `GET /public/posts/{id}` (visibility-checked), `GET /public/u/{username}/posts`
- `POST /me/follows/{username}` · `DELETE /me/follows/{username}` ·
  `GET /public/u/{username}/followers|following`
- `POST|DELETE /me/posts/{id}/like`, `POST|DELETE /me/posts/{id}/save`,
  `GET /me/saved-posts`
- `GET /public/posts/{id}/comments` · `POST /me/posts/{id}/comments` ·
  `PATCH|DELETE /me/comments/{id}` (own only; post author may delete comments
  on own post — owner to confirm)

### Phase B
- `GET /me/feed?tab=following|for-you&cursor=…&limit=…` →
  `{ items, nextCursor }`
- `GET /public/interests`, `PUT /me/interests` (signup step + settings)

### Phase C
- `GET /me/notifications?cursor=…`, `POST /me/notifications/read`
- `GET /public/search/people?q=…`, `GET /public/search/posts?q=…`
- `GET /me/suggested-people`

### Phase D
- `POST /me/reports`, `POST|DELETE /me/blocks/{username}`
- Super-admin: `GET /admin/social/reports`, `POST /admin/social/reports/{id}/action`
  (dismiss / remove content / suspend user), all audited
- `DELETE /me/account` (existing account-deletion gap — coordinate, do not
  duplicate), post deletion already Phase A

### Phase E
- Limit checks inside Phase A–D write endpoints; `403/429` with a clear
  `PREMIUM_LIMIT` error code + upgrade hint. No client-side enforcement.

## 3. Feed ranking (Phase B, documented formula)

**Following tab:** posts from followed authors (visibility-checked),
strictly reverse-chronological, cursor paginated. No ranking.

**For You tab:** candidate pool = recent public posts (window TBD owner,
e.g. last N days) excluding own/blocked/reported-removed; scored:

```
score = w_interest * interestMatch        // shared interests / author interests, 0..1
      + w_follow   * followAffinity       // 1 if following author, 0.5 if follow-of-follow, else 0
      + w_recency  * recencyDecay         // exp(-ageHours / halfLifeHours)
      + w_engage   * engagementNorm       // log(1 + likes + 2*comments + saves), normalised
```

Weights and half-life are server config with documented defaults chosen at
implementation and tuned only by owner decision. Ties broken by
`(created_at, id)` for stable cursor pagination; because scores change over
time, For You pagination uses a snapshot cursor (score+id at page time) —
exact approach decided at implementation and documented in code. No ML, no
hidden signals, no paid boosting.

## 4. Screens (mobile-first, bottom nav)

- **Bottom nav (mobile):** Home · Search · Create (+) · Notifications ·
  Profile. Desktop: existing shell + Social section in menu.
- `/home` — Following / For You tabs, infinite scroll (cursor), post cards
  (text/image/code block with language label/project link card), like /
  comment / save actions, visibility badge on own posts.
- Create/edit post sheet — type picker, body, image upload, code editor
  (plain textarea + language select v1), project picker (own projects),
  visibility toggle, interest tags.
- Post detail `/p/{id}` — comments, like/save, report/block menu.
- Profile social tab on `/u/{username}` — posts, follower/following counts
  and lists, Follow button (not on own profile).
- `/search` — People / Posts tabs. `/notifications` — list + unread badge.
- Suggested people rail/section on `/home` and search.
- Signup interests step (skippable), settings page for interests,
  auto-share toggles, blocked users list.
- Super-admin moderation queue (Phase D).
- Empty states everywhere (no follows yet → suggested people; no posts →
  create CTA). Light/dark, solid `#2563EB`, no gradients/glow.

## 5. Safety & abuse (Phase D, designed in from A)

- **Rate limits** server-side per user+IP on post/comment/like/follow/report
  creation (reuse existing limiter pattern; values TBD owner).
- **Image checks:** allow-list MIME by content sniffing (not extension),
  max size TBD owner, strip EXIF, store via existing media/avatar pattern,
  serve with safe content-type + `nosniff`.
- **XSS-safe rendering:** post/comment bodies rendered as text; any markdown
  subset sanitised server- and client-side; code blocks escaped; links
  `rel="noopener noreferrer"`, `javascript:` URLs rejected (existing rule).
- **Report/block/moderation** as §1–2; removed content soft-deleted with
  audit trail; suspended users cannot post/comment/follow.
- **Deletion:** post/comment soft-delete (author), account deletion removes
  or anonymises social content per owner-approved policy (TBD) and cascades
  follows/likes/saves.
- **Privacy:** saves and block lists are private; followers-only posts never
  appear in search, For You, sitemaps or public APIs for non-followers.

## 6. Phases & stop points

| Phase | Scope | DB change | Stop for |
|---|---|---|---|
| A | Posts CRUD + visibility, follow, likes/comments/saves | New tables §1A | Owner test |
| B | `/home` feed tabs, cursor pagination, interests, ranking | Interests tables | Owner test |
| C | Notifications, search, suggested people | Notification types/indexes | Owner test |
| D | Report/block/moderation, rate limits, image/XSS hardening, deletion | Reports/blocks tables | Owner test |
| E | Premium limits server-side via existing billing | None (config/plan data) | Owner sets limits first |

Each phase: migration file (next Flyway version, idempotent style as
existing), backend tests, web typecheck + build, docs update, PR for owner
merge approval. No phase starts before the previous is reviewed.

## 7. Tests required per phase

Permission matrix tests for every endpoint: anonymous / author / follower /
non-follower / blocked / suspended / super-admin — including edit/delete of
others' content (404), followers-only leakage via feed/search/detail,
self-follow rejection, duplicate like/save idempotency, counter accuracy,
cursor pagination stability, ranking formula unit tests (Phase B), rate-limit
and image-validation rejection (Phase D), premium limit enforcement with and
without entitlement (Phase E).

## 8. Open decisions for owner (before/at each phase)

1. Interest catalogue list (Phase B) and max tags per post.
2. Can a post author delete others' comments on their post? (Phase A)
3. Image max size + allowed types; storage choice if beyond current pattern.
4. Rate-limit values (Phase D).
5. Account-deletion policy for social content (Phase D).
6. **All premium limit numbers (Phase E) — TBD owner.**
7. Auto-share sources and default post visibility for auto-shared posts.
