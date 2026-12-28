# Phase 17 — Resume auto-generate (like raviranjan-os) + full QA pass

User: *"now check allthing working, and resume auto generate using data, like raviranjan-os"*

## Legacy resume (what was cloned)

Legacy `frontend/public/index.html` + `main_app.js`
(`openResumeModal` / `renderInteractiveResumeSheet` / `downloadResumePdf`)
and the admin "Interactive Resume Builder & PDF Configuration" block in
`admin_cms.html`:

- Public **Resume** button opens a live resume sheet generated from the
  owner's modules: header (name/headline/email/location/socials),
  Executive Summary, Technical Skills, Work Experience, Featured
  Production Projects, Education, Achievements & Certifications.
- **Download PDF** prints only the sheet, clean page.
- Admin can override header name / headline / executive summary
  (`resumeFullName` / `resumeHeadline` / `resumeSummary` settings);
  blank falls back to profile fullName / headline / bio.
- Optional external resume PDF URL shown alongside.

Legacy invented fallbacks (hardcoded "Core Stack" skills, generic
experience line) are **not** reproduced — empty sections are omitted
and a fully empty resume says so.

## What shipped

- **Dashboard Resume tab** (`/dashboard/resume`, Operating system group):
  sheet auto-generated from the owner's draft data (profile, skills,
  experience, projects, education, achievements, certifications, social
  links via the preview payload), section toggles + up/down order with
  real counts, legacy header-override form, Print / Save PDF, public
  resume link (or honest publish-first note), external PDF link.
- **Public resume** `/u/{username}/resume`: same shared sheet
  (`components/resume-sheet.tsx`) from the **published snapshot only**,
  Download PDF + external PDF + back link, metadata/canonical, sitemap
  entry. Public page header + hero Resume buttons now always open it
  (previously hidden unless an external PDF URL was set).
- **Print CSS** (`globals.css`): A4, sheet isolated, black-on-white.
  (Before this phase there was no print stylesheet — printing would
  have dumped the whole dashboard.)
- **Backend**: `resumeFullName/resumeHeadline/resumeSummary` added to
  the owner site-settings allowlist (summary up to 2000 chars); snapshot
  builder captures them into `PublicPortfolioDto.resume` (null on
  pre-Phase-17 snapshots, old snapshots keep serving). No migration
  needed (settings are key-value rows). Re-publish to push header
  overrides to the public resume.
- Old `/dashboard/resume-studio` now redirects to `/dashboard/resume`.

## QA pass — checked everything, bugs found & fixed

Static audit of every route/tab/button/form vs `lib/api.ts` and backend
controllers, plus targeted code review. Live surface had no dead
`href="#"`/no-op buttons and all API paths/methods match. Real bugs
found and **fixed in this phase**:

| Area | Bug | Fix |
|---|---|---|
| Premium checkout (Razorpay) | Dead end: backend returns `keyId`+`providerOrderId`, page only handled Stripe URL/sandbox — user could not pay | Razorpay Checkout.js wired (order_id / subscription_id), activation still webhook-only |
| Dashboard/Activity counts | Writing/Lab/Research/DSA/Stories always 0 (backend counts DTO lacked them) | Counts added to `MeAccountDto` + `MeContentService` (owner-scoped repository counts) |
| CRUD edit | Editing wiped fields the form doesn't show (PUT full replacement + compact body) | Round-trip loaded entity under form values; cleared fields sent as explicit null |
| Experience "current" | No `current` field → blank end date never showed "Present" | Current-role checkbox (+ Technologies field) |
| Profile form | Clearing headline/bio/location/etc silently kept old value | Cleared fields sent as `""` (fullName still cannot be blanked, by design) |
| Super-admin login | Admin landed on ROLE_USER dashboard where every panel 403s | Login redirects SUPER_ADMIN → `/super-admin` |
| Account tab | Username change left session/sidebar on old username; password-change notice promised sign-out that never happened | Auth context updated; actually logs out after password change |
| Landing Premium CTA | Logged-in user sent to `/signup` | Auth-aware CTA → `/dashboard/billing` |
| Mobile drawer | Hash/query-only nav taps left drawer open over content | Drawer closes on pathname/search/hash change |
| Project Editor | "Add changelo" label bug; delete without confirm | Singular label fixed ("Changelog entry"); delete confirm |
| CRUD empty state | Load error showed error **and** "No X yet" together | Empty state suppressed on error |
| Snapshot normalize | `normalizeThemeOptions` dropped homepageSections (and would drop resume) | Preserved through rebuild |

Verified OK: nav-active exactly-one (Phase 16 test passes), auth flows
(login/signup/forgot/reset/verify/refresh), billing sandbox/Stripe
(server amount, idempotency, honest states), inbox/publish/
notifications/audit wiring, public metadata/OG/JSON-LD/contact
validation, safe-URL filtering, form labels/busy states.

## Known gaps (honest, not fixed here)

- **Analytics undercounts**: public snapshot is ISR-cached (60s) and
  fetched server-side, so view recording sees ≤1 view/min with the
  Vercel server IP and no referer. Needs a client beacon endpoint.
- **Site Settings** theme/accent/siteTitle/siteDescription are saved
  but not consumed by the public page/metadata yet.
- **Homepage Builder** section title/subtitle edits don't render;
  SKILLS/EXPERIENCE blocks aren't in backend default sections, so they
  can't be hidden/reordered; draft preview doesn't refetch after save.
- **Integrations** tab click doesn't sync `?provider=`; stats sync
  still honest 501 (owner-scoped synced tables pending, Phase 13).
- Dormant components (command palette, checkout dialog, workspace
  panels, old resume builder, templates) are imported nowhere and
  contain stale links — delete or fix hrefs before ever mounting them.
  Snapshot-push cannot delete files, so they remain in the repo.
- Minor a11y: Ask AI drawer lacks dialog semantics/Escape; SubTabs
  role=tab without full tab pattern; two ThemeToggle instances can
  desync icons; public nav anchors can point at unrendered sections
  for sparse profiles.
- Resume section toggles/order are per-print preview choices, not
  persisted; public resume always uses legacy default order.
- V18 migration (avatar upload) still pending user confirmation;
  Razorpay/Stripe/Resend/Gemini still untested live (no keys/domain).

## Verification

- Backend: **196/196 tests pass** (3 new: resume settings allowlist +
  summary length, snapshot resume overrides captured, blank overrides
  → null). Offline m2 cache.
- Web: typecheck clean, `next build` passed (41 routes incl.
  `/dashboard/resume`, `/u/[username]/resume`), nav-active test passes.
- Not runtime-tested against live backend; post-deploy checklist:
  Resume tab sheet from test data, print preview isolates sheet,
  publish → `/u/shilptest/resume`, header override save + republish,
  dashboard module counts non-zero, Razorpay test-mode checkout if
  keys configured.
