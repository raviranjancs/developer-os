# Phase 20 — Ask AI BYOK, performance/overflow, SEO, avatar, security

User ask: check performance + text overflow; Ask AI not working; every user
adds own API key, selects provider/model or custom provider (BYOK); AI answers
only portfolio-related questions (explain project etc.), no random Q&A; check
SEO/sitemap; profile upload; dashboard AI agent UI overflow; security check.

## Why Ask AI did not work
It was Gemini-only and required the owner's BYOK key or the platform
`GEMINI_API_KEY` env (unset on Render), so it honestly returned
`available=false`. Now any user can bring their own key/provider/model.

## BYOK (backend + dashboard UI)
- Providers: Gemini, OpenAI, Anthropic, OpenRouter, Custom
  (OpenAI-compatible base URL). Model presets + free text.
- `GET/PUT /api/v1/me/ai-config` (provider/model/baseUrl, write-only apiKey,
  removeApiKey, masked state), `POST /api/v1/me/ai-config/test`
  test-connection (5/min/owner). Key AES-GCM encrypted at rest, never
  returned/logged, never in localStorage.
- Resolution: owner BYOK → platform `GEMINI_API_KEY` → honest not-configured.
- Portfolio-only: server-side topic guard runs before any provider call;
  off-topic (math/news/general knowledge/unrelated code) is politely refused
  and redirected to portfolio topics; grounding system prompt + published
  snapshot only; chat history ≤6 turns; 10/min IP+username rate limit.
- SSRF guard for custom base URL: https only, no credentials/query/fragment,
  localhost/*.local/*.internal and all non-public DNS answers (private,
  link-local, cloud metadata, CGNAT, ULA, reserved) refused on save and
  before each call; redirects never followed; timeouts + 1MB response cap.
  Residual DNS-rebinding TOCTOU documented in backend notes.

## Profile picture upload (no manual V18 needed)
New `user_avatars` table (Hibernate ddl-auto creates it) stores validated
jpeg/png/webp ≤2MB (magic bytes); client resizes to ≤512px first.
Served at `GET /api/v1/public/u/{username}/avatar` (ETag/cache/nosniff).
Set `SHILP_API_PUBLIC_BASE_URL=https://developer-os-6v9h.onrender.com` on
Render and re-publish for slim avatar URLs; without it a data-URL fallback
keeps uploads working. Legacy data URLs still served.

## Performance / overflow / AI UI
Global overflow guards (overflow-x clip, anywhere-wrap, min-width:0,
img/pre/input guards), targeted truncate/break fixes, Ask AI + Recruiter
lazy-loaded, image dimensions/async decoding, hero avatar fetchPriority,
fonts display:swap. Ask AI drawer + AI config page overflow-proof (long
answers/URLs/code/model names/keys/prompts), suggestion chips, honest
unavailable/error+retry states.

## SEO / sitemap
Landing + layout canonical/OG/Twitter/JSON-LD/robots/themeColor;
`/u/{username}` and resume metadata/OG/JSON-LD; robots disallows
dashboard/super-admin/api/auth; sitemap includes published users + resume
URLs, failure-safe, malformed entries dropped. Gaps: no default OG image
asset yet; `NEXT_PUBLIC_SITE_URL` must be set in prod (pre-existing).

## Security findings fixed
- High: legacy admin AI key plaintext at rest + returned in full →
  encrypted, masked-only.
- High: legacy config lookup could pick a user's BYOK row as platform
  config → owner-null-only lookups.
- Medium: Gemini key in URL query (contact moderation) → header;
  `javascript:` URLs blocked for avatar/resume/project links.
- Low: provider response cap, model-id URL validation, avatar rate limit.
- Audited sound: owner isolation, CORS, headers, error leakage, JPA/SQLi,
  XSS (JSON-LD escaped, safe text rendering, noopener links), secrets scan
  clean.

## Verification
Backend 212 tests, 0 failures (15 new Phase 20 tests: provider routing via
fake HTTP, fallback, masked/write-only key, SSRF, topic guard, avatar).
Web typecheck + build pass (40 pages).
Not live-verified: real provider keys (none available), BYOK save/test and
avatar upload against running backend — verify after deploy with test account.

Detail: PHASE20-BACKEND-NOTES.md, PHASE20-FRONTEND-NOTES.md.
