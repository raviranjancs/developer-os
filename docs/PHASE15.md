# Phase 15 — QA, professional polish, Premium

User: "look like plz solve it and make professional and check every
code and every button and functionality, make premium that through
user pay me"

## Premium (monetization)
- Dashboard **Premium** tab (`/dashboard/billing`, sidebar + right
  rail crown): Free vs Premium (₹199/month, existing `pro-monthly`
  plan seed) comparison, current plan, coupon, upgrade checkout via
  existing Phase 6 billing APIs, sandbox simulate in dev,
  hosted-checkout redirect, cancel-at-period-end, billing history.
- Honest states: no provider configured = "Payments are not live
  yet", checkout disabled, nothing charged. Checkout amount is the
  server-returned `amountMinor`. Activation only via provider
  webhook/sandbox pipeline — never faked.
- Landing pricing cards (Free/Premium) → signup; Premium checkout
  lives in the dashboard after login.
- Left-rail Growth/Customers/Tasks slots now carry a **Premium**
  badge and link to the Premium tab (modules launch as Premium).
- Premium value today: higher AI generation limits (1,000 vs
  100/month, existing `AiStudioService` quotas) + future business
  modules. Free core portfolio unchanged.
- **To go live with real payments:** configure Razorpay
  (`RAZORPAY_KEY_ID/SECRET`, webhook secret, plan id) or Stripe keys
  on Render + webhook URL. Razorpay in-browser checkout.js flow is
  not wired yet (hosted/Stripe + sandbox work); do not enable
  Razorpay until that flow lands.

## QA audit (every tab/button/API)
Static audit of all routes, dashboard tabs, forms, public page,
auth, and `web/src/lib/api.ts` vs backend controllers: **all API
paths/methods match**. No `href="#"`/no-op buttons in live code.

Fixed in this phase:
| Issue | Fix |
|---|---|
| Notification drawer header blank (live quirk) | Portal to body, opaque header, z-index, Escape close, scroll lock, dialog semantics |
| Password UI said 8 chars, backend requires 10–72 | minLength 10 / maxLength 72 + copy (signup, reset, account) |
| Username pattern allowed invalid names; placeholder invalid | `[a-z0-9_]{3,30}`, `your_username` placeholder (signup + account) |
| "Stay signed in" copy false (tokens revoked) | Honest copy: signed out, log in again |
| Premium claims unbacked (badge/support/Ask-AI limits) | Claims corrected to real limits/features |
| Sync Now always 501 + "verified link" claim | Button disabled "Sync coming soon", honest copy |
| Integrations `?provider=` not switching | State syncs from prop |
| Projects anchor scrolled to profile form | Anchor moved above Projects section; Project Editor anchor added |
| Project Slug / Certification Description fields silently ignored | Fields removed |
| Site Settings claimed public effect | Copy corrected (see gaps) |
| Verify-email banner had no action | Resend link to Account tab |
| Avatar accept `image/*` vs backend jpeg/png/webp | accept restricted |
| Billing load error dead-end; PAST_DUE shown as Free | Retry button; PAST_DUE treated as Premium |
| Projects/Project Editor nav same target | Distinct anchors |

## Polish
Global `:focus-visible` ring, selection color, thin scrollbars,
reduced-motion support; consistent hover/disabled states on new
surfaces; Premium tab + rail badges within existing clone theme.

## Known gaps (honest, not fixed here)
- Site Settings values are saved per-user but not yet consumed by
  the public snapshot/metadata.
- Clearing some profile/project text fields does not clear
  server-side (`compact()` behaviour); CRUD edit is full-replace
  for fields absent from forms.
- Homepage section title/subtitle edits don't override public
  headings; some public nav anchors render when sections empty.
- Razorpay checkout.js flow pending (above).
- Dormant components (command palette, templates, workspace,
  resume builder) remain unmounted; routes redirect to dashboard.
- Integration stats sync still honest 501 (owner-scoped tables
  needed); V18 migration still required before avatar upload.

## Verification
- Backend: 193/193 tests pass (offline m2 cache).
- Web: typecheck clean, `next build` passed incl. `/dashboard/billing`.
- Not runtime-tested against live backend/payments.
