# Phase 14 — Zoho-style dashboard shell (layout only)

User direction (2026-12-28, Zoho Mail screenshot): dashboard like the
screenshot — far-left edge icon rail with **Portfolio** selected where
Mail was; where Calendar/ToDo were, future business-growth features
will be added later; profile stays; right-side vertical buttons like
the screenshot.

## Four zones

1. **Far-left icon rail** (~64px, dark): Portfolio (active) at top;
   future slots **Growth / Customers / Tasks** below — disabled,
   "Soon" badge, no pages, no fake functionality; profile
   avatar + `@username` at the bottom (links to Profile & Bio).
2. **Admin panel clone sidebar** — unchanged menubar groups/items/order.
3. **Main content** — unchanged; every tab/route/functionality preserved.
4. **Far-right vertical button rail** — existing functionality only:
   notification bell (unread badge + drawer), Ask AI drawer, open
   public page `/u/{username}`, Site Settings, Account, theme toggle,
   Lock/logout.

## Responsive

- Below `lg`: left rail becomes a fixed bottom bar (Portfolio, Soon
  slots, profile); right rail is hidden and the notification bell
  stays in the header; existing mobile sidebar drawer unchanged.
- Desktop header keeps breadcrumb, theme toggle and public-page link;
  the bell moves to the right rail (single instance per breakpoint).

## Notes

- Layout only. No backend changes, no new features, same dark clone
  theme, Lucide icons. `NotificationBell` and `AskAi` gained an
  optional `rail` icon-button variant; public-page Ask AI unchanged.
- Verified: `npm run typecheck` clean, `npm run build` passed.
  Not runtime-tested against the live backend.
