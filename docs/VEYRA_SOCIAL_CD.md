# VEYRA Social Phase C+D — Notifications, Suggested People, Safety

Status: built locally on `feat/social-cd`, **not pushed**. Owner approved
building C+D 2026-12-28 (reports/blocks DB tables included). Premium
limits (Phase E) **not** invented — still TBD owner.

## Phase C

- **Social notifications** via the existing notification center +
  Phase 5 preferences (SOCIAL category, in-app/email opt-in):
  `SOCIAL_FOLLOW`, `SOCIAL_LIKE` (new like only), `SOCIAL_COMMENT`,
  `SOCIAL_MENTION` (post + comment mentions, deduped). No
  self-notifications; skipped when the recipient blocked/muted the
  actor; mentions only when the mentioned user can see the post.
  Rows record `actor_id` + related entity; action URLs `/p/{id}` or
  `/u/{username}/posts`. Plain-text titles/messages.
- **Suggested people** `GET /api/v1/me/suggested-people?limit=` —
  shared interests + follow-of-follow, reason shown ("Shared
  interests" / "Followed by people you follow"); excludes self,
  already-followed, blocked (either way), muted, private-profile and
  inactive users. Shown on `/home` with Follow buttons.
- **Search extended** (Phase 5 search already existed): people/posts
  exclude blocked users (either direction) for the viewer; posts also
  exclude muted authors. Anonymous search unchanged. Post result URL
  fixed to `/p/{id}`.

## Phase D

- **Block** `POST|DELETE /api/v1/me/blocks/{username}`,
  `GET /api/v1/me/blocks` (private list, unblock in Social settings).
  Blocking removes follow edges both ways. Blocked users see nothing
  of each other: post detail/list/comments/like/save/follow return
  404, follower/following lists filter, feed and search exclude.
- **Mute** `POST|DELETE /api/v1/me/mutes/{username}`,
  `GET /api/v1/me/mutes`. Muted authors leave your feed (all tabs),
  their comments are hidden for you, and their notifications to you
  stop. Direct post view and following still work. Lists are private.
- **Reports** `POST /api/v1/me/reports`
  `{targetType: POST|COMMENT|USER, targetId, username, reason, details}`
  reasons SPAM/HARASSMENT/HATE/VIOLENCE/SEXUAL/IMPERSONATION/OTHER.
  Target must exist and be visible to the reporter; reporting your
  own content is a 400; a duplicate OPEN report returns the existing
  one. `GET /api/v1/me/reports` lists yours with status. Report /
  mute / block menu on every other user's post and comment.
- **Moderation queue** (super-admin page):
  `GET /api/v1/super-admin/social/reports?status=OPEN`,
  `POST .../reports/{id}/action`
  `{action: DISMISS|REMOVE_CONTENT|SUSPEND_USER}`. Remove soft-deletes
  the post/comment (counter adjusted); suspend sets the account
  SUSPENDED (content preserved, social writes rejected with 403).
  Already-reviewed reports cannot be re-actioned. Every action is
  written to the audit log. Regular users get 403.
- **Rate limits** (safety caps, not premium limits; in-memory
  sliding window, single-instance caveat): post 30/h, comment 60/h,
  like/save/follow 300/h each, report 20/day, block/mute 100/h,
  per user. 429 with retry-after via the existing handler.
- **Account deletion** `DELETE /api/v1/me/account`
  `{password, confirmUsername}` from Dashboard → Account (danger
  zone). Wrong password/username = 400, nothing changes. Success:
  posts/comments soft-deleted (counters on others' posts adjusted),
  follows/likes/saves/blocks/mutes/interests removed, sessions
  revoked, email/display name scrubbed, password randomised, status
  DELETED. Username stays reserved against impersonation.
  Portfolio/business rows are owner-scoped and stop resolving
  publicly (inactive user); hard-erasure of those rows is an owner
  policy decision, not silently done.
- **XSS verified**: social surfaces render post/comment/report text
  as plain React text only (no `dangerouslySetInnerHTML` in social,
  home, post, search or moderation UI); hashtag/mention links are
  built from validated tokens; image/link URLs go through the
  Phase 6 safe-url allowlist.

## DB

Migration **V27** (idempotent): `social_blocks`, `social_mutes`,
`social_reports` (one OPEN report per reporter/target partial unique
indexes, no-self checks), `notifications.actor_id`. Flyway still
disabled — `ddl-auto=update` creates tables; apply V27 manually after
a Neon backup for constraints/indexes.

## Verification

- Backend **310 tests, 0 failures** (6 new `SocialSafetyTest`:
  notification matrix incl. no-self, block both-ways + follow
  removal, mute feed-set/notification suppression/direct-view,
  report duplicate + moderation remove/suspend/dismiss + suspended
  writer, suggested exclusions, account deletion wrong-input and
  success scrub/counters).
- Web typecheck clean, `next build` passed.

## Limitations / next

- No live E2E yet: deploy backend+frontend together, then verify
  report→queue→action, block/mute visibility, suggested people,
  notifications, and account deletion on a throwaway account.
- Rate limiter is in-memory (move to Redis before multi-instance).
- Suspended users keep read access; only social writes are blocked.
- Phase E premium limits still need owner numbers.
