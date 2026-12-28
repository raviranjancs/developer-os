# Phase 22 — homepage, resume labels, navbar, noindex

Verified already present from Phase 21: "View live example" button,
Free AI limit 100/month (matches backend `app.ai.free-monthly-limit`
default 100, `SHILP_AI_FREE_MONTHLY`; comment added to keep in sync),
"Coming soon" on Growth/Customers/Tasks, footer Privacy/Terms/Refund/
Contact placeholder pages (TODO owner, no invented legal text).

Changed:
- Resume sheet + dashboard resume builder use shared `formatCategory`
  (`web/src/lib/category.ts`): Full-Stack / AI / ML / Backend /
  Frontend, same as profile, incl. print.
- Public navbar: "Contact" once (button only; removed duplicate nav
  link; side dots keep contact anchor).
- noindex for test accounts: `web/src/lib/test-accounts.ts`
  (default `shilptest`, extend via `NEXT_PUBLIC_NOINDEX_USERNAMES`
  comma list). Profile + resume metadata `noindex,nofollow`, excluded
  from sitemap. Normal users remain indexable.

Could not do: real product screenshots — headless Chromium in this VM
is blocked by policy ("Hatch WebGL domain policy is required"), no
Playwright. Homepage keeps the labelled preview illustration
(caption now says "illustration, not a screenshot"). Parent can
capture live screenshots and drop into `web/public/screenshots/`
with next/image.

Verification: `npm run typecheck` clean, `npm run build` passed.
No lint script configured. No DB schema/auth changes.
