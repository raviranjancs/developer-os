# VEYRA Phase 11 — AI + Premium (final phase)

## AI Studio reconnected
- `/dashboard/ai-studio` is a real page again (was a Phase-12 redirect):
  bio/headline/project/skill/review/SEO suggestions over the existing
  owner-scoped backend (`/api/v1/me/ai/*`).
- Suggestions only: generation never writes content. Bio/headline apply
  only on explicit user click (audited backend apply); others copy-only.
- BYOK: provider/model/key managed in AI Assistant Config, encrypted
  server-side, returned masked only, never logged/exposed. BYOK
  generations do not consume platform quota.
- Quotas server-enforced: Free 100/month, Premium 1,000/month
  (EntitlementService single source); usage shown honestly, no
  invented numbers. No provider configured = honest empty state with
  BYOK setup link, generation disabled.
- Nav entry under Account; module registry statuses corrected to live
  for feed/search/writing/developer + AI Studio/LaTeX/Playground added.

## Subscription / Premium
- Existing billing UI: plan, Free vs Premium ₹199/month, entitlements
  panel (usage/limits/features), cancel-at-period-end.
- Payments honest: checkout disabled with "Payments are not live yet"
  until Razorpay/Stripe keys + webhook are configured on Render.
  Entitlements change only via server-verified webhooks.
- Premium capabilities (server-enforced): portfolios 5 (Free 1),
  GIF posts, AI 1,000/month, org members 50 (Free 5), business
  products 100 (Free 10). Text posts always free; image upload
  Coming Soon for everyone (owner decision).

## Final audit (Phases 0–11)
Live: identity/orgs/roles/invites, dashboard shell, multi-portfolio
content partition, search/notifications/analytics/entitlements/email
outbox, hardening, social feed/interests/ranking, notifications/
suggested/block/mute/report/moderation/account deletion, premium
limits, Resume+Writing Studio, LaTeX editor, snippets/GitHub Studio/
Lab, playground editor, business org-link/team/pipeline/analytics,
AI Studio.
Honest Coming Soon / external-service gates: image upload, LaTeX PDF
compile (`LATEX_COMPILE_URL`), playground run (`SANDBOX_RUN_URL`),
payments (keys+webhook), email delivery (Resend sender domain).
Dormant by design: templates catalogue UI, legacy workspace panels.

## Go-live checklist (owner)
1. Neon backup, then apply idempotent migrations V23–V32 manually
   (Flyway still disabled; ddl-auto creates tables meanwhile).
2. Render env: `GITHUB_TOKEN`, `SHILP_API_PUBLIC_BASE_URL`, Resend
   key + verified sender domain, Razorpay keys + webhook secret.
3. Delete `SHILP_ADMIN_PASSWORD` after first super-admin login;
   rotate old published admin password/JWT secret on original site.
4. Add CI workflow file (GitHub App lacks workflows permission);
   confirm Actions green.
5. Create real account/profile; replace example data; legal page
   text (Privacy/Terms/Refund/Contact placeholders are owner's).
6. Decide final brand/domain (VEYRA provisional, configurable;
   shilp.ai taken). Optional: deploy LaTeX compile + sandbox run
   services and set their env URLs/tokens.
7. Live verify: register→profile→publish, org invite/accept, social
   post/feed/report, business enquiry, AI BYOK generation, avatar
   upload, checkout once keys exist.

No DB migration or auth change in Phase 11.
