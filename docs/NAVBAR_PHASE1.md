# Navbar Phase 1 — hamburger + More menu

Public page navbar extracted to
`web/src/components/showcase/public-navbar.tsx` (client component);
`public-portfolio-page.tsx` stays a server component and passes
name/username/nav/search items plus the status strip as a node.

## Behaviour

- **Desktop (lg+, 1024px):** brand, section links (Projects, Activity,
  Experience, Coding, Research), Resume, Ask AI and Contact stay
  visible. Recruiter mode, Search (⌘K) and the theme toggle move into
  a **More** dropdown (`aria-haspopup="menu"`, `aria-expanded`,
  ArrowUp/ArrowDown navigation, Escape closes and returns focus to
  the More button, outside click closes).
- **Below lg:** brand + hamburger (`aria-expanded`, `aria-controls`,
  Open/Close menu label). The panel contains every section link plus
  Resume, Recruiter mode, Search, Ask AI, theme toggle and Contact.
  It is height-capped (`100dvh - 4rem`) and scrolls on short screens.
- Exactly **one Contact** is visible at any width (desktop button or
  mobile panel button; the other is `display:none` / unmounted).
- Crossing the lg breakpoint closes the menu that no longer applies.
- Opening Search or Ask AI (including via Cmd/Ctrl+K) closes menus.

## Why controlled drawer/dialog

The Ask-AI drawer and Cmd+K search dialog are mounted **once** in the
navbar in controlled mode (`open` / `onOpenChange` / `hideTrigger`
props added to `ask-ai.tsx` and `public-search.tsx`, defaults keep
existing dashboard-rail usage unchanged). Menu entries are plain
trigger buttons, so closing a menu never unmounts the drawer/dialog
or loses Ask-AI chat state. The lazy Ask-AI chunk placeholder is kept
hidden until first open so the bar does not shift.

`ThemeToggle` gained optional `withLabel` / `menuItem` props for the
labelled row style inside menus; default icon-button rendering is
unchanged everywhere else.

## Width audit (320–1920px, code-level)

- 320px: icon (28) + truncated name (max 160) + hamburger (40) +
  padding (48) + gaps fits with room; name truncates, never wraps.
- 1024px (lg): compact paddings/gaps (`px-3`, `gap-4`, brand name
  capped at `max-w-32`) keep brand + 5 section links + Resume +
  Ask AI + Contact + More inside the bar; xl restores roomier
  spacing (`gap-6`, `px-4`, `max-w-56`).
- 1440/1920px: full-width bar with `lg:px-12`; side section dots
  (≥1600px) unchanged.
- Light/dark: all colours come from existing theme tokens
  (`bg-surface`, `border-line`, `text-ink`, `bg-raised`, accent);
  dropdown/panel surfaces are opaque in both themes.

Live visual check after deploy: 320 / 768 / 1023 / 1024 / 1440 /
1920px, hamburger + More open/close, Esc/outside-click, Cmd+K,
Ask AI from mobile panel, theme toggle from both menus.

## Verification

- `npm run typecheck` clean.
- `npm run build` passed (`/u/[username]` 4.34 kB).
- No DB or auth changes; backend untouched.
