# Phase 23 — oneaios parity: activity, search, Ask AI language

User approved DB tables. Shilp branding, each user's own data.
No admin login UI on public page, no Verified badges.

## Backend (docs/PHASE23-backend.md)
- integration_stats_cache table (V19, ddl-auto creates, Flyway disabled), 6h TTL, stale-on-error, hide-on-failure.
- GitHub/LeetCode/GFG per-user fetchers from dashboard-connected usernames; heatmap labelled contributions vs public-activity fallback; never hardcoded numbers.
- GET /api/v1/public/u/{username}/activity (404 unpublished), dashboard Sync Now fixed (was 501).
- Contact optional company, 5/hour/IP+username rate limit, IP/UA/referrer no longer stored.
- Ask AI language en/hi/hinglish, portfolio-only guard unchanged.
- Backend tests: 234 pass, 0 failures.

## Frontend
- Activity stat cards (hide absent), GitHub heatmap + legend + mobile scroll, recent activity feed.
- Cmd/Ctrl+K search sections/projects/skills/experience, keyboard nav, navbar button.
- Ask AI suggested chips (existing) + reply language selector English/Hindi/Hinglish.
- Footer Explore/Work/Elsewhere columns.
- Contact Company (optional) + accurate privacy note.
- Web typecheck + build pass.

## Verify after deploy
Connect GitHub/LeetCode/GFG usernames in dashboard -> Sync Now -> public Activity cards/heatmap; Cmd+K; Ask AI Hindi/Hinglish reply; contact company in inbox + rate limit.
