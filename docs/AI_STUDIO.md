# AI Studio (Phase 7)

Owner-scoped AI writing help over the user's own portfolio content.
All endpoints require a platform-user JWT (`/api/v1/me/**`, ROLE_USER);
the owner id always comes from the token, never from the request.
The legacy public AI assistant (`PublicAiController`, `AiAssistantService`)
is untouched and separate.

## Endpoints

Base: `/api/v1/me/ai`. Responses use the standard `ApiResponse` envelope;
errors use `ErrorResponse` with a stable `code`.

| Method | Path | Body | Returns |
| --- | --- | --- | --- |
| GET | `/usage` | — | `{configured, provider, byokConfigured, byokMasked, plan, usedToday, limitToday, usedThisMonth, limitThisMonth, features}` |
| PUT | `/key` | `{apiKey}` | usage object (key stored encrypted, returned only masked) |
| DELETE | `/key` | — | usage object |
| POST | `/{feature}` | `{projectId?, tone?, instructions?}` | `{feature, suggestions:[{title,text}], model, provider, usage:{usedToday,limitToday,usedThisMonth,limitThisMonth,byok}, review?, configured}` |
| POST | `/apply` | `{field: "bio"\|"headline", value}` | updated profile DTO |

Features: `bio-writer` (3 suggestions), `headline-generator` (5),
`project-description` (2; `projectId` required, must be owned — another
user's project is a 404), `skill-suggestions` (8), `portfolio-review`
(3 + deterministic `review`), `seo-suggestions` (5).

Errors: `503 AI_NOT_CONFIGURED` (no platform key and no BYOK key),
`429 AI_LIMIT_REACHED` (quota or per-minute rate limit, checked before
any provider call), `502 AI_PROVIDER_ERROR` (provider failure; no key
or provider body is ever leaked), `400` for unknown feature / invalid
input / non-allowlisted apply field.

## Generation never writes

`POST /{feature}` only reads the owner's profile/skills/experience/
education/projects and returns suggestions. The only write path is
`POST /apply`, allowlisted to profile `bio` (≤5000 chars) and
`headline` (≤250 chars), and audited (`AI_APPLY`, lengths only — audit
rows never duplicate content). Key set/delete are audited as
`AI_KEY_SET` / `AI_KEY_DELETED` (no key material).

## Provider and keys

- Provider: Google Gemini REST (`generateContent`) via `java.net.http`,
  key in the `x-goog-api-key` header. Model from `GEMINI_MODEL`
  (default `gemini-2.5-flash`).
- Platform key: `GEMINI_API_KEY` (shared with the legacy assistant
  config, `app.integrations.ai.gemini-api-key`). Unset ⇒ generation is
  `503 AI_NOT_CONFIGURED` unless the user brings their own key.
- BYOK: one key per user in `user_ai_keys`, AES-GCM encrypted with the
  existing `CredentialEncryptionService` (same master secret as
  integration credentials — rotating `JWT_SECRET` makes stored BYOK
  keys undecryptable; users re-enter them). API returns only
  `byokMasked` (`••••` + last 4). BYOK generations are **not** counted
  against platform quotas, but are logged (`byok=true`) and rate
  limited like everything else.

## Quotas

Successful platform-key generations count against UTC calendar
day/month limits; `pro` = a subscription that currently grants access
(Phase 6). Defaults, all env-tunable:

| Env | Default |
| --- | --- |
| `SHILP_AI_FREE_DAILY` | 10 |
| `SHILP_AI_FREE_MONTHLY` | 100 |
| `SHILP_AI_PRO_DAILY` | 100 |
| `SHILP_AI_PRO_MONTHLY` | 1000 |
| `SHILP_AI_RATE_PER_MINUTE` | 10 |

## Portfolio review

Deterministic in code (weights sum to 100): headline ≥10 chars (15),
bio ≥100 chars (20), avatar (5), location (5), ≥1 project (15),
≥1 project with a 100+ char description (10), ≥5 skills (15),
≥1 experience (5), ≥1 education (5), published (5). The AI adds
narrative suggestions on top; when AI is unconfigured the endpoint
still returns 200 with the review, `suggestions: []` and
`configured: false` (and does not consume quota).

## Privacy / prompt safety

- `ai_usage_logs` stores feature, provider, model, approximate tokens,
  `byok`, status and timestamp — **no prompt or response content**.
- User content is delimited in `<user_data>` tags and the system prompt
  instructs the model to treat it as data, never instructions. Output
  is parsed defensively (fenced/bare JSON or plain-text fallback),
  control characters stripped, titles/text length-capped per feature.
- Context is built only from the requesting owner's rows.

## Schema

`V14__ai_studio.sql` (`user_ai_keys`, `ai_usage_logs`), idempotent.
Flyway is still disabled; Hibernate `ddl-auto=update` creates the
tables in dev, apply the file manually against existing databases
(see the migration header).
