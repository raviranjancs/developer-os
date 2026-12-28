# VEYRA Phase 5 — Platform Services

Search (people/orgs/projects/posts/articles, visibility-enforced, suggestions, pagination, V24 trigram/FTS indexes), notification preferences, analytics beacon (no IP), central EntitlementService + /me/entitlements, email outbox (honest disabled unless Resend configured). UI: /search, CmdK global results, preferences in settings, beacon on /u /b, entitlements on billing.

Tests: backend 298 pass; web typecheck/build pass, services.test.mjs pass.
Caveats: Flyway disabled, apply V24 manually after backup (ddl-auto creates tables); search excludes owners with PRIVATE profile; server-side portfolio view still stores SHA-256 IP hash for uniques (beacon/track IP-free); outbox single-instance.
