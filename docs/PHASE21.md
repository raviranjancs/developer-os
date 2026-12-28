# Phase 21 — Trust, layout and polish

No DB schema or auth changes. No invented data, limits or legal text.
One commit per group; `npm run typecheck` + `npm run build` after each
group (all passed). There is no lint script configured in web/package.json.
Responsive check was a code audit (breakpoints below), not a live browser
check — verify visually after deploy at mobile (~390px) and desktop widths.

## Group 1 — Trust and data
- Removed "Neon DB Verified", "Verified Milestones", "Offer Letters &
  Completion Certificates Verified" and the verified subtitle (nothing in
  code verifies those documents; links remain, plainly labelled).
  Email "Verified" stays — it reflects the real emailVerified flag.
- AnimatedCounter now server-renders the real snapshot count (was 0 in
  SSR HTML, animating up after hydration), so public Activity counts in
  HTML match the dashboard counts from the same content.
- "LeetCode + GeeksforGeeks" label in DSA section only when a LeetCode/GFG
  platform is actually connected (integrations in snapshot).

## Group 2 — Public profile layout
- max-w-7xl consistently (navbar, status strip, main, footer).
- Subtle grid + accent glow background via line/accent tokens (both themes).
- Side section dots only ≥1600px wide.
- Less space above hero (main top padding + hero margin reduced).
- Duplicate bio removed (Identity panel: name/@username/location);
  repeated "Available" removed (status strip + terminal strip; the
  Availability panel remains the single source).
- Category "FULL_STACK" renders "Full-Stack" (AI / ML, title-cased others).
- Skill percentages removed.
- Simple headings: Core Skills, Projects, Activity, DSA, Research, Lab,
  Writing, Open Source (no Telemetry/Matrix).
- Empty sections hidden: projects/activity/experience sub-panels and
  module sections (reverses Phase 18 always-render empty states per spec).

## Group 3 — Resume
- Full profile URL on the sheet (NEXT_PUBLIC_SITE_URL + /u/username).
- Opt-in "Show my email on the resume" toggle in dashboard Resume tab,
  stored as existing site-setting `resumeShowEmail` (default false, no
  schema change). Snapshot Resume.email is captured only when true;
  sheet shows email only from that field. Re-publish to apply.
- Backend tests added (email absent by default / captured on opt-in) but
  NOT run: Maven cannot resolve spring-boot-starter-parent in this VM
  (proxy rejects Maven Central and the Google mirror; local m2 cache lacks
  the parent POM). Run `mvn test` where Maven Central is reachable.

## Group 4 — Dashboard
- "Platform Executive Telemetry" → "Overview"; "Skills Matrix" → "Skills".
- One theme toggle visible at a time (header copy hidden on lg, where the
  right rail carries it).
- ADMIN badge → "Admin panel"; role USER → "Portfolio owner",
  SUPER_ADMIN → "Super admin".
- Singular/plural: "1 achievement · 1 certification".
- Profile Completion: missing-items chips with links, mirroring the exact
  backend completion weights (name/headline/bio/avatar/location/focus/
  resume link/project/skills/experience).

## Group 5 — Homepage
- "View live example" button → /u/shilptest.
- Product preview: stylised browser-frame panel of the real public-page
  sections, captioned as a preview with a live-example link. NOT a real
  screenshot — no screenshot asset exists in the repo and none was faked;
  replace with a captured screenshot when available.
- Free plan AI limit stated as 100/month — the real default from code
  (`app.ai.free-monthly-limit:100` in AiStudioService; Premium 1,000/month
  from `app.ai.pro-monthly-limit:1000`). If env overrides these in prod,
  update the copy to match.
- Growth/Customers/Tasks marked "Coming soon" (homepage + billing tab).
- Footer Privacy/Terms/Refund/Contact → placeholder pages marked
  "TODO (owner): write this page" — no legal text invented.

## Could not do / verify
- Backend test run (Maven proxy, above).
- Live mobile/desktop visual check (no browser in this agent) — code-level
  responsive audit only: preview/pricing grids collapse to 1 column,
  section dots ≥1600px only, footer wraps, hero text wraps.
- Real product screenshots (see Group 5).
