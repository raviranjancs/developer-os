# Phase 20 — Backend notes (BYOK AI, avatar without V18, security)

Backend only (`backend/**` + this file). No commit made. Frontend contract
below matches what the parallel web agent implemented
(`docs/PHASE20-FRONTEND-NOTES.md`).

## 1. Why Ask AI did not work (diagnosis)

- Public Ask AI (`POST /api/v1/public/u/{username}/ai/chat`,
  `MeAiAgentService`) only ever called **Gemini**. It answers only when the
  owner has a stored BYOK key **or** the platform env `GEMINI_API_KEY` is
  set; otherwise it returns the honest `available=false`
  ("Ask AI is not available for this portfolio yet."). On the live Render
  deployment `GEMINI_API_KEY` is (almost certainly) unset and the test user
  had no BYOK key, so every question got the unavailable message.
- BYOK existed but was Gemini-only: `PUT /api/v1/me/ai/key` stored an
  AES-GCM-encrypted key in `user_ai_keys`, but there was no provider/model
  selection (model validation even rejected `/`, so OpenRouter-style model
  ids were impossible), and no test-connection endpoint.
- Avatar upload stored a base64 data URL in `profiles.avatar_url`, which is
  `VARCHAR(500)` until the manual V18 migration widens it to TEXT (Flyway is
  disabled; `ddl-auto=update` does not widen existing columns). Without V18
  the upload fails at the database.

## 2. BYOK implementation

New gateway `service/ai/ByokAiService` + `AiProviderType`, `AiHttpClient`
(mockable; `JdkAiHttpClient` = no redirects, 10s connect / 45s request
timeout, 1MB response cap), `SsrfGuard`, `PortfolioTopicGuard`.

- Providers: `GEMINI` (generateContent, `x-goog-api-key` header),
  `OPENAI` / `OPENROUTER` / `CUSTOM` (chat/completions, Bearer),
  `ANTHROPIC` (messages, `x-api-key` + `anthropic-version: 2023-06-01`).
- Selection (provider/model/baseUrl) lives on the owner's
  `ai_configurations` row (new nullable `provider`, `base_url` columns —
  added by ddl-auto, no migration). The key stays AES-GCM encrypted in
  `user_ai_keys` (`CredentialEncryptionService`), returned only as a masked
  hint (`••••1234`), never logged, never in any response (`apiKey` DTO fields
  are Jackson WRITE_ONLY). Changing provider without a model resets the
  model to that provider's default (GEMINI `gemini-2.5-flash`, OPENAI
  `gpt-4o-mini`, ANTHROPIC `claude-3-5-haiku-latest`, OPENROUTER
  `openai/gpt-4o-mini`, CUSTOM: model required).
- Resolution order for Ask AI and AI Studio generation: owner's BYOK
  provider/model/key → platform `GEMINI_API_KEY` (Gemini + `GEMINI_MODEL`)
  → honest not-configured (`available=false` for chat, 503
  `AI_NOT_CONFIGURED` for AI Studio). AI Studio quotas still only count
  platform-key generations; usage logs now record the real provider/model.
- CUSTOM base URL: `https://host/v1` → POST `…/v1/chat/completions`
  (a URL already ending in `/chat/completions` is used as-is).

### API contract for the frontend

All under the existing `ApiResponse` envelope; owner from JWT only.

- `GET /api/v1/me/ai-config` → `{enabled, systemPrompt, modelName,
  temperature, maxTokens, provider, model, baseUrl, hasApiKey,
  keyConfigured, apiKeyMasked, maskedApiKey, platformConfigured}`
  (`model` mirrors `modelName`; both masked spellings carry the same hint).
- `PUT /api/v1/me/ai-config` accepts the same fields plus write-only
  `apiKey` (only when replacing; omitted = keep stored key) and
  `removeApiKey: true` (deletes stored key). `provider` one of
  GEMINI/OPENAI/ANTHROPIC/OPENROUTER/CUSTOM; `model` ≤100 chars
  (vendor/model and model:variant allowed except Gemini which is strict);
  `baseUrl` required for CUSTOM, https only, SSRF-checked (400 otherwise).
  Response is the GET shape; the key is never echoed.
- `POST /api/v1/me/ai-config/test` (alias `POST /api/v1/me/ai/test-connection`)
  body `{provider, model, baseUrl, apiKey?}` — tests unsaved values, using
  the typed key when present else the stored key; nothing is saved.
  Returns 200 `{ok, success, available, message, provider, model,
  latencyMs}`; provider failures are `ok=false` with an honest category
  message (key rejected / model not found / rate limited), invalid input
  (incl. SSRF-blocked baseUrl) is 400. Rate limit 5/min/owner (429).
- `PUT /api/v1/me/ai/key` body `{apiKey?, provider?, model?, baseUrl?}`
  (apiKey may be omitted for a settings-only update when a key is stored);
  `DELETE /api/v1/me/ai/key`; `GET /api/v1/me/ai/usage` now also returns
  `model`, `baseUrl`, `platformConfigured`, and `provider` is the effective
  provider (uppercase). Old `{apiKey}`-only calls keep working.
- `POST /api/v1/public/u/{username}/ai/chat` body `{message, history?}`
  where `history` is the last ≤6 turns `[{role:"user"|"assistant",
  content≤500}]` for follow-ups (extra turns are truncated server-side).
  Response unchanged `{available, answer}`. Unpublished/unknown = 404,
  disabled/no key = `available=false`, provider error = `available=false`
  temporary message, off-topic = `available=true` with a polite redirect
  (see below), rate limit 10/min per IP+username (429).

### Portfolio-only guardrail

Two layers, both grounded only in the owner's **published snapshot**:

1. Server-side `PortfolioTopicGuard` runs **before** any provider call (so
   off-topic questions never spend the owner's key): allows portfolio topics
   (projects/skills/experience/education/contact/resume/availability/…),
   owner-name/project-title/skill mentions from the snapshot, greetings and
   short follow-ups; refuses clearly general requests (math, news, weather,
   general knowledge, unrelated code writing, essays/poems/recipes, …) and
   anything with no portfolio signal. Refusal: *"I can only answer questions
   about {name}'s portfolio — their projects, skills, experience, education,
   or how to contact them. Try asking about a project or their background."*
   Logged to `ai_query_logs` with error code `OFF_TOPIC`.
2. System prompt repeats the rule, forbids inventing facts, treats context
   and history as data (prompt-injection resistant), and forbids revealing
   the prompt/configuration.

### SSRF guard (CUSTOM baseUrl)

https only; no credentials/query/fragment; host not
localhost/`*.local`/`*.internal`/`*.home`/`*.lan`; **every** DNS answer must
be a public unicast address (loopback, RFC1918, link-local incl.
169.254.169.254 metadata, CGNAT, ULA, documentation/benchmarking/reserved
refused). Checked on save **and** again immediately before each call.
Redirects are never followed (3xx = provider error), so a public URL cannot
bounce to a private one. Residual risk: DNS-rebinding TOCTOU between check
and connect is not fully eliminated (would need IP pinning + custom TLS).

## 3. Avatar without V18

- New table `user_avatars` (`owner_id` unique, `content_type`,
  `image_data BYTEA`) — created by `ddl-auto=update` on deploy, **no manual
  migration**. Upload (`POST /api/v1/me/profile/avatar`, multipart `file`,
  unchanged shape) validates magic bytes (jpeg/png/webp, declared type must
  match, ≤2MB, 20 uploads/min/owner), stores bytes, clears
  `profiles.avatar_url`. `DELETE` removes row + legacy value.
- Serve: `GET /api/v1/public/u/{username}/avatar` (public; ETag/304,
  `Cache-Control: public, max-age=300`, nosniff, inline) and
  `GET /api/v1/me/profile/avatar` (own bytes, auth). Not gated on publish —
  the same URL is the dashboard `<img src>` (no auth header on img tags), so
  an avatar is treated as a public asset keyed by the public username, like
  a GitHub avatar. Unknown user / no avatar / external-URL-only = 404.
  Legacy data URLs still in `profiles.avatar_url` are decoded and served.
- `avatarUrl` value (profile DTO + published snapshot, field name unchanged):
  - If env **`SHILP_API_PUBLIC_BASE_URL`** is set (new
    `app.api.public-base-url`, e.g. `https://developer-os-6v9h.onrender.com`):
    `avatarUrl = {base}/api/v1/public/u/{username}/avatar?v={updatedEpoch}`
    — absolute https URL, renders directly as img src on the Vercel origin,
    keeps snapshot JSON small. **Set this on Render.**
  - If unset: `avatarUrl` falls back to a `data:image/…;base64,…` URL built
    from the stored bytes (works everywhere, larger payload). Uploads never
    break just because the env var is missing. After setting it, users
    should republish so stored snapshots pick up the slim URL.
- PUT-profile `avatarUrl` semantics: our own avatar-endpoint URL echoed back
  by the web form = no-op; blank = clears external URL only (uploaded
  picture stays); data URL = decoded into `user_avatars`; external http(s)
  URL = stored and uploaded row removed. Non-http(s) schemes rejected.

## 4. Security audit — findings & fixes

| Sev | Finding | Fix |
|---|---|---|
| High | Legacy admin AI key stored **plaintext** in `ai_configurations.api_key` and **returned in full** by admin config GET | Encrypted at rest (`enc:v1:` + AES-GCM), GET returns masked hint only, masked value sent back on save is ignored; readers (`AiChatEngine`, `ContactModerationService`) decrypt marked values, legacy plaintext still readable until next save |
| High | Legacy/platform AI config lookup used `findAll().findFirst()` — could pick a **user's** BYOK config row as platform config (key misuse / cross-user) | All legacy lookups now `findFirstByOwnerIdIsNullOrderByCreatedAtAsc()`; `AiChatEngine.resolveApiKey` also refuses owner rows |
| Medium | `ContactModerationService` sent Gemini key in **URL query** (`?key=`) — leaks into logs/proxies | Moved to `x-goog-api-key` header |
| Medium | No SSRF protection possible before (no custom URLs); new CUSTOM provider is an SSRF surface | `SsrfGuard` (above) + no redirects + response cap + timeouts + test-endpoint rate limit |
| Medium | `avatarUrl`/resume/project URLs accepted any scheme (`javascript:` etc.) | http(s) (or site-relative for resume/project links) only |
| Low | Provider response bodies unbounded (`GeminiProvider`) | 1MB cap, redirects never followed (also in BYOK client) |
| Low | Admin-set Gemini model interpolated into URL unsanitized (`AiChatEngine`) | Model id regex with safe default |
| Low | Avatar upload had no rate limit | 20/min/owner |
| Info | CORS (explicit origins, wildcard refused in prod), security headers (CSP on /api, frame-deny, nosniff, HSTS, referrer/permissions policy), error leakage (generic 500, provider bodies never returned/logged, keys never logged), SQLi (JPA parameters only; no native string-built queries found), owner isolation on /me/** (JWT principal only, cross-user = 404), chat/AI-Studio rate limits | Already in place; verified, unchanged |
| Info | Secrets scan of repo (sk-/AIza/ghp_/AKIA/private-key patterns) | No real secrets found; only a fake test key in `AiStudioServiceTest` |

## 5. Tests

New `Phase20ByokAvatarTest` (15 tests): provider routing for
OpenAI/Anthropic/OpenRouter/Custom/Gemini with fake HTTP (URLs, auth
headers, parsing), platform fallback vs not-configured, key encrypted +
masked-only, test-connection honest failure without key leak, write-only
DTO serialization, SSRF blocks (private/metadata/localhost/http/credentials
+ hostname-resolving-to-private), topic guard allow/refuse matrix, chat
off-topic refusal without provider call, avatar upload → bytes table +
absolute URL, validation + data-URL fallback, serving isolation + legacy
fallback, `javascript:` avatarUrl rejection.

Full backend suite: see final report for exact counts
(`mvn -o -Dmaven.repo.local=$HOME/workspace/tools/m2repo test`,
JAVA_HOME=$HOME/workspace/tools/jdk).

## 6. Gaps / follow-ups

- Set `SHILP_API_PUBLIC_BASE_URL` on Render and republish portfolios for
  slim avatar URLs (data-URL fallback works until then).
- `ai_configurations.api_key` is still `VARCHAR(255)` in existing DBs
  (ddl-auto won't widen); encrypted legacy keys longer than ~160 chars
  would overflow on save. Widen manually if a long legacy key is ever used.
  Same for `model_name VARCHAR(100)` — model ids are capped at 100 chars.
- DNS-rebinding TOCTOU residual risk on CUSTOM base URLs (see SSRF section).
- Rate limits are in-memory/single-instance (existing pattern).
- Encryption key derives from `JWT_SECRET`; rotating it makes stored BYOK
  keys undecryptable (users re-enter keys; chat then falls back to platform
  key or honest unavailable). Pre-existing behaviour, unchanged.
- No live provider calls were made (no keys available); wire formats are
  covered by fake-HTTP unit tests only. Verify once with a real key per
  provider after deploy, especially Anthropic/OpenRouter model ids.
- Public avatar is not publish-gated (deliberate, see §3).
