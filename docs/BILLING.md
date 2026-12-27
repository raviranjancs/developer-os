# Shilp — Billing (Phase 6)

Billing core: one-time template purchases (permanent entitlement) and a
monthly subscription plan (access while active), with coupons,
idempotency, refunds/revocations and a super-admin billing API.
Providers are modular behind `PaymentProvider`: **sandbox** (dev/test
only), **Razorpay** and **Stripe**, implemented with `java.net.http` +
Jackson — no provider SDK dependency.

> **Core rule: entitlements are granted ONLY from signature-verified
> payment webhooks (or audited super-admin grants).** A frontend
> redirect, Checkout.js callback or success page never grants anything.
> Prices are always computed server-side; any client-sent amount is
> ignored.

## Model

Migration `V13__billing_core.sql` (idempotent; Flyway is still
disabled — apply manually once against an existing database after a
backup, `psql "$DATABASE_URL" -f V13__billing_core.sql`, or let
Hibernate `ddl-auto=update` create the tables in dev; see the file
header). `BillingPlanSeeder` seeds the plan for Hibernate-created DBs.

| Table | Notes |
|---|---|
| `subscription_plans` | `plan_key` unique; seeded `pro-monthly` = 19900 INR minor (₹199/mo), interval `MONTH`, active |
| `transactions` | One checkout/payment attempt: user, provider, provider order/payment/subscription ids, `amount_minor`, currency, status `CREATED\|PAID\|FAILED\|REFUNDED`, purpose `TEMPLATE_PURCHASE\|SUBSCRIPTION`, template/plan key, coupon code, unique `idempotency_key`, `webhook_ref` |
| `entitlements` | user, `template_key` (null = plan-level subscription row), source `ONE_TIME_PURCHASE\|SUBSCRIPTION\|ADMIN_GRANT`, status `ACTIVE\|REVOKED\|EXPIRED`, `granted_at`, `expires_at` (null = permanent), `transaction_id` |
| `subscriptions` | user, plan, provider + provider subscription id, status `ACTIVE\|PAST_DUE\|CANCELLED\|EXPIRED`, current period start/end, `cancel_at_period_end` |
| `coupons` | `code` unique (stored upper-case), exactly one of `percent_off` / `amount_off_minor`, currency, `max_redemptions`, `redeemed_count`, `expires_at`, active |
| `webhook_events` | provider + `event_id` unique (replay guard), type, status `PROCESSED\|IGNORED\|FAILED`, `processed_at`. Raw payloads are not stored |

**Money units:** billing amounts are **minor units** (paise/cents) as
`amountMinor`. Template prices stay **major units** in
`templates.price_amount` (`editorial` 499.00 INR, `technical-engineer`
199.00 INR) and are converted server-side at checkout (499.00 → 49900).
Plans store minor units directly (19900).

**Entitlement rule** (`DefaultTemplateEntitlementService`, replacing
the Phase 5 stub): FREE template → everyone; ACTIVE entitlement row
for the template (permanent or `expires_at` in the future) →
one-time/admin grant; SUBSCRIPTION-priced template + a subscription
granting access (ACTIVE with period end in the future, or CANCELLED
with `cancel_at_period_end` until the period ends). A subscription
also writes a plan-level entitlement row (`template_key` null,
`expires_at` = period end) for display/audit; the subscription check
is what entitles subscription templates.

Expiry blocks template **select/publish** (the Phase 5 gate). An
already-published snapshot is never touched: the public page stays
live with the premium template until the owner re-publishes (which
then requires entitlement again or a template switch). Permanent
one-time purchases survive subscription expiry.

## Flows

### Checkout — `POST /api/v1/me/billing/checkout` (ROLE_USER)

Body: exactly one of `{templateKey}` / `{planKey}`, optional
`couponCode`; optional `Idempotency-Key` header (generated when
absent; a duplicate key returns the existing transaction). Owner comes
from the JWT.

- Template must be PUBLISHED (else 404); FREE → 400 `TEMPLATE_IS_FREE`.
- ONE_TIME template → purpose `TEMPLATE_PURCHASE`; already entitled →
  409 `ALREADY_ENTITLED`.
- SUBSCRIPTION template or `planKey: "pro-monthly"` → purpose
  `SUBSCRIPTION`; already subscribed → 409 `ALREADY_SUBSCRIBED`.
- Coupon validated server-side (active, expiry, max redemptions,
  currency; percent floors, result floors at 0). `redeemed_count`
  increments **only** when the PAID webhook lands.
- No provider configured → **503 `PAYMENTS_NOT_CONFIGURED`** — never a
  fake success. Provider API failure → transaction `FAILED`, 502
  `PROVIDER_ERROR`.

Response (frontend contract):

```jsonc
{ "transactionId": "…", "provider": "sandbox|razorpay|stripe",
  "sandbox": true, "amountMinor": 49900, "currency": "INR",
  "status": "CREATED",
  "checkout": { "providerOrderId": "…", "keyId": "rzp_…",      // Razorpay
                "checkoutUrl": "https://checkout.stripe.com/…", // Stripe
                "simulateUrl": "/api/v1/me/billing/sandbox/simulate" } } // sandbox
```

Razorpay subscriptions surface the subscription id as
`providerOrderId` (what Checkout.js needs as `subscription_id`).

### Overview — `GET /api/v1/me/billing`

```jsonc
{ "providerConfigured": true, "provider": "sandbox", "sandbox": true,
  "entitlements": [{ "id", "templateKey", "source", "status",
                     "grantedAt", "expiresAt" }],
  "subscription": { "planKey", "status", "currentPeriodEnd",
                    "cancelAtPeriodEnd" } /* or null */,
  "transactions": [{ "id", "purpose", "templateKey", "planKey",
                     "amountMinor", "currency", "status", "provider",
                     "createdAt" }] }   // latest 20
```

### Cancel — `POST /api/v1/me/billing/subscription/cancel`

Cancels at period end (provider asked first when configured); access
continues until `currentPeriodEnd`. No active subscription → 409
`NO_ACTIVE_SUBSCRIPTION`.

### Webhooks — `POST /api/v1/billing/webhooks/{provider}`

`provider` ∈ `sandbox|razorpay|stripe`. `permitAll` in SecurityConfig
(providers cannot send a JWT); authenticity is the provider signature
over the **raw body**, verified before anything is granted:

- invalid signature → 401 `INVALID_WEBHOOK_SIGNATURE`
- replayed `(provider, event_id)` → 200 `{status:"duplicate"}`, no
  double grant
- unknown/unmatched events → 200 `{status:"ignored"}`
- processed → 200 `{status:"processed"}`

Transitions: payment success → transaction `PAID` (+ coupon
redemption) and grant (one-time = permanent; subscription =
create/extend subscription + entitlement to period end); payment
failed → `FAILED`; refund → `REFUNDED` + revoke the linked one-time
entitlement; subscription cancelled → access until period end;
expired → subscription entitlements expire; past-due → `PAST_DUE`
(no access). One-time paid amount/currency must match the
server-computed checkout amount exactly, else 400 `AMOUNT_MISMATCH`
and no grant. Grants/revokes are audit-logged
(`ENTITLEMENT_GRANTED|EXTENDED|EXPIRED|REVOKED_REFUND`,
principal `billing-webhook:{provider}`).

### Super-admin — `/api/v1/super-admin/billing/**` (SUPER_ADMIN only)

`GET transactions|subscriptions|entitlements` (latest 100),
`POST entitlements/grant {userId, templateKey, expiresAt?}`,
`POST entitlements/{id}/revoke`, coupon CRUD
`GET|POST coupons`, `PUT|DELETE coupons/{id}` (code immutable; DELETE
deactivates — soft delete). Every mutation is audit-logged. DTOs
never expose secrets or raw provider payloads. A regular USER gets
403, unauthenticated 401.

## Sandbox (dev/test only)

Enabled when the `dev`/`test` profile is active or
`SHILP_BILLING_SANDBOX=true` — and **refused outright when the `prod`
profile is active**, even with the flag. No real money moves.

1. Checkout returns `checkout.simulateUrl`.
2. `POST /api/v1/me/billing/sandbox/simulate {transactionId}` (owner
   only; 404 unless sandbox is the active provider) builds a signed
   success webhook and pushes it through the **same verified-webhook
   pipeline** as Razorpay/Stripe, then returns the billing overview.
   The event id is deterministic per transaction, so simulating twice
   is a replay and grants exactly once.
3. Sandbox webhooks sign with HMAC-SHA256 over the raw body in the
   `x-sandbox-signature` header, secret
   `SHILP_BILLING_SANDBOX_SECRET` (default is a clearly-labelled
   dev-only value).

## Provider selection & env vars

`SHILP_BILLING_PROVIDER=sandbox|razorpay|stripe` picks explicitly.
Unset: sandbox when allowed (above), otherwise no provider and
checkout is 503. Selecting razorpay/stripe without keys also yields
503 until the keys exist (`providerConfigured:false` in the overview).

| Env var | Purpose |
|---|---|
| `SHILP_BILLING_PROVIDER` | `sandbox` \| `razorpay` \| `stripe` (unset = auto) |
| `SHILP_BILLING_SANDBOX` | `true` enables sandbox outside prod |
| `SHILP_BILLING_SANDBOX_SECRET` | Sandbox webhook HMAC secret (dev-only default) |
| `RAZORPAY_KEY_ID` / `RAZORPAY_KEY_SECRET` | Razorpay API keys (key id is public, sent as `keyId`) |
| `RAZORPAY_WEBHOOK_SECRET` | Razorpay webhook HMAC secret |
| `RAZORPAY_PLAN_ID_PRO` | Razorpay Plan id for pro-monthly subscriptions |
| `STRIPE_SECRET_KEY` / `STRIPE_WEBHOOK_SECRET` | Stripe API + webhook signing secrets |
| `STRIPE_PRICE_ID_PRO` | Stripe recurring Price id for pro-monthly |
| `SHILP_WEB_BASE_URL` | Stripe success/cancel redirect base |

### Razorpay setup

1. Create a Plan in the Razorpay dashboard: ₹199, monthly → its id is
   `RAZORPAY_PLAN_ID_PRO`.
2. Set the three `RAZORPAY_*` secrets + `SHILP_BILLING_PROVIDER=razorpay`.
3. Register the webhook URL `https://<api-host>/api/v1/billing/webhooks/razorpay`
   with events `payment.captured`, `payment.failed`, `order.paid`,
   `subscription.activated`, `subscription.charged`,
   `subscription.cancelled`, `subscription.completed`,
   `subscription.pending`, `refund.created`; put its secret in
   `RAZORPAY_WEBHOOK_SECRET`.
4. Orders are created server-side (`POST /v1/orders`, amount in paise,
   receipt = idempotency key, notes carry user/template/plan ids);
   subscriptions via `POST /v1/subscriptions`. Webhook verification is
   HMAC-SHA256(rawBody, webhook secret) vs `X-Razorpay-Signature`,
   constant-time. The Checkout.js callback signature
   (HMAC of `order_id|payment_id`) is verified only as a UX helper —
   never as a grant path.

### Stripe setup

1. Create a Product + recurring Price ₹199/month → its id is
   `STRIPE_PRICE_ID_PRO`.
2. Set `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`,
   `SHILP_BILLING_PROVIDER=stripe`.
3. Register the webhook URL `https://<api-host>/api/v1/billing/webhooks/stripe`
   with events `checkout.session.completed`, `invoice.paid`,
   `invoice.payment_failed`, `customer.subscription.updated`,
   `customer.subscription.deleted`, `charge.refunded`.
4. Checkout Sessions are created server-side (form-encoded
   `POST /v1/checkout/sessions`; `mode=payment` with `price_data` for
   one-time, `mode=subscription` with the price id; metadata carries
   user/template/plan ids; `Idempotency-Key` forwarded). The frontend
   redirects to `checkoutUrl`; the success redirect grants nothing.
   Webhook verification is `Stripe-Signature` `t=…,v1=…`
   HMAC-SHA256(`t.rawBody`) with a 5-minute tolerance.

## Go-live checklist

- [ ] Apply `V13__billing_core.sql` to the production database
      (backup first) — or confirm Hibernate created the tables and the
      `pro-monthly` plan row exists.
- [ ] Choose the provider, set `SHILP_BILLING_PROVIDER` + that
      provider's keys in the deployment secret store (never in git).
- [ ] Create the Razorpay Plan / Stripe Price for ₹199/mo and set
      `RAZORPAY_PLAN_ID_PRO` / `STRIPE_PRICE_ID_PRO`.
- [ ] Register the webhook URL + events (above) and set the webhook
      secret; send a test webhook and confirm 200 `{status:"processed"}`.
- [ ] Confirm the `prod` profile is active and
      `SHILP_BILLING_SANDBOX` is unset/false (sandbox is refused in
      prod regardless; simulate must 404).
- [ ] Test-mode end-to-end: one-time purchase grants permanently,
      subscription grants until period end, refund revokes, replayed
      webhook grants once.
- [ ] Rotate any test keys that were shared; keep live keys out of
      logs, docs and the frontend (only Razorpay `keyId` is public).

## Known limitations

- Coupons discount the recorded first amount; Razorpay/Stripe
  subscription plans charge their configured plan/price amount on
  renewal (no provider-side coupon sync yet). A 100%-off coupon
  produces a 0-amount checkout that real providers reject — use a
  super-admin grant for free access instead.
- Duplicate `Idempotency-Key` checkout returns the existing
  transaction; for Stripe the original `checkoutUrl` is not stored,
  so it is omitted on the duplicate response.
- No dunning/retry emails, invoices, tax/GST handling or proration;
  `PAST_DUE` simply removes access until a successful renewal webhook.
- Webhook processing is synchronous in the request; at higher volume
  move it behind a queue (the `webhook_events` table is the seam).
