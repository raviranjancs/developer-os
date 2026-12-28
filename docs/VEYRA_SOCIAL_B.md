# VEYRA Social Phase B — Feed

Status: built locally on `feat/social-b-feed`, **not pushed**. Owner DB
approval given 2026-12-28. Stops for review before Phase C.

## What shipped

- **`/home` feed** with For You / Following / Latest tabs, cursor
  pagination ("Load more"), empty states, mobile bottom nav Home.
- **Interests**: provisional 12-item catalogue (`InterestCatalogue`,
  slugs stable, labels owner-editable), chosen at signup
  (`/home?interests=1` step, skippable by navigating away) and editable
  in Social settings. Max 10 per user, server-enforced.
- **Post interest tags**: up to 5 per post in the create/edit editor,
  stored in `post_interests`, shown as badges on post cards.
- **Hashtags & mentions**: extracted server-side (`SocialText`),
  returned on `PostDto`, rendered as links (#tag → `/search?q=tag`,
  @user → `/u/user/posts`). Rendering stays text-only (XSS-safe).
- **Migration V26**: `interests`, `user_interests`, `post_interests`,
  feed index, catalogue seed. Idempotent; Flyway still disabled —
  `ddl-auto=update` creates tables, apply V26 manually after a Neon
  backup for indexes/seed (catalogue also seeds lazily in code).

## APIs

- `GET /api/v1/me/feed?tab=for-you|following|latest&cursor=&limit=`
- `GET /api/v1/public/feed?tab=latest|for-you` (anonymous; Following
  requires login)
- `GET /api/v1/public/interests`, `GET|PUT /api/v1/me/interests`
- Post create/PATCH accept `interestSlugs` (PATCH null = unchanged).

## Ranking (For You)

Candidate pool: PUBLIC posts, last 30 days, excluding own posts,
inactive/deleted authors and PRIVATE-profile authors. FOLLOWERS posts
never appear in Latest/For You. Following tab = followed authors
(PUBLIC + FOLLOWERS), reverse-chronological.

```
score = 3.0 * interestMatch    // |post interests ∩ viewer interests|
                               //   / |viewer interests| (hashtag equal
                               //   to an interest slug counts too)
      + 2.0 * followAffinity   // 1 following, 0.5 follow-of-follow, else 0
      + 1.5 * exp(-ageHours/48)
      + 1.0 * min(1, log1p(likes + 2*comments + saves) / log1p(100))
```
Ties: createdAt desc, id desc. No ML, no paid boosting.

Pagination: opaque base64url cursor. Chronological tabs carry
`(createdAt,id)`; For You carries a snapshot `(asOf,score,createdAt,id)`
so scores don't reshuffle between pages. Candidate window is the
newest 500 posts per tab (v1 bound).

## Verification

- Backend **304 tests, 0 failures** (6 new `FeedServiceTest`:
  followers/private/own exclusion, following visibility, cursor
  stability, ranking order, interests validation, hashtag/mention
  extraction).
- Web typecheck clean, `next build` passed (`/home` route), unit
  tests 5/5.

## Limitations / next

- No live E2E yet; deploy backend+frontend together, then verify
  `/home` tabs, signup interests step, post tagging.
- Suggested people / notifications / search tabs are Phase C
  (search itself shipped in VEYRA Phase 5).
- Interest catalogue is provisional — owner may rename labels;
  changing slugs after use would orphan tags.
- Feed candidate window 500; revisit with keyset queries at scale.
