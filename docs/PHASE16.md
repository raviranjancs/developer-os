# Phase 16 — Active-state fix + Tailwind professional UI

User: "github select karne par 4-5 chije select ho ja raha hai ise thik karo,
ui html css se bana lag raha hai ise thik karo tailwind css use karo"

## Bug root cause (fixed)
`dashboard/layout.tsx` `isActive()` stripped `?query`/`#hash` from nav hrefs
and prefix-matched the pathname. Every item sharing a route lit up together:
GitHub Sync also highlighted GeeksforGeeks, LeetCode Sync and Integration Hub
(4 items); Profile & Bio also highlighted Projects and Project Editor (3).

Fix: `web/src/lib/nav-active.ts` — query-aware (`?provider=GITHUB` matches
only GitHub), hash-aware (`#projects` matches only Projects), most-specific
match wins, so exactly ONE sidebar item is active everywhere. Breadcrumb uses
the same winner. Right-rail Settings/Account/Premium now show active state too.
Regression test: `node web/src/lib/nav-active.test.mjs` (all cases pass).

## Tailwind CSS
Tailwind v3 was already installed/configured (PostCSS + content globs) and
utilities were used, but the design tokens were weak, so it looked like plain
HTML/CSS. Phase 16 makes it a proper Tailwind design system:
- `tailwind.config.ts`: admin palette tokens (`admin-canvas/panel/card/line/
  brand/...`), larger radii, card/raised/glow/inset shadows, fade-up animation.
- `globals.css` component layer rebuilt with `@apply`: `.card`, `.input`
  (focus ring), `.btn-primary/ghost/danger` (hover lift + shadow), `.label`,
  `.badge`, new `.stat-card`, `.table-wrap`, `.data-table`.
- Dashboard shell: larger nav text, mono group labels, active indicator bar +
  glow, hover slide, token surfaces, blurred sticky header, fade-up content.
- Landing: bigger hero type, card pricing with Premium ring. Public page:
  token surfaces, blurred header shadow, fade-up. Dashboard stat cards lift
  on hover. Arbitrary hex classes replaced with Tailwind tokens in shell/home/
  public header.

Same clone layout, colors and functionality — no route/feature changes.

## Verification
- `node web/src/lib/nav-active.test.mjs` — pass.
- `npm run typecheck` — clean. `npm run build` — pass (39 routes).
- Backend untouched.

## Honest gaps
- Some inner module pages still use older utility combinations; they inherit
  the upgraded card/input/button/table components but were not individually
  redesigned. Dormant template components keep their own styles.
- Live visual check after deploy still recommended (desktop + mobile).
