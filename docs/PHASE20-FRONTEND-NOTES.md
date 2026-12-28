# Phase 20 — Frontend notes (AI BYOK, perf, SEO, security)

Frontend-only changes (`web/**` + this file). No commits made by this agent;
backend was worked on in parallel by another agent and not touched here.

## AI config contract used by the UI

Existing endpoint found in `web/src/lib/api.ts`: `GET/PUT /api/v1/me/ai-config`
(legacy fields `enabled`, `systemPrompt`, `modelName`, `temperature`,
`maxTokens`; BYOK key previously on `PUT/DELETE /api/v1/me/ai/key` +
`GET /api/v1/me/ai/usage`).

The UI now sends/expects the extended contract on the same endpoint:

- `provider`: `GEMINI | OPENAI | ANTHROPIC | OPENROUTER | CUSTOM`
  (unknown/lowercase values from the server are normalised; default `GEMINI`).
- `model`: string. `modelName` is still sent on PUT as a mirror of `model`
  so an older backend keeps the model. Empty model = platform default
  (non-custom providers only).
- `baseUrl`: string, sent only for `CUSTOM` (otherwise `null`). Client
  validation: must be a valid URL, `https://` required (`http://localhost`,
  `127.0.0.1`, `[::1]` allowed for local testing), no embedded credentials.
- `apiKey`: **write-only**. Sent on PUT only when the owner typed a new key;
  omitting it keeps the stored key. Never prefilled, never stored in
  `localStorage`/cookies, cleared from state after a successful save.
- `removeApiKey: true`: sent on PUT when the owner clicked *Remove key*
  (with an Undo before saving; typing a replacement cancels removal).
- Response: `hasApiKey` and/or `keyConfigured` boolean (either accepted),
  optional masked hint `apiKeyMasked`/`maskedApiKey`, optional
  `platformConfigured`. If the config response carries none of these, the UI
  falls back to the legacy `GET /api/v1/me/ai/usage`
  (`byokConfigured`/`byokMasked`/`configured`); a usage failure only hides
  that hint and never blocks the form.
- **Test connection: `POST /api/v1/me/ai-config/test`** — chosen to match the
  existing `/me/ai-config` naming (not `/me/ai-agent/test`). Body:
  `{ provider, model, baseUrl, apiKey? }` with the *unsaved* form values;
  `apiKey` included only when freshly typed, otherwise the stored key is
  tested. Response accepted: `{ ok|success|available, message, provider,
  model, latencyMs }` (HTTP 200 with no boolean = success); HTTP errors show
  the API `message`. Nothing is saved by testing.
- Client limits mirror the backend DTO: model ≤ 100 chars, baseUrl ≤ 500,
  systemPrompt ≤ 4000, temperature 0–2, maxTokens ≥ 1.

Cross-check after implementation (read-only): the parallel backend work
already exposes exactly `POST /me/ai-config/test`, `hasApiKey`,
`keyConfigured`, `apiKeyMasked`/`maskedApiKey`, `platformConfigured`,
write-only `apiKey` and `removeApiKey` — the UI aligns as-is.

Model presets (editable; *Custom model…* free text always available):
Gemini `gemini-2.5-flash/-pro`, `gemini-2.0-flash`; OpenAI `gpt-4o-mini`,
`gpt-4o`, `gpt-4.1-mini`; Anthropic `claude-sonnet-4-5`, `claude-haiku-4-5`,
`claude-3-5-sonnet-latest`; OpenRouter `openai/gpt-4o-mini`,
`anthropic/claude-sonnet-4.5`, `google/gemini-2.5-flash`,
`meta-llama/llama-3.3-70b-instruct`; Custom has no presets. Presets are
suggestions only — provider catalogues change, hence free text.

## Ask AI drawer

- Overflow-proof: drawer `w-[min(100vw,28rem)]`, bubbles `min-w-0` +
  `overflow-wrap:anywhere` (long words/URLs/emails wrap), fenced code blocks
  scroll horizontally inside the bubble, owner name truncates in the header.
- Answers render as React text only (no HTML/markdown injection); http(s)
  URLs are linkified with `rel="noopener noreferrer"`.
- Suggested-question chips (project / skills / experience / education /
  availability / contact) before the first message and as a scrollable row
  after; loading dots, honest unavailable state (`available:false`),
  error state with *Retry question*, Escape to close, input autofocus,
  `maxLength=1000` matching the backend chat DTO.
- Sends the last 6 turns as `history` (`{role, content≤500}`) for follow-ups.

## Performance + overflow audit (top fixes)

- Global guards in `globals.css`: `overflow-x: clip` on html/body,
  `overflow-wrap:anywhere` for text elements inside `.public-shell`,
  `.admin-shell`, `.resume-sheet`; flex/grid children `min-width:0`;
  `img{max-width:100%}`; `pre` scrolls; inputs `min-width:0`.
- Targeted `min-w-0`/`break-words`/`break-all`/`truncate` on public nav
  name, status strip, footer, hero headline/badge, skill & integration
  chips, recruiter brief, shared MetaLine/SocialLinks, `Alert`/`Field`/
  `PageHeading`.
- Lazy loading: Ask AI (public + dashboard rail) and Recruiter Mode are
  `next/dynamic` `ssr:false` via `components/showcase/lazy-public-widgets.tsx`
  with same-size placeholders (no nav layout shift). Below-fold project/
  article images were already `loading="lazy"`; they now also carry
  `width/height` (1280×720) + `decoding="async"`. Hero/dashboard avatars keep
  fixed size + `object-cover`, `decoding="async"`, hero `fetchPriority="high"`.
- Fonts already `display:"swap"` for all four families (verified, unchanged).
- Build sizes after: `/` 113 kB, `/u/[username]` 120 kB first load,
  `/u/[username]/resume` 108 kB, `/dashboard/ai-config` 118 kB.

## SEO

- Landing: canonical `/`, OG/Twitter, absolute title, static WebSite JSON-LD.
- Root layout: OG/Twitter defaults, robots, keywords, `viewport` themeColor.
- `/u/{username}` (already had canonical/OG/Twitter/Person JSON-LD): added
  keywords from skills, authors/creator, robots, OG locale + profile
  username, `knowsAbout` in JSON-LD, username URL-encoding in canonical.
- `/u/{username}/resume`: added OG/Twitter (profile type, avatar image),
  authors, robots, ProfilePage/Person JSON-LD; canonical already present.
- `robots.ts`: disallows `/dashboard`, `/super-admin`, `/api/`,
  forgot/reset/verify flows; sitemap + host set.
- `sitemap.ts`: already included published users + `/resume` URLs with
  hourly revalidate and a failure-safe fetch (backend down ⇒ static routes
  only, 5 s timeout). Hardened: malformed usernames (whitespace/slashes)
  dropped, invalid `updatedAt` dropped, case-insensitive dedupe.
- Gap: no default OG image asset exists in `web/public` (there is no
  `public/` dir), so landing/OG cards are text-only until a branded
  1200×630 image is added and referenced. `NEXT_PUBLIC_SITE_URL` must be set
  in production or canonical/sitemap/robots point at `http://localhost:3000`
  (existing behaviour, verified in local build output).

## Profile picture upload

- `web/src/lib/image-resize.ts`: validates type (JPEG/PNG/WebP), non-empty,
  ≤ 10 MB input, ≥ 64×64; canvas re-encode to max 512×512 (aspect kept,
  EXIF stripped), WebP q0.85 with JPEG fallback, quality step-down to stay
  under the backend's 2 MB limit; never uploads a larger file than picked
  when already small; canvas failure falls back to the original file
  (or a clear error if it exceeds 2 MB).
- UI: preview of the exact prepared file, "Ready: 512×512px, 84 KB (shrunk
  from 3.2 MB)" status, clear inline validation errors, preparing state.
- Upload call shape unchanged: `POST /api/v1/me/profile/avatar`, multipart
  field `file` (filename `avatar.webp`/`avatar.jpg`).

## Security (frontend)

- `dangerouslySetInnerHTML` audit: only (1) the static theme-init script in
  the root layout (no user data), (2) JSON-LD blocks — landing is static;
  public/resume JSON-LD unicode-escapes `<`, `>`, `&` (and U+2028/2029 on
  the public page) so user text cannot break out of `<script>`. Ask-AI
  answers and all user content render as text.
- External links: added missing `rel="noopener noreferrer"` on the dashboard
  resume public link and portfolio "Open public page"; all other
  `target="_blank"` already had it (audited). Guarded the integration
  `saved.profileUrl` href to http(s) only (was rendered raw).
- API key: component state only, password field, show/hide toggle,
  `autoComplete="off"`, cleared after save; nothing key-like in
  `localStorage` (only the pre-existing refresh token + theme, unchanged).
- CSP/security headers in `next.config.mjs` already present (unchanged).

## Verification

- `npm run typecheck` — pass.
- `npm run build` — pass (40/40 pages); inspected generated
  `robots.txt`, `sitemap.xml` (static-only with backend down, as designed)
  and landing `<head>` (title/canonical/OG/Twitter/JSON-LD present).
- Not live-tested against a running backend (parallel work in flight):
  BYOK save/test round-trip, Ask-AI answers, avatar upload. Those need the
  merged backend + a test account.

## Known gaps / follow-ups

- Default OG share image (see SEO gap above).
- `http://` custom base URLs are rejected except localhost — if a provider
  ever needs plain http, that is a deliberate product/security decision.
- Dormant template components (editorial/minimal/etc.) got image sizing but
  no deep overflow pass; the live public design is `oneaios-developer`.
- Dashboard tables rely on existing `.table-wrap` horizontal scroll.
