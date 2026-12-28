# Phase 19 — Dark/Light mode + animations

User: example data fill karke public UI dekhna hai, "dark and light mode
add kar do animation bhi".

## Dark + Light mode
- Public `/u/{username}` and `/u/{username}/resume` headers now have a
  theme toggle (sun/moon). Previously both were forced dark
  (`className="dark …"` + hardcoded slate/hex colours).
- First visit respects the system preference; the choice persists in
  `localStorage` (`shilp_theme`) and is applied pre-paint by the existing
  `themeInitScript`, so there is no flash of the wrong theme. If the OS
  theme changes and the visitor never chose manually, the page follows.
- Multiple toggles on one page stay in sync (MutationObserver).
- Smooth cross-fade: `ThemeToggle` adds `theme-animating` for ~400ms so
  background/border/text colours transition without breaking hover
  transform transitions.
- Implementation: hardcoded slate/indigo/emerald/hex classes in the
  public panel, module sections, project filter, recruiter brief,
  Ask AI drawer, resume actions and dashboard shell were migrated to
  semantic tokens (`bg`, `surface`, `raised`, `ink`, `muted`, `faint`,
  `line`, `accent`, `success`). `.public-shell` / `.admin-shell` define
  the tokens per mode: light = white/slate surfaces, slate-900 text,
  indigo-600 accent; dark = legacy clone palette (#0a0a12 canvas,
  #141421 cards, indigo accent).
- Dashboard toggle fixed: `.admin-shell` previously forced dark tokens
  whatever the theme, so the dashboard toggle changed nothing. It now
  respects the theme everywhere (shell, sidebar, cards, inputs, module
  pages); `admin-*` Tailwind colours are CSS-variable driven.
- The resume sheet itself stays a white paper sheet in both modes
  (print A4 unchanged).

## Animations (no library; CSS/Tailwind + IntersectionObserver)
- `components/showcase/motion.tsx`: `Reveal` (fade-up on scroll into
  view, staggered delay support) and `AnimatedCounter` (ease-out count-up
  for Developer Activity stats, fires once when visible).
- Hero + terminal strip entrance, identity bento stagger, section
  fade-up on scroll, project filter grid re-animates on tab change,
  card hover lift (panels, project cards, module cards), recruiter
  brief scale-in, Ask AI drawer slide-in from the right.
- `prefers-reduced-motion` respected: reveal/counter jump to the final
  state and global CSS collapses animation/transition durations.

## Filled-data premium polish
- Experience/internship entries get a timeline dot + line; panels and
  module cards get rounded-2xl, shadow, hover lift and accent border;
  activity stat cells hover; chips hover; amber "Featured"/award icons
  use a light-mode-readable shade.

## Verification
- `npm run typecheck` clean; `npm run build` passed (41 routes,
  `/u/[username]` + `/u/[username]/resume` included).
- Not runtime-tested against the live backend; parent fills example
  data on the test account and visually verifies both modes.
