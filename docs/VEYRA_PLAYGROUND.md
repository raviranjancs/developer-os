# Code Playground (Phase 9B)

Multi-language editor with save/share. Running code is delegated to an
isolated external sandbox; **code never executes in the main Spring Boot
app**. Until the sandbox is configured, Run honestly answers Coming Soon
and no output is fabricated.

## Backend

- `code_playgrounds` table, migration **V31** idempotent (Flyway disabled,
  `ddl-auto` creates the table; apply manually after Neon backup).
  Check constraints: code ≤ 100,000 chars, stdin ≤ 10,000 chars,
  visibility PUBLIC/PRIVATE, language allowlist.
- Owner CRUD `/api/v1/me/playgrounds` (cross-user/deleted = 404, soft
  delete, max 100 playgrounds/user), `GET /languages` (8 languages with
  starter code: Java, Python, JavaScript, TypeScript, Rust, Go, C++, C).
- PRIVATE by default. PUBLIC resolves via unguessable 16-char slug at
  `GET /api/v1/public/playgrounds/{slug}` + web `/play/{slug}` (SSR,
  noindex/unlisted, code rendered as text). Private/missing/deleted are
  indistinguishable 404s. Visitors cannot run code.
- `POST /api/v1/me/playgrounds/{id}/run` runs the **saved** playground
  (the editor saves/flushes first).

## Run contract (sandbox service)

- Env: `SANDBOX_RUN_URL` (base URL), optional `SANDBOX_RUN_TOKEN` bearer.
  Unset → HTTP 200 `{status:"COMING_SOON", configured:false, ...}`.
- When set, backend POSTs `{SANDBOX_RUN_URL}/run` (https only, except
  localhost) with JSON:
  `{language, code, stdin, timeoutSeconds:5, memoryMb:256, network:false}`
  and a 10s client timeout. Response cap 1 MB; stdout/stderr truncated
  to 20,000 chars each.
- Expected sandbox response JSON:
  `{status?, stdout?, stderr?, exitCode?, durationMs?, message?}`.
  Backend maps to `SUCCESS` / `FAILED` (non-zero exit) / `TIMEOUT`.
- Rate limit: 20 runs/hour/user (in-memory safety cap, only counted when
  the sandbox is configured).
- The sandbox itself must enforce isolation (container/VM per run, no
  network, CPU/memory/time limits, read-only filesystem). That service is
  deployed separately — same pattern as the LaTeX compile service
  (`docs/VEYRA_LATEX.md`).

## Frontend

- `/dashboard/playground`: playground list + search, create from language
  starter, editor (Tab indent, Ctrl/Cmd+S save, Ctrl/Cmd+Enter run,
  dirty indicator), stdin input, visibility toggle, copy code, copy share
  link (public + saved only), delete confirm, output panel (honest
  Coming Soon state when `configured:false`).
- Nav: Developer group "Code Playground", Create menu, Cmd+K entry.
  Account-level: excluded from `X-Portfolio-Id`.
- Public `/play/[slug]` share page (see above).

## Verification

- Backend tests: `CodePlaygroundServiceTest` (private default + slug +
  coming-soon run, cross-user 404 incl. run, public-slug-only, invalid
  language/visibility/oversize rejection, language starters).
- Web typecheck, unit tests, `next build`.

## Caveats / next

- V31 manual after Neon backup (Flyway still disabled).
- Real execution needs the separately deployed isolated sandbox +
  `SANDBOX_RUN_URL` on Render. No env change needed for editor/share.
- No fork/remix of shared playgrounds yet; no collaborative editing.
