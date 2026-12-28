# Phase 18 — oneaios.vercel.app parity (public page)

User direction: audit https://oneaios.vercel.app/ and keep **all** its
functionality on the Shilp public page `/u/{username}` — Recruiter Mode,
Experience, Internships, Experience & Credentials, and every section
with its exact heading/eyebrow, rendering even when empty with honest,
visitor-appropriate empty states (never stuck "Loading...", never
"add in Admin CMS" instructions to visitors).

Sources audited: the live oneaios page text (fetched 2026-12-28) and the
legacy source in this repo (`frontend/public/index.html`,
`frontend/public/main_app.js`), which is the same public panel.

## Parity table

| oneaios functionality | Before Phase 18 | Phase 18 |
|---|---|---|
| Sticky nav (Projects/Activity/Experience/Coding/Research/Contact), status strip | Present | Present (unchanged) |
| **Recruiter Mode** toggle + "RECRUITER 1-MINUTE BRIEF" (name/headline, Get in Touch, Download Resume, Core Focus, Primary Technologies, Education & Availability), `#recruiter` hash | **Missing** | Restored: header Recruiter button (all viewports), `#recruiter` opens brief from published snapshot only — real bio/skills/education/availability/top projects/roles/counts, honest empties, no hardcoded degree |
| Hero (headline, View Projects/Contact/Resume/socials), `$ whoami` strip | Present | Present |
| 01 Identity / 02 Core Tech Matrix / 03 Availability bento | Present | Present |
| **Featured Projects** / PRODUCTION BUILDS / "Production systems with architecture & milestone telemetry." + category filter tabs All, AI / ML, Backend, Full-Stack | Section omitted when empty; no filters | Always renders; working category filters by real project category; empty: "No Projects Published Yet" |
| **Developer Activity** / "Activity synchronized from connected platforms" / "Live coding & repository metrics." | Omitted when all counts 0; no connected profiles | Always renders real snapshot counts (incl. 0) + connected-profile chips when integrations exist; honest "No connected platforms yet" otherwise. No fake GitHub/LeetCode telemetry — per-user sync is still not owner-scoped (Phase 13 gap), so no invented numbers |
| Skills | Present when data exists | Present when data exists (core tech also in bento) |
| **Internships, Experience & Credentials** / NEON DB VERIFIED, distinct panels: Internships & Industrial Training ("Offer Letters & Completion Certificates Verified"), Work Experience & Roles ("Career Timeline"), Education & Academic Degrees ("Academic Record"), Achievements & Honors ("Verified Milestones"), Certifications & Credentials ("Accreditations") | One flat list mixing all roles/education/achievements/certs; whole section omitted when empty; offer/certificate links dropped from snapshot | Distinct always-rendered panels with exact headings/eyebrows; internships (employment type Internship/Industrial Training or Intern role) split from work roles; snapshot now carries `offerLetterUrl`/`certificateUrl` and renders verified links; empty states: "No internships recorded yet." / "No work experience entries yet." / "No education entries yet." / "No achievements yet." / "No certifications yet." |
| Contribution Stories / WHY I CONTRIBUTED / "Key engineering takeaways from open-source work." | Omitted when empty | Always renders; empty: "No open-source contribution stories yet." |
| **Coding Journey & DSA Notes** / ALGORITHMIC MASTERY / "Algorithmic patterns & complexity notes." / "LeetCode + GeeksforGeeks Telemetry" / "Featured Algorithmic Case Notes" | Omitted when empty; no telemetry/featured labels | Always renders with exact labels; empty: "No DSA problem notes saved yet." |
| **Research Hub** / INVESTIGATIONS & PAPERS / "Systems architecture & AI pipeline notes." | Omitted when empty | Always renders; empty: "No research publications yet." |
| **Engineering Lab** / EXPERIMENTAL BUILDS / "Rapid prototypes & technical experiments." | Omitted when empty | Always renders; empty: "No engineering lab experiments yet." |
| **Engineering Notes & Writing** / TECHNICAL ESSAYS / "Concise essays on backend & system design." | Omitted when empty | Always renders; empty: "No engineering articles yet." |
| Connected Profiles | Present when integrations exist | Present when integrations exist (also summarized in Developer Activity) |
| **Let's Connect** / "Send a message and I will get back to you." + contact form | Heading present, different sub-copy | Exact heading + copy; form unchanged (owner inbox) |
| Ask AI drawer | Present | Present |
| Resume (auto-generated sheet + PDF) | Present (Phase 17) | Present; also linked from Recruiter brief |
| Command palette ⌘K, theme switch, project detail modal (legacy) | Not in Shilp public panel | Not restored — dashboard has ⌘K; public panel stays clone sections above (not requested) |

Homepage Builder order/visibility (Phase 13) still applies: a section
the owner explicitly hides stays hidden; otherwise every legacy section
renders, empty or not.

## Dashboard support

Internships & Career form now edits everything the public panels need:
employment type incl. **Industrial Training**, responsibilities,
achievements, **offer letter URL** and **completion certificate URL**
(owner-scoped `/me/experiences`, fields already existed in entity/DTO —
only the form and the public snapshot were missing them). No DB
migration: columns already exist; older snapshots simply lack the two
new JSON fields (null) until the owner re-publishes.

## Verification

- Backend: **197/197 tests pass** (offline m2 cache), incl. new
  `PortfolioSnapshotPhase18ExperienceTest`.
- Web: typecheck clean, `next build` passed (41 routes).
- Not runtime-tested against the live backend; post-deploy check:
  open `/u/shilptest`, confirm every section renders (empty states where
  no data), Recruiter button opens the brief, project filter tabs work,
  add an Internship entry with offer/certificate URLs in the dashboard,
  re-publish, confirm it lands in the Internships panel with links.
