# Shilp Web (Phases 3–8)

Next.js (App Router) + TypeScript + Tailwind CSS frontend for Shilp: the
public landing page, auth flows, the multi-user dashboard with the Showcase
module (profile, projects, experience, education, skills, achievements,
certifications, social links), and the Phase 4 public portfolio engine —
published pages at `/u/{username}` (server-rendered, SEO/OpenGraph/JSON-LD,
contact form), publish/unpublish controls with draft preview, the owner
Inbox, templates + billing + AI Studio, owner Analytics
(`/dashboard/analytics`, 7/30/90-day views/unique visitors/referrers),
a read-only super-admin overview (`/super-admin`, server-enforced 403
for non-super-admins), and `sitemap.xml` / `robots.txt`.

## Run locally

```bash
cd web
cp .env.example .env.local   # set NEXT_PUBLIC_API_BASE_URL if not localhost:8080
npm install
npm run dev                  # http://localhost:3000
```

The Spring Boot backend must be running (default `http://localhost:8080`)
for login, registration, dashboard data, and public `/u/{username}` pages.
The landing page renders without it, and `npm run build` succeeds with the
backend down (the sitemap falls back to static routes).

## Build & verify

```bash
npm run build       # production build (also type-checks)
npm run typecheck   # tsc --noEmit
npm start           # serve the production build
```

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `NEXT_PUBLIC_API_BASE_URL` | `http://localhost:8080` | Base URL of the Shilp API (no trailing slash) |
| `NEXT_PUBLIC_SITE_URL` | `http://localhost:3000` | Canonical public origin of this app, for canonical URLs, OpenGraph, sitemap, and robots (no trailing slash) |

All API types and endpoint paths live in `src/lib/api.ts` — reconcile
backend field names there. Responses are expected in the
`{ success, message, data, timestamp }` envelope.

Auth: the access token is held in memory only; the refresh token is kept in
`localStorage` and rotated on use (see the tradeoff note at the top of
`src/lib/api.ts`). A 401 triggers one refresh-and-retry, then a redirect to
`/login`.

## Deploy (Docker)

```bash
docker build -t shilp-web \
  --build-arg NEXT_PUBLIC_API_BASE_URL=https://api.example.com \
  --build-arg NEXT_PUBLIC_SITE_URL=https://example.com \
  web/
docker run --rm -p 3000:3000 shilp-web
```

Multi-stage `node:20-alpine` image, runs as the non-root `node` user.
`NEXT_PUBLIC_*` values are inlined at build time (build args, not
runtime env), and the build needs network access for `next/font/google`.
Security headers (CSP, `nosniff`, referrer policy, frame denial) are set
for every route in `next.config.mjs`; the CSP `connect-src` allowlist
follows `NEXT_PUBLIC_API_BASE_URL`.

## Deploy (Vercel)

1. Import the repository in Vercel and set **Root Directory** to `web`.
2. Framework preset: **Next.js** (auto-detected). Build command and output
   directory stay at their defaults.
3. Add the environment variables `NEXT_PUBLIC_API_BASE_URL` (deployed
   backend, HTTPS) and `NEXT_PUBLIC_SITE_URL` (this app's public origin),
   for Production (and Preview if desired).
4. Ensure the backend's CORS configuration allows the Vercel origin
   (`https://<project>.vercel.app` and any custom domain).
5. Deploy. No other configuration is required; fonts are fetched at build
   time via `next/font/google`.

## Design notes

- Premium editorial: deep ink on warm off-white, one burnt-orange accent,
  Instrument Serif display headings, Inter UI text, JetBrains Mono metadata.
- Light/dark via Tailwind `class` strategy with a toggle (persisted in
  `localStorage`, respects `prefers-color-scheme` initially); semantic
  color tokens are CSS variables in `src/app/globals.css`.
- Lucide icons only; visible focus rings; `prefers-reduced-motion` honored.
