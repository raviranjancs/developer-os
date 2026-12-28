# Phase 24 — Ask AI drawer + Sync Now fixes

Live-verification bugs fixed (frontend only, backend untouched):

## 1. Ask AI dialog broken (clipped/transparent, chips behind navbar)
Root cause: the drawer was rendered inside the sticky public navbar
(`backdrop-blur-xl`). `backdrop-filter` creates a containing block for
`position: fixed` descendants, so the "fixed" drawer was positioned/clipped
relative to the header instead of the viewport.
Fix (`web/src/components/showcase/ask-ai.tsx`), same pattern as the
notification drawer: `createPortal` to `document.body`, backdrop `z-[90]`,
panel `z-[100]`, `h-dvh max-h-dvh`, opaque `bg-surface text-ink` (both
themes), body scroll-lock while open, Escape close retained. Chips/input
now inside the panel; mobile full-width via `w-[min(100vw,28rem)]`.

## 2. Integration Hub Sync Now not wired
Phase 23 backend `POST /api/v1/me/integrations/{provider}/sync` existed and
`onSync()` was written, but the button stayed `disabled` with old
"Sync coming soon" / "stats sync is not available yet" copy.
Fix (`web/src/components/module-crud.tsx`): button enabled as **Sync Now**
(disabled only while syncing/saving or when the integration is disabled),
spinner + "Syncing…" state, in-band synced/stale message surfaced, last
synced timestamp from `lastSyncAt` (backend updates it on sync), stale
copy in Activity Stream page and api.ts comment updated.

## 3. Re-publish note
Connect/update and successful-sync notices now explicitly say: click
Sync Now, then re-publish from Homepage Builder so stat cards/heatmap
appear on the public page. Integration Hub intro explains the same flow.

## Verification
- `npm run typecheck` clean, `npm run build` passed.
- Backend untouched (sync contract verified in code:
  `MePhase13Controller.syncIntegration` → `IntegrationStatsService.syncOwn`,
  HTTP 200 in-band synced/stale, 404 not connected, 400 disabled).
- Not live-verified here: parent to check Ask AI drawer at desktop/mobile
  in both themes, and GitHub connect → Sync Now → re-publish → Activity
  cards/heatmap on `/u/{username}`.
