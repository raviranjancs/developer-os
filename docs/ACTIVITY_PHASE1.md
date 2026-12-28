# Activity Phase 1 — Developer Activity completion

Branch `feat/activity-graphql-heatmap` (from Phase 25). No DB or auth
changes. Stop-and-test point: Phases 2–4 not started.

## What already existed (verified in code)

- Dashboard Integration Hub (`/dashboard/integrations`, tabs
  GitHub / LeetCode / GeeksforGeeks): each user enters their own
  username per provider, "Show on my public page", Connect/Update,
  **Sync Now**, Disconnect, last-synced status.
- Public `/u/{username}` Activity section: GitHub / LeetCode / GFG
  stat cards, GitHub heatmap, recent activity feed. A provider that
  is not connected, disabled, or whose fetch fails (with no cache) is
  simply absent — hidden, never zero-filled.
- Server cache: owner-scoped `integration_stats_cache`, 6h TTL,
  stale-on-error, username-change invalidation. LeetCode (public
  GraphQL) and GFG (no official API: community wrapper, then public
  profile JSON, source labelled) already follow cache + hide-on-fail;
  GFG zeroed responses for unknown users are rejected, never shown.

## New in this phase

1. **GitHub GraphQL heatmap (first choice).**
   `GitHubStatsFetcher` now calls `POST https://api.github.com/graphql`
   with `user(login:) { contributionsCollection { contributionCalendar
   { totalContributions weeks { contributionDays { date
   contributionCount contributionLevel color weekday } } } } }`
   using the **server-side** token `GITHUB_TOKEN` (fallback
   `GITHUB_API_TOKEN`). Payload: flat `heatmap`, week columns
   `heatmapWeeks`, `totalContributions`, `heatmapSource="github-graphql"`,
   `heatmapLabel="contributions"`. Levels map
   NONE/FIRST/SECOND/THIRD/FOURTH_QUARTILE → 0–4.
2. **Honest fallback chain.** Token absent → GraphQL is skipped (it
   requires auth). Token invalid / GraphQL `errors` array / network
   failure → jogruber contributions calendar
   (`heatmapSource="github-contributions-api.jogruber.de"`), then
   90-day public-events counts (`heatmapSource="github-public-events"`,
   `heatmapLabel="public activity"` — never called contributions).
   The public heatmap heading shows the real total + source.
   Why the heatmap had no data before: live sync failed on Render
   (Phase 25 diagnosis — all-or-nothing fetch, possible bad token /
   shared-IP rate limit) and the Next fetch cache hid fresh data for
   1h; both fixed in Phase 25, GraphQL added here.
3. **Frontend field fix.** LeetCode/GFG cards read fields the backend
   never sent (`totalSolved`, `score`, `problemsSolved`) and showed
   "—". They now read `solvedTotal`, `codingScore`,
   `totalProblemsSolved`, `instituteRank`. GitHub card shows
   Contributions when known.

## Owner setup: GITHUB_TOKEN on Render

Without a token everything still works via the labelled fallbacks;
the token enables the official GraphQL calendar and raises REST
limits (60/hr per IP → 5,000/hr).

1. GitHub → Settings → Developer settings → Personal access tokens →
   **Fine-grained tokens** → Generate new token.
   - Resource owner: your account. Repository access: **Public
     repositories (read-only)** is enough — the calendar reads public
     contribution data for any public username.
   - Permissions: no extra permissions needed for public data
     (Metadata read is automatic). Do **not** grant write scopes.
   - Set an expiry you will actually rotate (e.g. 90 days).
   (Classic PAT alternative: scope `read:user` only.)
2. Render → backend service → Environment → add
   `GITHUB_TOKEN` = the token (legacy name `GITHUB_API_TOKEN` also
   works; `GITHUB_TOKEN` wins if both are set). Save → deploy.
3. Dashboard → Integration Hub → GitHub → **Sync Now** → re-publish
   from Homepage Builder. Public heatmap heading should read
   "N contributions in the last year · Source: GitHub GraphQL API".
4. Never put the token in Vercel/`NEXT_PUBLIC_*`, the repo, or chat.
   Rotate by replacing the Render env var and redeploying; an
   expired/invalid token degrades to the labelled fallback, it does
   not break the page.

## Verification

- New `GitHubGraphQlHeatmapTest` (5 tests, mocked HTTP): GraphQL
  parsing (weeks/days/count/level/color/weekday/total, token header,
  query), invalid-token fallback, GraphQL-errors fallback, no-token
  skips GraphQL, level mapping.
- Backend test suite + web typecheck/build: see commit/PR report.
- Live check after deploy (owner): Sync Now with token set →
  GraphQL source label; remove token → jogruber label; LeetCode/GFG
  usernames connected → real numbers, wrong username → card hidden.
