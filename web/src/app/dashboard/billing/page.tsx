"use client";

import { useCallback, useEffect, useState } from "react";
import { brand } from "@/lib/brand";
import {
  BadgeCheck,
  Check,
  CreditCard,
  Crown,
  FlaskConical,
  Loader2,
  ReceiptText,
  XCircle,
} from "lucide-react";
import {
  ApiError,
  PRO_PLAN_KEY,
  billingApi,
  type BillingOverview,
  type CheckoutResult,
} from "@/lib/api";
import { formatDate, formatMinor, humanize, isSuccessStatus, planLabel } from "@/lib/billing";
import { Alert, PageHeading, Spinner } from "@/components/ui";
import { EntitlementsPanel } from "@/components/entitlements-panel";

/**
 * Phase 15 — Premium (user: "make premium that through user pay me").
 * Restores the billing surface on the existing Phase 6 billing APIs:
 * Free vs Premium comparison, current plan, upgrade checkout through
 * the server provider abstraction (sandbox in dev, Razorpay/Stripe
 * when keys are configured), subscription cancel, transactions.
 * Honest states only: no provider configured = payments not live
 * yet, nothing charged; checkout amount is always the
 * server-returned amountMinor, never computed client-side.
 */

interface RazorpayOptions {
  key: string;
  amount: number;
  currency: string;
  name: string;
  description: string;
  order_id?: string;
  subscription_id?: string;
  handler: () => void;
  modal?: { ondismiss?: () => void };
}

declare global {
  interface Window {
    Razorpay?: new (options: RazorpayOptions) => { open: () => void };
  }
}

/** Load Razorpay Checkout.js once (only when a Razorpay checkout starts). */
function loadRazorpayScript(): Promise<boolean> {
  if (window.Razorpay) return Promise.resolve(true);
  return new Promise((resolve) => {
    const script = document.createElement("script");
    script.src = "https://checkout.razorpay.com/v1/checkout.js";
    script.onload = () => resolve(!!window.Razorpay);
    script.onerror = () => resolve(false);
    document.body.appendChild(script);
  });
}

const FREE_FEATURES = [
  "Full portfolio admin panel (clone)",
  "Public page at /u/username",
  "Text posts — always free, unlimited",
  "1 portfolio · AI 100/month",
  "Organization up to 5 members · 10 business products",
  "Notifications, contact inbox, analytics",
  "Ask AI agent on your public page",
  "Image upload — Coming soon",
];

const PREMIUM_FEATURES = [
  "Everything in Free",
  "GIF posts",
  "5 portfolios · AI 1,000/month",
  "Organization up to 50 members · 100 business products",
  "Growth, Customers and Tasks modules — Coming soon",
  `Support ${brand.name} development`,
];

export default function BillingPage() {
  const [overview, setOverview] = useState<BillingOverview | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [coupon, setCoupon] = useState("");
  const [busy, setBusy] = useState<"checkout" | "simulate" | "cancel" | null>(null);
  const [checkout, setCheckout] = useState<CheckoutResult | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      setOverview(await billingApi.get());
      setLoadError(null);
    } catch (e) {
      setLoadError(e instanceof Error ? e.message : "Could not load billing.");
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const subscription = overview?.subscription ?? null;
  const isPremium =
    !!subscription && ["ACTIVE", "TRIALING", "PAST_DUE"].includes(subscription.status.toUpperCase());
  const paymentsLive = !!overview?.providerConfigured;

  async function upgrade() {
    setBusy("checkout");
    setError(null);
    setNotice(null);
    try {
      const result = await billingApi.checkout({
        planKey: PRO_PLAN_KEY,
        ...(coupon.trim() ? { couponCode: coupon.trim() } : {}),
      });
      setCheckout(result);
      if (isSuccessStatus(result.status)) {
        await load();
        setNotice("Premium is active on your account.");
      } else if (result.checkout?.checkoutUrl) {
        window.location.assign(result.checkout.checkoutUrl);
      } else if (result.checkout?.keyId && result.checkout?.providerOrderId) {
        // Razorpay: open Checkout.js with the server-created order /
        // subscription. Activation still happens only via the verified
        // webhook — the handler just refreshes the overview.
        const ready = await loadRazorpayScript();
        if (!ready || !window.Razorpay) {
          setError(
            "Could not load Razorpay checkout. Check your connection and try again — nothing was charged.",
          );
          return;
        }
        const providerOrderId = result.checkout.providerOrderId;
        const razorpay = new window.Razorpay({
          key: result.checkout.keyId,
          amount: result.amountMinor,
          currency: result.currency,
          name: `${brand.name} Premium`,
          description: "Premium plan",
          ...(providerOrderId.startsWith("sub_")
            ? { subscription_id: providerOrderId }
            : { order_id: providerOrderId }),
          handler: () => {
            setNotice(
              "Payment submitted. Premium activates as soon as Razorpay confirms it — refresh in a few seconds if it does not show yet.",
            );
            void load();
          },
          modal: {
            ondismiss: () =>
              setNotice("Checkout closed. Nothing was charged."),
          },
        });
        razorpay.open();
      }
    } catch (err) {
      if (err instanceof ApiError && err.code === "PAYMENTS_NOT_CONFIGURED") {
        setError("Payments are not live yet, so checkout cannot start. Nothing was charged.");
      } else if (
        err instanceof ApiError &&
        (err.code === "ALREADY_ENTITLED" || err.status === 409)
      ) {
        setError("You already have Premium on this account.");
        await load();
      } else {
        setError(
          err instanceof Error ? err.message : "Checkout could not start. Nothing was charged.",
        );
      }
    } finally {
      setBusy(null);
    }
  }

  async function simulate() {
    if (!checkout) return;
    setBusy("simulate");
    setError(null);
    try {
      setOverview(await billingApi.simulate(checkout.transactionId));
      setCheckout(null);
      setNotice("Sandbox payment completed — Premium is active (test mode, no real charge).");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Sandbox simulation failed.");
    } finally {
      setBusy(null);
    }
  }

  async function cancel() {
    if (!window.confirm("Cancel Premium at the end of the current period?")) return;
    setBusy("cancel");
    setError(null);
    try {
      await billingApi.cancelSubscription();
      await load();
      setNotice("Premium will end at the current period end. You keep access until then.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not cancel the subscription.");
    } finally {
      setBusy(null);
    }
  }

  return (
    <div className="space-y-6">
      <PageHeading
        eyebrow="Account"
        title="Premium"
        description="Free core portfolio forever. Premium unlocks higher AI limits and the upcoming business modules."
      />

      {loadError && (
        <div className="space-y-3">
          <Alert kind="error">{loadError}</Alert>
          <button
            type="button"
            onClick={() => void load()}
            className="rounded-lg border border-[#232938] bg-[#1f2430] px-3 py-2 text-sm text-slate-200 transition-colors hover:border-[#007A74]/40"
          >
            Retry
          </button>
        </div>
      )}
      {error && <Alert kind="error">{error}</Alert>}
      {notice && <Alert kind="success">{notice}</Alert>}

      <EntitlementsPanel />

      {!overview && !loadError ? (
        <Spinner label="Loading billing…" />
      ) : overview ? (
        <>
          {overview.sandbox && (
            <div className="flex items-start gap-2 rounded-xl border border-amber-500/30 bg-amber-500/10 px-4 py-3 text-sm text-amber-300">
              <FlaskConical size={16} className="mt-0.5 shrink-0" aria-hidden />
              <p>Sandbox mode: payments are simulated for testing. No real money moves.</p>
            </div>
          )}
          {!paymentsLive && (
            <div className="rounded-xl border border-[#232938] bg-[#12121f] px-4 py-3 text-sm text-slate-400">
              Payments are not live yet — Premium checkout will open here as soon as the
              payment provider is configured. Your free portfolio is unaffected.
            </div>
          )}

          <div className="grid gap-4 md:grid-cols-2">
            <section
              aria-label="Free plan"
              className={`rounded-2xl border bg-[#12121f] p-5 ${
                isPremium ? "border-[#232938]" : "border-[#007A74]/40"
              }`}
            >
              <div className="flex items-center justify-between">
                <h2 className="text-base font-semibold text-slate-100">Free</h2>
                {!isPremium && (
                  <span className="rounded-full border border-[#007A74]/30 bg-[#007A74]/10 px-2 py-0.5 text-[11px] font-semibold text-accent">
                    Current plan
                  </span>
                )}
              </div>
              <p className="mt-2 text-2xl font-bold text-slate-50">
                ₹0<span className="text-sm font-normal text-slate-500"> / forever</span>
              </p>
              <ul className="mt-4 space-y-2 text-sm text-slate-300">
                {FREE_FEATURES.map((f) => (
                  <li key={f} className="flex gap-2">
                    <Check size={15} className="mt-0.5 shrink-0 text-emerald-400" aria-hidden />
                    {f}
                  </li>
                ))}
              </ul>
            </section>

            <section
              aria-label="Premium plan"
              className={`rounded-2xl border bg-[#12121f] p-5 ${
                isPremium ? "border-amber-400/50" : "border-[#232938]"
              }`}
            >
              <div className="flex items-center justify-between">
                <h2 className="flex items-center gap-2 text-base font-semibold text-slate-100">
                  <Crown size={17} className="text-amber-400" aria-hidden /> Premium
                </h2>
                {isPremium && (
                  <span className="flex items-center gap-1 rounded-full border border-amber-400/40 bg-amber-400/10 px-2 py-0.5 text-[11px] font-semibold text-amber-300">
                    <BadgeCheck size={12} aria-hidden /> Active
                  </span>
                )}
              </div>
              <p className="mt-2 text-2xl font-bold text-slate-50">
                ₹199<span className="text-sm font-normal text-slate-500"> / month</span>
              </p>
              <ul className="mt-4 space-y-2 text-sm text-slate-300">
                {PREMIUM_FEATURES.map((f) => (
                  <li key={f} className="flex gap-2">
                    <Check size={15} className="mt-0.5 shrink-0 text-amber-400" aria-hidden />
                    {f}
                  </li>
                ))}
              </ul>

              {isPremium && subscription ? (
                <div className="mt-5 space-y-3 text-sm text-slate-400">
                  <p>
                    {planLabel(subscription.planKey)} · {humanize(subscription.status)}
                    {subscription.currentPeriodEnd &&
                      ` · ${subscription.cancelAtPeriodEnd ? "ends" : "renews"} ${
                        formatDate(subscription.currentPeriodEnd) ?? ""
                      }`}
                  </p>
                  {!subscription.cancelAtPeriodEnd && (
                    <button
                      type="button"
                      onClick={() => void cancel()}
                      disabled={busy !== null}
                      className="flex items-center gap-1.5 rounded-lg border border-[#232938] bg-[#1f2430] px-3 py-2 text-sm text-slate-300 transition-colors hover:border-rose-500/40 hover:text-rose-300 disabled:opacity-50"
                    >
                      <XCircle size={15} aria-hidden />
                      {busy === "cancel" ? "Cancelling…" : "Cancel at period end"}
                    </button>
                  )}
                </div>
              ) : (
                <div className="mt-5 space-y-3">
                  <label className="block text-xs font-medium text-slate-400">
                    Coupon code (optional)
                    <input
                      value={coupon}
                      onChange={(e) => setCoupon(e.target.value)}
                      placeholder="e.g. LAUNCH50"
                      className="mt-1 w-full rounded-lg border border-[#232938] bg-[#0f0f1a] px-3 py-2 text-sm text-slate-100 outline-none transition-colors placeholder:text-slate-600 focus:border-[#007A74]"
                    />
                  </label>
                  <button
                    type="button"
                    onClick={() => void upgrade()}
                    disabled={busy !== null || !paymentsLive}
                    className="flex w-full items-center justify-center gap-2 rounded-lg bg-[#007A74] px-4 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-[#005F59] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#007A74] disabled:cursor-not-allowed disabled:opacity-50"
                  >
                    {busy === "checkout" ? (
                      <Loader2 size={16} className="animate-spin" aria-hidden />
                    ) : (
                      <CreditCard size={16} aria-hidden />
                    )}
                    {paymentsLive ? "Upgrade to Premium" : "Checkout opening soon"}
                  </button>
                  <p className="text-xs text-slate-500">
                    Secure checkout via{" "}
                    {overview.provider ? humanize(overview.provider) : "our payment provider"}.
                    The final amount is confirmed by the server before you pay. Cancel anytime.
                  </p>
                </div>
              )}
            </section>
          </div>

          {checkout && !isSuccessStatus(checkout.status) && (
            <section
              aria-label="Checkout"
              className="rounded-2xl border border-[#007A74]/30 bg-[#12121f] p-5 text-sm text-slate-300"
            >
              <h2 className="font-semibold text-slate-100">Checkout created</h2>
              <p className="mt-1">
                Amount:{" "}
                <strong className="text-slate-50">
                  {formatMinor(checkout.amountMinor, checkout.currency)}
                </strong>{" "}
                · Status: {humanize(checkout.status)}
              </p>
              {checkout.sandbox ? (
                <button
                  type="button"
                  onClick={() => void simulate()}
                  disabled={busy !== null}
                  className="mt-3 flex items-center gap-2 rounded-lg bg-[#007A74] px-4 py-2 font-semibold text-white transition-colors hover:bg-[#005F59] disabled:opacity-50"
                >
                  {busy === "simulate" && (
                    <Loader2 size={15} className="animate-spin" aria-hidden />
                  )}
                  Simulate payment (sandbox)
                </button>
              ) : checkout.checkout?.checkoutUrl ? (
                <p className="mt-2 text-slate-400">Redirecting to secure checkout…</p>
              ) : checkout.checkout?.keyId ? (
                <p className="mt-2 text-slate-400">
                  Complete payment in the Razorpay window to activate Premium —
                  activation happens only after Razorpay confirms payment.
                </p>
              ) : (
                <p className="mt-2 text-slate-400">
                  Your order is created. Complete payment with the provider to activate
                  Premium — activation happens only after the provider confirms payment.
                </p>
              )}
            </section>
          )}

          <section
            aria-label="Billing history"
            className="rounded-2xl border border-[#232938] bg-[#12121f] p-5"
          >
            <h2 className="flex items-center gap-2 text-sm font-semibold text-slate-100">
              <ReceiptText size={16} aria-hidden /> Billing history
            </h2>
            {overview.transactions.length === 0 ? (
              <p className="mt-3 text-sm text-slate-500">No payments yet.</p>
            ) : (
              <div className="mt-3 overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead>
                    <tr className="border-b border-[#232938] text-xs uppercase tracking-wide text-slate-500">
                      <th className="py-2 pr-4 font-medium">Date</th>
                      <th className="py-2 pr-4 font-medium">Item</th>
                      <th className="py-2 pr-4 font-medium">Amount</th>
                      <th className="py-2 pr-4 font-medium">Status</th>
                      <th className="py-2 font-medium">Provider</th>
                    </tr>
                  </thead>
                  <tbody>
                    {overview.transactions.map((t) => (
                      <tr
                        key={String(t.id)}
                        className="border-b border-[#1c2130] text-slate-300 last:border-0"
                      >
                        <td className="py-2 pr-4">{formatDate(t.createdAt) ?? "—"}</td>
                        <td className="py-2 pr-4">
                          {planLabel(t.planKey) !== "Free"
                            ? `${planLabel(t.planKey)} plan`
                            : humanize(t.purpose)}
                        </td>
                        <td className="py-2 pr-4">{formatMinor(t.amountMinor, t.currency)}</td>
                        <td className="py-2 pr-4">{humanize(t.status)}</td>
                        <td className="py-2">{t.provider ? humanize(t.provider) : "—"}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      ) : null}
    </div>
  );
}
