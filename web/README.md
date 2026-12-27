# Shilp Web (Phase 3)

Next.js (App Router) + TypeScript + Tailwind CSS frontend for Shilp: the
public landing page, auth flows, and the multi-user dashboard with the
Showcase module (profile, projects, experience, education, skills,
achievements, certifications, social links). Public pages at `/u/{username}`
arrive in Phase 4; the UI says so wherever publishing is mentioned.

## Run locally

```bash
cd web
cp .env.example .env.local   # set NEXT_PUBLIC_API_BASE_URL if not localhost:8080
npm install
npm run dev                  # http://localhost:3000
```

The Spring Boot backend must be running (default `http://localhost:8080`)
for login, registration, and dashboard data. The landing page renders
without it.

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

All API types and endpoint paths live in `src/lib/api.ts` — reconcile
backend field names there. Responses are expected in the
`{ success, message, data, timestamp }` envelope.

Auth: the access token is held in memory only; the refresh token is kept in
`localStorage` and rotated on use (see the tradeoff note at the top of
`src/lib/api.ts`). A 401 triggers one refresh-and-retry, then a redirect to
`/login`.

## Deploy (Vercel)

1. Import the repository in Vercel and set **Root Directory** to `web`.
2. Framework preset: **Next.js** (auto-detected). Build command and output
   directory stay at their defaults.
3. Add the environment variable `NEXT_PUBLIC_API_BASE_URL` pointing at the
   deployed backend (HTTPS), for Production (and Preview if desired).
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
