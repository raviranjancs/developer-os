# VEYRA Phase 1 — Platform Foundation (report)

Inspected: Phase 0 audit, globals.css tokens, 24 files with hard-coded
"Shilp", ApiResponse/ErrorResponse/GlobalExceptionHandler (no
correlation id existed), module surface vs registry.

Implemented (2 small commits, no DB/auth changes):
1. Brand config `web/src/lib/brand.ts` — `NEXT_PUBLIC_BRAND_NAME`
   default `VEYRA`, tagline configurable, `=Shilp` restores old brand.
   User-visible brand strings across landing/auth/dashboard/public/
   business/social now read from config. Remaining hard-coded mentions:
   example placeholder data, dormant workspace panels, template copy.
2. Design tokens: dark bg #0B0F14 / surface #141A20 / raised #1B242C /
   accent #007A74 / highlight #3DDC97 / text #F3F6F8 / muted #9AA7B2;
   balanced light theme, same solid accent; hardcoded #2563EB classes
   replaced. Typography already Lexend/Inter/Open Sans/Roboto Mono.
3. Module registry + feature flags `web/src/lib/modules.ts`
   (live/soon/dormant; non-live never presented as operational).
4. Correlation ID: `X-Request-Id` filter (safe-token honour or UUID),
   echoed header, log MDC `requestId`, `requestId` in error bodies.
5. `docs/SYSTEM_DESIGN.md`: domain boundaries, API conventions,
   observability, approval gates. Brand vars in config.env.example.

Security: correlation id input validated (no log injection), no auth/
tenancy change, no secrets, error bodies unchanged apart from requestId.
API change: additive `X-Request-Id` response header + `requestId`
error field only. Database change: none.

Tests: web typecheck clean, `next build` passed; backend
CorrelationIdFilterTest 2/2 pass (offline m2). Full backend suite not
re-run (only additive filter + error field touched).

Limitations / risks: brand env is build-time (Vercel redeploy to
switch); feature-flag env override works in server components (Next
does not inline dynamic env keys client-side); CI still not running
(owner adds workflow); Flyway baseline still pending approval;
visual check of teal theme needed after deploy (contrast of white on
#007A74 ≈ 4.9:1; highlight text on dark ≈ 9:1).

Deployment: frontend + backend together, no env change required
(defaults apply). Next: Phase 2 Identity + Organizations (DB
approval required) — stop for owner review.
