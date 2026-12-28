# Phase 23 — Backend (activity stats, contact company, Ask-AI language)

Backend only. No frontend changes in this phase; this file is the exact
contract for the frontend work.

## 1. Public activity — `GET /api/v1/public/u/{username}/activity`

No auth. Same visibility rule as the public page: unknown,
unpublished, suspended or deleted username = **404**. A provider the
user has not connected, has disabled, or whose stats could not be
fetched (and has no cache) is **absent** from `providers` — render
nothing for it, never a zero placeholder.

```jsonc
{
  "success": true,
  "message": "Operation successful",
  "data": {
    "providers": {
      "github": {
        "provider": "github",
        "username": "alice-dev",
        "profileUrl": "https://github.com/alice-dev",
        "name": "Alice",                 // may be null
        "avatarUrl": "https://…",        // may be null
        "bio": "…",                      // may be null
        "publicRepos": 12,
        "followers": 10,
        "following": 5,
        "totalStars": 34,                // null if repos call failed
        "starsBasis": "sum of public repos",
        "repositories": [                // top 6 by stars, may be []
          { "name": "api", "fullName": "alice-dev/api",
            "description": "…", "language": "Java",
            "stars": 7, "forks": 1,
            "url": "https://github.com/alice-dev/api",
            "pushedAt": "2026-12-27T10:00:00Z" }
        ],
        "recent": [                      // ≤10 public events, newest first
          { "type": "PushEvent", "title": "Pushed 3 commits to alice-dev/api",
            "repo": "alice-dev/api", "url": "https://github.com/alice-dev/api",
            "createdAt": "2026-12-27T10:00:00Z" }
        ],
        "heatmap": [ { "date": "2026-12-27", "count": 5, "level": 3 } ],
        "heatmapLabel": "contributions", // or "public activity", or null
        "heatmapSource": "github-contributions-api.jogruber.de",
        //   or "github-public-events", or null when heatmap is []
        "totalContributions": 42,        // null unless heatmapLabel="contributions"
        "fetchedAt": "2026-12-28T08:00:00Z",
        "stale": false                   // true = refresh failed, cached data
      },
      "leetcode": {
        "provider": "leetcode",
        "username": "alice_lc",
        "profileUrl": "https://leetcode.com/u/alice_lc",
        "solvedTotal": 120, "easySolved": 60,
        "mediumSolved": 50, "hardSolved": 10,
        "acceptanceRate": 75.0,          // percent, may be null
        "ranking": 12345,                // may be null
        "reputation": 9,
        "streak": 4, "totalActiveDays": 80,
        "heatmap": [ { "date": "2026-12-27", "count": 3, "level": 2 } ],
        "heatmapLabel": "submissions",
        "heatmapSource": "leetcode.com/graphql",
        "recent": [                      // ≤10 recent accepted submissions
          { "title": "Two Sum", "titleSlug": "two-sum",
            "url": "https://leetcode.com/problems/two-sum/",
            "occurredAt": "2026-12-27T08:00:00Z" }
        ],
        "fetchedAt": "…", "stale": false
      },
      "gfg": {
        "provider": "gfg",
        "username": "alicegfg",
        "profileUrl": "https://www.geeksforgeeks.org/user/alicegfg",
        "source": "geeks-for-geeks-api.vercel.app", // or "geeksforgeeks.org"
        "codingScore": 850,              // may be null (profile-page source)
        "totalProblemsSolved": 210,      // may be null (profile-page source)
        "instituteRank": 12,             // may be null
        "solvedByDifficulty": { "easy": 100, "medium": 90, "hard": 20 },
        // ^ only when the wrapper API provides it; keys subset of basic/easy/medium/hard
        "currentStreak": 3, "maxStreak": 9,  // only when provided
        "fetchedAt": "…", "stale": false
      }
    },
    "fetchedAt": "2026-12-28T08:00:00Z"  // newest provider fetch; null if providers={}
  },
  "timestamp": "…"
}
```

Semantics:

- Stats come from each user's own connected `IntegrationAccount`
  username (GitHub public API, LeetCode public GraphQL, GFG public
  profile sources). No tokens required; optional `GITHUB_TOKEN`
  (or legacy `GITHUB_API_TOKEN`) env only raises GitHub rate limits.
- Cache: owner-scoped table `integration_stats_cache`
  (unique owner+provider, JSON payload, `fetched_at`), **6h TTL**.
  Fresh cache is served without outbound calls.
- **Stale-on-error**: refresh failure serves the cached payload with
  `"stale": true`. **Hide-on-failure**: no cache + failure = provider
  absent. Changing the connected username invalidates old-username
  cache (never served).
- GitHub heatmap honesty: contributions calendar
  (`github-contributions-api.jogruber.de/v4/{user}?y=last`) when
  reachable, labelled `heatmapLabel:"contributions"`. Otherwise daily
  public-event counts for the last 90 days, labelled
  `heatmapLabel:"public activity"`, `totalContributions:null`.
  Frontend must label the heatmap from `heatmapLabel`, not assume
  "contributions".
- `activity` (and `contact`, `ai`) are now reserved portfolio slugs.

## 2. Sync Now — `POST /api/v1/me/integrations/{provider}/sync`

Auth: ROLE_USER (owner from JWT). `{provider}` = `github` |
`leetcode` | `gfg` (case-insensitive). No longer 501: force-refreshes
the caller's own cache, bypassing the TTL, and updates the account's
`lastSyncAt`.

- Unknown provider → **400**; provider not connected by the caller
  (including another user's) → **404**; connected but disabled → **400**.
- Provider outcomes are **HTTP 200** with in-band status:

```jsonc
{
  "success": true,               // mirrors data.synced
  "message": "GITHUB stats synced.",
  "data": {
    "synced": true,
    "provider": "GITHUB",        // uppercase enum name
    "username": "alice-dev",
    "stale": false,
    "fetchedAt": "2026-12-28T08:00:00Z",
    "message": "GITHUB stats synced.",
    "stats": { /* full provider object, same shape as §1 */ }
  }
}
```

  - Refresh failed, cache exists: `synced:false, stale:true`,
    `stats` = cached provider object, message explains.
  - Refresh failed, no cache: `synced:false, stale:false`,
    `stats:null, fetchedAt:null`, message tells the user to check the
    username is correct and public. Show the message; do not show zeros.

## 3. Contact — `POST /api/v1/public/u/{username}/contact`

(also `/u/{username}/{slug}/contact`, now permit-all in security config
like the non-slug route).

Request adds optional **`company`** (≤150 chars, sanitized server-side;
blank = stored as absent). Everything else unchanged:

```jsonc
{ "name": "Recruiter Rita", "email": "rita@example.com",
  "company": "Acme Labs",            // optional, NEW
  "subject": "Backend role",         // optional
  "message": "Hello…" }
```

- 201 `{ data: { id, status, createdAt } }` as before. Unpublished
  username = 404 before body validation, as before.
- **Rate limit: 5 submissions / rolling hour per (client IP,
  username)** → **429** with `Retry-After` (env
  `PUBLIC_CONTACT_RATE_LIMIT_PER_HOUR`). The legacy 3-per-10-min per-IP
  limiter now guards only the platform `/api/contact` form.
- Privacy: only sender-provided `name/email/company/subject/message`
  are stored (plus status/moderation/anti-spam hash). Client IP,
  user-agent and referrer are used transiently for rate limiting and
  are **no longer persisted** on public inquiries.
- `company` already existed on the entity/inbox DTO, so the owner
  inbox (`GET /api/v1/me/inbox`) now actually receives it:
  `items[].company` (nullable). No inbox contract change.

## 4. Ask AI language — `POST /api/v1/public/u/{username}/ai/chat`

Request adds optional **`language`**: `"en"` (default) | `"hi"` |
`"hinglish"`.

```jsonc
{ "message": "What has Alice built?",
  "history": [ { "role": "user", "content": "…" } ],   // optional, unchanged
  "language": "hinglish" }
```

- Response unchanged: `{ data: { available, answer } }`.
- `hi` = Hindi in Devanagari; `hinglish` = Hindi in Roman script mixed
  with English. The portfolio-only guardrail is unchanged; refusal and
  unavailable messages are localized too.
- Invalid language on a published portfolio → **400**
  (`language must be one of: en, hi, hinglish`). Unpublished username
  stays **404** even with an invalid language (parsed after the
  published check, same rule as contact validation).

## 5. Schema / migration

- New entity/table `integration_stats_cache`
  (`owner_id, provider, username, payload TEXT, fetched_at`, unique
  owner+provider) — created by Hibernate `ddl-auto=update`.
- `backend/src/main/resources/db/migration/V19__phase23_integration_stats_cache.sql`
  carries the equivalent idempotent DDL (plus
  `contact_inquiries.company` backfill, which already exists since V1)
  for manual Neon application / future Flyway. Flyway remains disabled.

## 6. Tests

New: `StatsFetcherParsingTest` (7, fixture parsing incl. GitHub
contributions vs labelled events fallback, LeetCode, GFG wrapper +
profile-page + honest failure), `IntegrationStatsServiceTest` (8, TTL,
stale-on-error, hide-on-failure, username-change invalidation, owner
isolation, Sync Now outcomes), `PublicContactRateLimiterTest` (2,
5/hour per IP+username + company sanitizing), `AskAiLanguageTest` (4,
prompt instruction, guard intact, 400/404 ordering, localized refusal).
Updated: `PortfolioServiceTest` (company in inbox, IP/UA/referrer not
stored), `MePhase13ServiceTest` (501 test removed with the dead code).

Full backend suite: **234 tests, 0 failures**
(`mvn -o -Dmaven.repo.local=$HOME/workspace/tools/m2repo test`,
`JAVA_HOME=$HOME/workspace/tools/jdk`).
