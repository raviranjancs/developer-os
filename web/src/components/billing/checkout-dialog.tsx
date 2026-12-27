"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import {
  Check,
  CreditCard,
  ExternalLink,
  FlaskConical,
  Loader2,
  Lock,
  Tag,
  X,
} from "lucide-react";
import {
  ApiError,
  PRO_PLAN_KEY,
  billingApi,
  type CheckoutResult,
  type TemplateDto,
} from "@/lib/api";
import {
  entitlementActive,
  formatMinor,
  humanize,
  isSuccessStatus,
} from "@/lib/billing";
import { pricingLabel } from "@/lib/templates";
import { Alert } from "@/components/ui";
import { SandboxBanner } from "@/components/billing/notices";

/**
 * Checkout confirm panel for a premium template (Phase 6).
 *
 * Flow: confirm (catalogue price from the templates API + optional
 * coupon) -> POST checkout -> the server-returned amountMinor is the
 * authoritative final amount and is shown before any payment step.
 *  - sandbox: "Simulate payment" runs the real webhook pipeline.
 *  - hosted checkoutUrl: redirect to the provider.
 *  - Razorpay-style keyId/order payload: honest "integration pending"
 *    state — no external script is loaded and success is never faked.
 * Errors are surfaced as-is: 503 PAYMENTS_NOT_CONFIGURED,
 * 409 ALREADY_ENTITLED, 400 invalid coupon/template/plan.
 */

type Phase = "confirm" | "creating" | "created" | "simulating" | "done";

export interface CheckoutDialogProps {
  template: TemplateDto;
  /** From GET /me/billing; checkout is only offered when configured. */
  sandbox: boolean;
  provider: string | null;
  onClose: () => void;
  /**
   * Refresh parent state after a completed purchase. Resolves true when
   * the refreshed state shows the entitlement, so success is only
   * claimed on evidence.
   */
  onPurchased: () => Promise<boolean>;
  /** Apply the template immediately (gallery); omit on the billing page. */
  onApply?: () => void;
}

export function CheckoutDialog({
  template,
  sandbox,
  provider,
  onClose,
  onPurchased,
  onApply,
}: CheckoutDialogProps) {
  const [phase, setPhase] = useState<Phase>("confirm");
  const [coupon, setCoupon] = useState("");
  const [checkout, setCheckout] = useState<CheckoutResult | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [alreadyEntitled, setAlreadyEntitled] = useState(false);
  const closeRef = useRef<HTMLButtonElement>(null);

  const isSubscription = template.pricingType === "SUBSCRIPTION";
  const busy = phase === "creating" || phase === "simulating";

  useEffect(() => {
    closeRef.current?.focus();
  }, []);

  useEffect(() => {
    function onKey(event: KeyboardEvent) {
      if (event.key === "Escape" && !busy) onClose();
    }
    document.addEventListener("keydown", onKey);
    return () => document.removeEventListener("keydown", onKey);
  }, [busy, onClose]);

  async function createCheckout() {
    setPhase("creating");
    setError(null);
    setAlreadyEntitled(false);
    try {
      const result = await billingApi.checkout({
        ...(isSubscription
          ? { planKey: PRO_PLAN_KEY }
          : { templateKey: template.key }),
        ...(coupon.trim() ? { couponCode: coupon.trim() } : {}),
      });
      setCheckout(result);
      // A zero-amount checkout (e.g. 100% coupon) may already be settled.
      if (isSuccessStatus(result.status)) {
        const entitled = await onPurchased();
        if (entitled) {
          setPhase("done");
          return;
        }
      }
      setPhase("created");
    } catch (err) {
      setPhase("confirm");
      if (err instanceof ApiError && err.code === "PAYMENTS_NOT_CONFIGURED") {
        setError(
          "Payments are not configured yet, so checkout cannot start. Nothing was charged.",
        );
      } else if (
        err instanceof ApiError &&
        (err.code === "ALREADY_ENTITLED" || err.status === 409)
      ) {
        setAlreadyEntitled(true);
        setError(
          isSubscription
            ? "You already have an active subscription covering this template — no new charge was made."
            : `You already own ${template.name} — no new charge was made.`,
        );
        void onPurchased();
      } else if (err instanceof ApiError && err.status === 400) {
        setError(
          `${err.message} Check the coupon code and try again — nothing was charged.`,
        );
      } else {
        setError(
          err instanceof Error
            ? err.message
            : "Checkout could not be started. Please retry.",
        );
      }
    }
  }

  async function simulate() {
    if (!checkout) return;
    setPhase("simulating");
    setError(null);
    try {
      const overview = await billingApi.simulate(checkout.transactionId);
      const entitled =
        overview.entitlements.some(
          (e) => e.templateKey === template.key && entitlementActive(e),
        ) || (await onPurchased());
      if (entitled) {
        setPhase("done");
      } else {
        setPhase("created");
        setError(
          "The simulated payment was sent, but the entitlement has not appeared yet. Give it a moment, then check Billing — do not pay again.",
        );
      }
    } catch (err) {
      setPhase("created");
      setError(
        err instanceof Error
          ? err.message
          : "Simulation failed. The transaction is recorded on your Billing page.",
      );
    }
  }

  function redirectToProvider() {
    const url = checkout?.checkout?.checkoutUrl;
    if (!url) return;
    try {
      const parsed = new URL(url);
      if (parsed.protocol !== "https:" && parsed.protocol !== "http:") {
        throw new Error("unsupported protocol");
      }
      window.location.assign(parsed.toString());
    } catch {
      setError("The provider returned an invalid checkout link. Nothing was charged.");
    }
  }

  const serverAmount = checkout
    ? formatMinor(checkout.amountMinor, checkout.currency)
    : null;
  const checkoutUrl = checkout?.checkout?.checkoutUrl ?? null;
  const providerOrderId = checkout?.checkout?.providerOrderId ?? null;
  const hasRazorpayPayload = Boolean(checkout?.checkout?.keyId || providerOrderId);

  return (
    <div
      className="fixed inset-0 z-50 flex items-end justify-center bg-ink/50 p-0 sm:items-center sm:p-6"
      onClick={() => {
        if (!busy) onClose();
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="checkout-title"
        className="max-h-[92vh] w-full max-w-md overflow-y-auto rounded-t-xl border border-line bg-surface shadow-card sm:rounded-xl"
        onClick={(event) => event.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4 border-b border-line px-6 py-5">
          <div>
            <p className="eyebrow">{isSubscription ? "Subscribe" : "Buy template"}</p>
            <h2 id="checkout-title" className="mt-1.5 font-serif text-2xl tracking-tight">
              {isSubscription ? "Pro subscription" : template.name}
            </h2>
          </div>
          <button
            ref={closeRef}
            type="button"
            onClick={onClose}
            disabled={busy}
            aria-label="Close checkout"
            className="rounded border border-line p-1.5 text-muted transition hover:text-ink disabled:opacity-60"
          >
            <X size={16} aria-hidden />
          </button>
        </div>

        <div className="space-y-5 px-6 py-5">
          {sandbox && phase !== "done" && <SandboxBanner />}
          {error && <Alert kind="error">{error}</Alert>}

          {phase === "done" ? (
            <div className="space-y-4">
              <Alert kind="success">
                {isSubscription
                  ? `Your Pro subscription is active — ${template.name} is unlocked while it runs.`
                  : `${template.name} is yours permanently.`}
                {sandbox ? " (Sandbox: no real money moved.)" : ""}
              </Alert>
              <div className="flex flex-wrap gap-2.5">
                {onApply ? (
                  <button
                    type="button"
                    className="btn-primary px-4 py-2.5"
                    onClick={() => {
                      onClose();
                      onApply();
                    }}
                  >
                    <Check size={15} aria-hidden /> Apply {template.name} now
                  </button>
                ) : (
                  <Link href="/dashboard/templates" className="btn-primary px-4 py-2.5">
                    <Check size={15} aria-hidden /> Apply it in Templates
                  </Link>
                )}
                <Link href="/dashboard/billing" className="btn-ghost px-4 py-2.5">
                  View billing
                </Link>
              </div>
            </div>
          ) : phase === "confirm" || phase === "creating" ? (
            <>
              <dl className="divide-y divide-line rounded border border-line bg-bg px-4 text-sm">
                <div className="flex items-baseline justify-between gap-4 py-3">
                  <dt className="text-muted">Template</dt>
                  <dd className="font-medium">{template.name}</dd>
                </div>
                <div className="flex items-baseline justify-between gap-4 py-3">
                  <dt className="text-muted">Catalogue price</dt>
                  <dd className="font-medium">{pricingLabel(template)}</dd>
                </div>
                <div className="flex items-baseline justify-between gap-4 py-3">
                  <dt className="text-muted">Billing</dt>
                  <dd className="text-right font-medium">
                    {isSubscription
                      ? "Monthly, cancel any time"
                      : "One-time, yours permanently"}
                  </dd>
                </div>
              </dl>

              <div>
                <label className="label" htmlFor="checkout-coupon">
                  Coupon code <span className="font-normal text-faint">(optional)</span>
                </label>
                <div className="relative">
                  <Tag
                    size={15}
                    aria-hidden
                    className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-faint"
                  />
                  <input
                    id="checkout-coupon"
                    className="input pl-9 uppercase"
                    value={coupon}
                    onChange={(event) => setCoupon(event.target.value)}
                    placeholder="e.g. LAUNCH20"
                    autoComplete="off"
                    disabled={busy}
                  />
                </div>
                <p className="mt-1.5 text-xs leading-relaxed text-faint">
                  Any discount is calculated by the server. The final amount is
                  shown on the next step, before you pay.
                </p>
              </div>

              {alreadyEntitled ? (
                <div className="flex flex-wrap gap-2.5">
                  {onApply ? (
                    <button
                      type="button"
                      className="btn-primary px-4 py-2.5"
                      onClick={() => {
                        onClose();
                        onApply();
                      }}
                    >
                      <Check size={15} aria-hidden /> Apply {template.name}
                    </button>
                  ) : (
                    <Link href="/dashboard/templates" className="btn-primary px-4 py-2.5">
                      Go to Templates
                    </Link>
                  )}
                  <button type="button" className="btn-ghost px-4 py-2.5" onClick={onClose}>
                    Close
                  </button>
                </div>
              ) : (
                <div className="flex flex-wrap gap-2.5">
                  <button
                    type="button"
                    className="btn-primary px-5 py-2.5"
                    disabled={busy}
                    onClick={() => void createCheckout()}
                  >
                    {phase === "creating" ? (
                      <Loader2 size={15} className="animate-spin" aria-hidden />
                    ) : (
                      <CreditCard size={15} aria-hidden />
                    )}
                    {phase === "creating"
                      ? "Starting checkout…"
                      : isSubscription
                        ? "Continue to subscribe"
                        : "Continue to checkout"}
                  </button>
                  <button
                    type="button"
                    className="btn-ghost px-4 py-2.5"
                    disabled={busy}
                    onClick={onClose}
                  >
                    Cancel
                  </button>
                </div>
              )}
              <p className="flex items-start gap-2 text-xs leading-relaxed text-faint">
                <Lock size={13} aria-hidden className="mt-0.5 shrink-0" />
                {sandbox
                  ? "Sandbox checkout: the next step simulates the payment and the provider webhook. No card is asked for and no real money moves."
                  : "Payment is taken by the provider on the next step. Shilp never sees or stores your card details."}
              </p>
            </>
          ) : (
            /* created / simulating: server amount is authoritative */
            <>
              <dl className="divide-y divide-line rounded border border-line bg-bg px-4 text-sm">
                <div className="flex items-baseline justify-between gap-4 py-3">
                  <dt className="text-muted">
                    {isSubscription ? "Due today (first month)" : "Amount due"}
                  </dt>
                  <dd className="font-serif text-xl tracking-tight">{serverAmount}</dd>
                </div>
                {coupon.trim() && (
                  <div className="flex items-baseline justify-between gap-4 py-3">
                    <dt className="text-muted">Coupon</dt>
                    <dd className="font-mono text-xs uppercase">{coupon.trim()}</dd>
                  </div>
                )}
                <div className="flex items-baseline justify-between gap-4 py-3">
                  <dt className="text-muted">Transaction</dt>
                  <dd className="font-mono text-xs">
                    #{String(checkout?.transactionId)} · {humanize(checkout?.status)}
                  </dd>
                </div>
              </dl>

              {checkout?.sandbox || sandbox ? (
                <div className="space-y-3">
                  <p className="text-sm leading-relaxed text-muted">
                    This is a sandbox transaction. Simulating sends it through
                    the same signed-webhook pipeline a real provider would use,
                    which is what grants the entitlement.
                  </p>
                  <div className="flex flex-wrap gap-2.5">
                    <button
                      type="button"
                      className="btn-primary px-5 py-2.5"
                      disabled={busy}
                      onClick={() => void simulate()}
                    >
                      {phase === "simulating" ? (
                        <Loader2 size={15} className="animate-spin" aria-hidden />
                      ) : (
                        <FlaskConical size={15} aria-hidden />
                      )}
                      {phase === "simulating"
                        ? "Simulating payment…"
                        : `Simulate payment of ${serverAmount}`}
                    </button>
                    <button
                      type="button"
                      className="btn-ghost px-4 py-2.5"
                      disabled={busy}
                      onClick={onClose}
                    >
                      Later
                    </button>
                  </div>
                </div>
              ) : checkoutUrl ? (
                <div className="space-y-3">
                  <p className="text-sm leading-relaxed text-muted">
                    You will be redirected to{" "}
                    {provider ? humanize(provider) : "the payment provider"} to
                    pay {serverAmount} securely. Access is granted once the
                    provider confirms payment to Shilp — check Billing if it
                    does not appear right away.
                  </p>
                  <div className="flex flex-wrap gap-2.5">
                    <button
                      type="button"
                      className="btn-primary px-5 py-2.5"
                      onClick={redirectToProvider}
                    >
                      <ExternalLink size={15} aria-hidden /> Continue to secure checkout
                    </button>
                    <button type="button" className="btn-ghost px-4 py-2.5" onClick={onClose}>
                      Later
                    </button>
                  </div>
                </div>
              ) : hasRazorpayPayload ? (
                <div className="space-y-3">
                  <Alert kind="error">
                    Checkout integration pending provider keys. The order was
                    created{providerOrderId ? (
                      <>
                        {" "}
                        (<span className="font-mono text-xs">{providerOrderId}</span>)
                      </>
                    ) : null}{" "}
                    but the in-page provider checkout is not wired up yet, so no
                    payment can be taken here and nothing has been charged.
                  </Alert>
                  <p className="text-sm leading-relaxed text-muted">
                    The pending transaction is recorded on your Billing page.
                    Once provider keys are connected, start checkout again from
                    the template gallery.
                  </p>
                  <div className="flex flex-wrap gap-2.5">
                    <Link href="/dashboard/billing" className="btn-ghost px-4 py-2.5">
                      View billing
                    </Link>
                    <button type="button" className="btn-ghost px-4 py-2.5" onClick={onClose}>
                      Close
                    </button>
                  </div>
                </div>
              ) : (
                <div className="space-y-3">
                  <Alert kind="error">
                    The server created the transaction but returned no way to
                    pay it (no checkout link, order, or sandbox simulation).
                    Nothing has been charged.
                  </Alert>
                  <div className="flex flex-wrap gap-2.5">
                    <Link href="/dashboard/billing" className="btn-ghost px-4 py-2.5">
                      View billing
                    </Link>
                    <button type="button" className="btn-ghost px-4 py-2.5" onClick={onClose}>
                      Close
                    </button>
                  </div>
                </div>
              )}
            </>
          )}
        </div>
      </div>
    </div>
  );
}
