# VEYRA LaTeX editor

Phase 8 creator tool: per-user LaTeX documents with template-based
creation, autosave, and PDF compilation. Compilation is **Coming
Soon** until the isolated compile service (below) is deployed and
`LATEX_COMPILE_URL` is configured on the backend — the UI says so
honestly and never fabricates a PDF.

## Status / scope

- Frontend: `/dashboard/latex` (nav: Create → LaTeX Editor, plus the
  Create menu and ⌘K palette). Document list + search, create blank
  or from a server template, monospace editor with line numbers /
  cursor position / Tab indent, title editing, debounced autosave
  (~1.2 s) with Saving / Saved / Unsaved / Save-failed status and
  retry, delete with inline confirmation, `.tex` download, compile
  button, PDF preview (blob URL in an iframe; CSP `frame-src` allows
  `blob:` for this), PDF download/open, and a collapsible compiler
  log panel with copy.
- Backend (parallel work): owner-scoped CRUD + templates + compile
  endpoint per the contract below. Documents are account-level, not
  per-portfolio content: the web client deliberately does **not**
  send `X-Portfolio-Id` for `latex-documents`
  (`web/src/lib/active-portfolio.ts`).
- Out of scope for now: multi-file projects, bibliography/image
  uploads, sharing/public links, collaborative editing, premium
  gating (no limit decision has been made — do not invent one).

## API contract

All endpoints are authenticated and owner-scoped. Another user's
document id must answer **404** (not 403), so existence is not
leaked. Responses use the standard envelope.

| Method | Path | Body / response |
|---|---|---|
| GET | `/api/v1/me/latex-documents` | `[{ id, title, template, content, createdAt, updatedAt }]` |
| POST | `/api/v1/me/latex-documents` | `{ title, template, content }` → created document. `template` is a template id, or `null` for a blank document |
| GET | `/api/v1/me/latex-documents/{id}` | document |
| PUT | `/api/v1/me/latex-documents/{id}` | `{ title, template, content }` (full replacement) → document |
| DELETE | `/api/v1/me/latex-documents/{id}` | — |
| GET | `/api/v1/me/latex-documents/templates` | `[{ id, name, description, content }]` |
| POST | `/api/v1/me/latex-documents/{id}/compile` | `{ status, configured, message, pdfBase64, log }` |

Compile semantics:

- Compiles the **saved** document (the editor flushes autosave
  first and refuses to compile if saving failed, so what compiles
  is what is on screen).
- When no compile service is configured, compile still answers
  HTTP 200 with `configured: false`, `pdfBase64: null`, and a
  human-readable `message`. The UI renders this as Coming Soon,
  not as an error.
- On success: `configured: true`, `pdfBase64` = base64 PDF bytes,
  `log` = compiler log (truncated server-side). On a LaTeX error:
  `configured: true`, `pdfBase64: null`, `message` + `log` explain
  the failure. `status` is a free-form server value
  (e.g. `SUCCESS` / `FAILED` / `NOT_CONFIGURED`) shown as a chip.
- The backend must validate before storing/compiling: title
  required (the client caps it at 200 chars), content size cap
  (suggested ≤ 512 KB of source), template id must exist when
  non-null. Per-user document-count and compile-rate limits belong
  server-side; exact numbers are a product decision, not assumed
  here.

## Why compilation must be isolated

LaTeX source is untrusted code. Even without obvious malice it can:

- run shell commands via `\write18{...}` when shell-escape is on
  (some packages, e.g. `minted`, require it — they stay unsupported);
- read arbitrary files with `\input{/etc/passwd}` or
  `\openin`, and write files with `\openout`, if TeX's paranoid
  file-access modes are off;
- reach the network (SSRF / exfiltration) via shell tools or
  LuaTeX's `os`/`socket` libraries;
- exhaust CPU/memory/disk with macro loops
  (`\def\a{\a}\a`), huge page counts, or decompression-style
  expansion, and hang forever waiting for input on error.

Therefore the API process must **never** run a TeX engine itself —
not on the app host, not as a subprocess with app credentials or
database/network access. Compilation happens only in a separate,
disposable, least-privilege service.

## Compile service contract (`LATEX_COMPILE_URL`)

Configuration (backend environment):

| Variable | Meaning |
|---|---|
| `LATEX_COMPILE_URL` | Base URL of the isolated compile service. Unset/blank = compilation not configured → `configured: false` (Coming Soon). This is the only agreed switch; everything below is the contract it must satisfy. |
| `LATEX_COMPILE_TOKEN` | Proposed: shared secret the backend sends as `Authorization: Bearer …`; the service rejects unauthenticated calls. Never exposed to the browser. |
| `LATEX_COMPILE_TIMEOUT_MS` | Proposed: backend-side HTTP timeout, slightly above the service's own job limit (e.g. service 20 s, backend 25 s). |

Proposed service interface (backend → service, server-to-server
only; the browser never calls it directly):

```http
POST {LATEX_COMPILE_URL}/compile
Authorization: Bearer {LATEX_COMPILE_TOKEN}
Content-Type: application/json

{ "source": "<full .tex source>", "engine": "pdflatex" }
```

```json
{
  "status": "SUCCESS | FAILED",
  "pdfBase64": "<base64 PDF or null>",
  "log": "<truncated compiler log>",
  "message": "<short human-readable summary or null>"
}
```

The backend maps this onto the compile response above, adding
`configured: true`. A service timeout/unreachable error maps to
`configured: true`, `pdfBase64: null`, and an honest
"compilation failed / try again" message — never a fake PDF and
never a raw stack trace or internal URL in `message`/`log`.

### Sandbox requirements for the service

Each compile job runs in a fresh, disposable sandbox (container or
micro-VM) with:

- **No shell-escape**: engine invoked with `-no-shell-escape`
  (and `-interaction=nonstopmode -halt-on-error` so it never waits
  for input). `\write18` must be inert.
- **Paranoid file access**: `openin_any=p`, `openout_any=p`;
  the only readable inputs are the job's own source and the
  preinstalled TeX tree; the only writable path is a per-job
  tmpfs work directory, deleted after the job.
- **No network**: egress disabled entirely (no DNS, no HTTP);
  `\includegraphics{http://…}` and package downloads must fail.
  Packages come only from the pinned TeX image (allowlist by
  construction — whatever the image ships).
- **Engine restriction**: `pdflatex` only initially. LuaTeX is
  excluded until its Lua `os`/`io` surface is proven locked down
  (`--safer` etc.); XeLaTeX only if font access is equally
  contained.
- **Least privilege**: non-root user, read-only root filesystem,
  all Linux capabilities dropped, seccomp/AppArmor profile where
  available, no mounted secrets, no cloud metadata access.
- **Hard resource limits**: wall-clock timeout (suggested 20 s),
  CPU and memory caps (suggested 1 CPU / 512 MB), PID limit,
  work-dir disk quota, source-size cap enforced before the job
  starts, output PDF size cap (suggested ≤ 10 MB) and page-count
  cap; at most 2–3 engine passes (for TOC/references), each
  inside the same budget. Bibliography tools (bibtex/biber), if
  ever enabled, run inside the same sandbox and limits.
- **Output hygiene**: verify the result starts with `%PDF-`
  before returning it; truncate the log (suggested ≤ 64 KB) and
  scrub absolute host paths from it; return nothing else from the
  work directory (no `.aux`/`.log` files, no directory listing).
- **Abuse controls**: the backend rate-limits compiles per user
  and caps concurrent jobs; the service itself accepts requests
  only from the backend (token above + private networking where
  possible) and queues/rejects beyond its concurrency cap instead
  of spawning unbounded sandboxes.

## Frontend notes

- Client functions live in `web/src/lib/api.ts` (`latexApi`,
  `LatexDocument`, `LatexTemplate`, `LatexCompileResult`) following
  the existing typed-API-object pattern; the editor is
  `web/src/components/latex-studio.tsx`, page
  `web/src/app/dashboard/latex/page.tsx`.
- Autosave is debounced and race-safe: typing during an in-flight
  save keeps the document dirty and re-saves; switching documents,
  creating, or compiling flushes first; a failed save blocks
  compile (with a clear message) rather than compiling a stale
  copy. Leaving the tab with unsaved changes warns.
- PDF preview decodes `pdfBase64` into a `Blob` and iframes its
  object URL (revoked on replace/unmount); `web/next.config.mjs`
  CSP `frame-src` includes `blob:` for exactly this. A data-URI
  fallback exists if blob decoding fails.
- Empty/error states are honest: no templates, no documents, load
  failures (with retry), and `configured: false` Coming Soon are
  all rendered as themselves — nothing is mocked client-side.

## Rollout checklist

1. Backend CRUD + templates live; compile returns
   `configured: false` (editor fully usable, PDF Coming Soon).
2. Build the compile service to the sandbox contract above;
   test with hostile fixtures (`\write18`, `\input{/etc/passwd}`,
   macro loop, network fetch attempt) — all must fail safely.
3. Set `LATEX_COMPILE_URL` (+ token/timeout) on the backend;
   verify a template document compiles, a broken document returns
   a useful log, and the preview/download work in production CSP.
4. Decide product limits (documents per user, compiles per
   day, premium gating) before marketing compilation as a feature.
