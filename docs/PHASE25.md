# Phase 25 — GitHub sync fetch resilience

Live failure: Sync Now for GitHub user `raviranjancs` returned a
generic "Could not fetch GITHUB stats…" twice; `lastSyncAt` never
updated; no Activity card/heatmap on the public page.

## Diagnosis

Verified from the VM (unauthenticated, same User-Agent/Accept as the
backend): all four endpoints return 200 for `raviranjancs` —
`api.github.com/users/{u}`, `/repos`, `/events/public`, and the
jogruber contributions calendar (102 contributions last year).
Username storage/normalization was already correct. So the live
failure is environment-side, and the old code made it total and
invisible:

1. **All-or-nothing**: everything was gated on the profile call.
   One failed request hid the whole card even if repos/events/
   contributions answered.
2. **Optional token could break public data**: if Render has a
   `GITHUB_TOKEN`/`GITHUB_API_TOKEN` set and it is invalid/expired/
   SSO-restricted, GitHub returns 401/403 for *public* data too.
   Unauthenticated from Render's shared egress IP can also hit the
   60 req/hr limit (403, `x-ratelimit-remaining: 0`).
3. **No detail anywhere**: non-2xx was debug-logged without status
   context and the owner saw only "try again".
4. **Public page hid a successful sync for up to an hour**: the
   Next fetch cache for `/activity` had `revalidate: 3600` and
   cached the empty pre-sync response (backend already caches 6h).
5. Connected-profiles snapshot was actually correct (verified live:
   published snapshot contains the GITHUB integration after
   re-publish); the page was serving ISR-stale HTML.

## Fix

- `StatsHttpClient.getDetailed` → status + credential-free detail
  (incl. GitHub rate-limit remaining/reset, retry-after). JDK client
  logs WARN host/path/status; never headers/tokens.
- `StatsFetcher.FetchOutcome` → payload + owner-facing detail.
- GitHub fetcher: four independent calls; 401/403 with a configured
  token retries unauthenticated; transient (0/429/5xx) retries once;
  profile missing but repos/events/contributions present still
  builds a card with unknown counts as `null` (never 0); heatmap
  contributions → labelled public-events fallback (unchanged);
  total failure returns per-endpoint detail.
- Sync response surfaces the specific detail (and partial-success
  note); failed sync marks the account `DEGRADED`; success still
  updates `lastSyncAt` + `HEALTHY`.
- Web: activity `revalidate` 3600 → 60; snapshot normalize defaults
  `integrations` (and other module collections); pretty provider
  label on connected-platform chips; null-safe stat formatting.

## Verification

- New `GitHubStatsFetcherResilienceTest` (6 tests, mocked HTTP):
  bad-token retry, profile-403 partial card, contributions-only
  card, specific total-failure detail, 404 detail, username
  normalization.
- Backend: **240 tests, 0 failures** (offline m2 cache).
- Web: typecheck clean, `next build` passed.
- Real endpoints probed with curl (above). Not live-verified:
  deploy, then Sync Now for `raviranjancs` → card/heatmap on
  `/u/shilptest` within ~60s. If it still fails, the sync message
  now names the cause (e.g. rate-limit reset time) — setting a
  valid `GITHUB_TOKEN` on Render raises the limit to 5000/hr.
