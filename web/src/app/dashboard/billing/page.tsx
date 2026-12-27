"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import {
  Check,
  CreditCard,
  FlaskConical,
  LayoutTemplate,
  Loader2,
  Lock,
  Receipt,
  RefreshCw,
} from "lucide-react";
import {
  billingApi,
  getTemplates,
  type BillingOverview,
  type TemplateDto,
} from "@/lib/api";
import {
  entitlementActive,
  formatDate,
  formatMinor,
  humanize,
  isPendingStatus,
  isSuccessStatus,
  planLabel,
  statusBadgeClass,
  templateName,
} from "@/lib/billing";
import { isPremium, pricingLabel } from "@/lib/templates";
import { Alert, PageHeading, Spinner } from "@/components/ui";
import { CheckoutDialog } from "@/components/billing/checkout-dialog";
import {
  PaymentsNotConfiguredNotice,
  SandboxBanner,
} from "@/components/billing/notices";

/**
 * Billing (Phase 6): current plan/subscription with cancel-at-period-end,
 * template entitlements (permanent vs expiring), premium templates still
 * to buy/subscribe (with coupon entry in the checkout dialog), and the
 * transaction history. All amounts/statuses are server-reported; when no
 * provider is configured the page says so and disables purchasing.
 */

function StatusBadge({ status }: { status: string | null | undefined }) {
  return <span className={`badge ${statusBadgeClass(status)}`}>{humanize(status)}</span>;
}

export default function BillingPage() {
  const [billing, setBilling] = useState<BillingOverview | null>(null);
  const [templates, setTemplates] = useState<TemplateDto[]>([]);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [confirmingCancel, setConfirmingCancel] = useState(false);
  const [cancelling, setCancelling] = useState(false);
  const [simulatingId, setSimulatingId] = useState<string | null>(null);
  const [checkoutTemplate, setCheckoutTemplate] = useState<TemplateDto | null>(null);

  const load = useCallback(async (): Promise<BillingOverview | null> => {
    const [billingResult, templatesResult] = await Promise.allSettled([
      billingApi.get(),
      getTemplates(),
    ]);
    if (templatesResult.status === "fulfilled") {
      setTemplates([...templatesResult.value].sort((a, b) => a.sortOrder - b.sortOrder));
    }
    if (billingResult.status === "fulfilled") {
      setBilling(billingResult.value);
      setLoadError(null);
      return billingResult.value;
    }
    setLoadError(
      "Could not load your billing information. If the backend is still starting up, retry in a moment — no payment state has changed.",
    );
    return null;
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const subscription = billing?.subscription ?? null;
  const subscriptionActive =
    subscription !== null && isSuccessStatus(subscription.status);
  const premiumTemplates = templates.filter(isPremium);
  const ownedKeys = new Set(
    (billing?.entitlements ?? []).filter(entitlementActive).map((e) => e.templateKey),
  );

  async function cancelSubscription() {
    setCancelling(true);
    setActionError(null);
    setNotice(null);
    try {
      const updated = await billingApi.cancelSubscription();
      setBilling((prev) => (prev ? { ...prev, subscription: updated } : prev));
      setConfirmingCancel(false);
      const until = formatDate(updated.currentPeriodEnd);
      setNotice(
        updated.cancelAtPeriodEnd
          ? `Subscription will cancel at the end of the current period${until ? ` (${until})` : ""}. Subscription templates stay unlocked until then, and you will not be charged again.`
          : "Subscription cancelled. Subscription templates are locked again; anything you bought one-time stays yours.",
      );
      void load();
    } catch (err) {
      setActionError(
        err instanceof Error
          ? err.message
          : "Could not cancel the subscription. Please retry — you have not been charged for trying.",
      );
    } finally {
      setCancelling(false);
    }
  }

  async function simulatePending(transactionId: number | string) {
    setSimulatingId(String(transactionId));
    setActionError(null);
    setNotice(null);
    try {
      const overview = await billingApi.simulate(transactionId);
      setBilling(overview);
      const refreshed = await load();
      const granted =
        overview.entitlements.some(entitlementActive) ||
        (refreshed?.entitlements.some(entitlementActive) ?? false);
      if (granted) {
        setNotice("Sandbox payment simulated — the entitlement has been granted.");
      } else {
        setNotice(
          "Simulation sent. If the entitlement does not appear below, refresh in a moment.",
        );
      }
    } catch (err) {
      setActionError(
        err instanceof Error ? err.message : "Simulation failed. Please retry.",
      );
    } finally {
      setSimulatingId(null);
    }
  }

  /** After checkout completes: refresh and report whether access landed. */
  const refreshAfterPurchase = useCallback(
    async (templateKey: string): Promise<boolean> => {
      const refreshed = await load();
      return (
        refreshed?.entitlements.some(
          (e) => e.templateKey === templateKey && entitlementActive(e),
        ) ?? false
      );
    },
    [load],
  );

  return (
    <div className="space-y-8">
      <PageHeading
        eyebrow="Billing"
        title="Plan & purchases"
        description="Your subscription, the premium templates you own, and every transaction — exactly as the server recorded them."
      />

      {loadError && (
        <div className="space-y-3">
          <Alert kind="error">{loadError}</Alert>
          <button type="button" onClick={() => void load()} className="btn-ghost px-3.5 py-2">
            <RefreshCw size={15} aria-hidden /> Retry
          </button>
        </div>
      )}
      {notice && <Alert kind="success">{notice}</Alert>}
      {actionError && <Alert kind="error">{actionError}</Alert>}

      {!billing && !loadError ? (
        <Spinner label="Loading billing…" />
      ) : billing ? (
        <>
          {billing.sandbox && <SandboxBanner />}
          {!billing.providerConfigured && <PaymentsNotConfiguredNotice />}

          {/* ------------------------------------------------------ plan */}
          <section aria-labelledby="plan-heading" className="card p-6">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <p className="eyebrow">Current plan</p>
                <h2 id="plan-heading" className="mt-1.5 font-serif text-3xl tracking-tight">
                  {subscription ? planLabel(subscription.planKey) : "Free"}
                </h2>
              </div>
              {subscription ? (
                <StatusBadge status={subscription.status} />
              ) : (
                <span className="badge">No subscription</span>
              )}
            </div>

            {subscription ? (
              <div className="mt-4 space-y-4">
                <p className="text-sm leading-relaxed text-muted">
                  {subscriptionActive
                    ? "Subscription templates (such as Technical Engineer) are unlocked while this plan is active."
                    : "This subscription is not active, so subscription templates are locked. Templates bought one-time stay yours permanently."}
                  {formatDate(subscription.currentPeriodEnd) &&
                    (subscription.cancelAtPeriodEnd
                      ? ` Access runs until ${formatDate(subscription.currentPeriodEnd)}, then the plan ends and you will not be charged again.`
                      : subscriptionActive
                        ? ` Current period ends ${formatDate(subscription.currentPeriodEnd)}.`
                        : ` Last period ended ${formatDate(subscription.currentPeriodEnd)}.`)}
                </p>
                {subscriptionActive && !subscription.cancelAtPeriodEnd && (
                  confirmingCancel ? (
                    <div className="space-y-3 rounded border border-danger/40 bg-danger/10 px-4 py-3">
                      <p className="text-sm leading-relaxed">
                        Cancel the {planLabel(subscription.planKey)} subscription?
                        You keep access until{" "}
                        {formatDate(subscription.currentPeriodEnd) ?? "the end of the current period"},
                        then subscription templates lock again. One-time purchases
                        are unaffected.
                      </p>
                      <div className="flex flex-wrap gap-2.5">
                        <button
                          type="button"
                          className="btn-danger px-4 py-2.5"
                          disabled={cancelling}
                          onClick={() => void cancelSubscription()}
                        >
                          {cancelling && (
                            <Loader2 size={15} className="animate-spin" aria-hidden />
                          )}
                          {cancelling ? "Cancelling…" : "Yes, cancel at period end"}
                        </button>
                        <button
                          type="button"
                          className="btn-ghost px-4 py-2.5"
                          disabled={cancelling}
                          onClick={() => setConfirmingCancel(false)}
                        >
                          Keep subscription
                        </button>
                      </div>
                    </div>
                  ) : (
                    <button
                      type="button"
                      className="btn-ghost px-4 py-2.5"
                      onClick={() => setConfirmingCancel(true)}
                    >
                      Cancel subscription
                    </button>
                  )
                )}
                {subscription.cancelAtPeriodEnd && subscriptionActive && (
                  <p className="text-sm text-muted">
                    Cancellation is already scheduled — nothing more to do.
                  </p>
                )}
              </div>
            ) : (
              <p className="mt-4 text-sm leading-relaxed text-muted">
                You are on the free plan: three free templates, your public page
                at your username, and the contact inbox. Premium templates below
                can be bought one-time or unlocked with a Pro subscription.
              </p>
            )}
            {billing.provider && (
              <p className="mt-4 font-mono text-[11px] uppercase tracking-wider text-faint">
                Payment provider: {humanize(billing.provider)}
                {billing.sandbox ? " · sandbox" : ""}
              </p>
            )}
          </section>

          {/* ---------------------------------------------- entitlements */}
          <section aria-labelledby="entitlements-heading" className="card p-6">
            <h2 id="entitlements-heading" className="font-serif text-2xl tracking-tight">
              Templates you own
            </h2>
            {billing.entitlements.length === 0 ? (
              <div className="mt-4 space-y-3">
                <p className="text-sm leading-relaxed text-muted">
                  No premium templates yet. Anything you buy one-time is yours
                  permanently; subscription templates stay unlocked while the
                  plan is active.
                </p>
                <Link href="/dashboard/templates" className="btn-ghost px-4 py-2.5">
                  <LayoutTemplate size={15} aria-hidden /> Browse templates
                </Link>
              </div>
            ) : (
              <ul className="mt-4 divide-y divide-line">
                {billing.entitlements.map((entitlement) => {
                  const active = entitlementActive(entitlement);
                  const expires = formatDate(entitlement.expiresAt);
                  return (
                    <li
                      key={String(entitlement.id)}
                      className="flex flex-wrap items-center gap-x-4 gap-y-2 py-3.5"
                    >
                      <div className="min-w-0 flex-1">
                        <p className="font-medium">
                          {templateName(entitlement.templateKey, templates)}
                        </p>
                        <p className="mt-0.5 text-sm text-muted">
                          {humanize(entitlement.source)}
                          {formatDate(entitlement.grantedAt) &&
                            ` · granted ${formatDate(entitlement.grantedAt)}`}
                          {" · "}
                          {entitlement.expiresAt
                            ? active
                              ? `expires ${expires ?? "on the recorded date"}`
                              : `expired ${expires ?? ""}`.trim()
                            : "permanent"}
                        </p>
                      </div>
                      <StatusBadge status={active ? entitlement.status : "EXPIRED"} />
                      {active && (
                        <Link href="/dashboard/templates" className="btn-ghost px-3.5 py-2">
                          Apply
                        </Link>
                      )}
                    </li>
                  );
                })}
              </ul>
            )}
          </section>

          {/* ------------------------------------------- premium upsell */}
          {premiumTemplates.length > 0 && (
            <section aria-labelledby="premium-heading" className="card p-6">
              <h2 id="premium-heading" className="font-serif text-2xl tracking-tight">
                Premium templates
              </h2>
              <p className="mt-1.5 text-sm leading-relaxed text-muted">
                Preview either design with your own data before paying. Coupon
                codes are entered during checkout; the final amount is always
                confirmed by the server before payment.
              </p>
              <ul className="mt-5 grid gap-4 sm:grid-cols-2">
                {premiumTemplates.map((template) => {
                  const owned = ownedKeys.has(template.key) || template.entitled;
                  const isSubscriptionTemplate = template.pricingType === "SUBSCRIPTION";
                  return (
                    <li
                      key={template.key}
                      className="flex flex-col rounded-xl border border-line bg-bg p-5"
                    >
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="badge border-accent/40 bg-accent-soft text-accent">
                          {pricingLabel(template)}
                        </span>
                        {owned && (
                          <span className="badge border-success/40 bg-success/10 text-success">
                            <Check size={10} aria-hidden /> Owned
                          </span>
                        )}
                      </div>
                      <h3 className="mt-3 font-serif text-xl tracking-tight">
                        {template.name}
                      </h3>
                      <p className="mt-1.5 flex-1 text-sm leading-relaxed text-muted">
                        {template.description}
                      </p>
                      <div className="mt-4 flex flex-wrap gap-2.5">
                        {owned ? (
                          <Link href="/dashboard/templates" className="btn-primary px-4 py-2.5">
                            <Check size={15} aria-hidden /> Apply in Templates
                          </Link>
                        ) : (
                          <button
                            type="button"
                            className="btn-primary px-4 py-2.5"
                            disabled={!billing.providerConfigured}
                            aria-disabled={!billing.providerConfigured}
                            title={
                              billing.providerConfigured
                                ? undefined
                                : "Payments are not configured yet"
                            }
                            onClick={() => setCheckoutTemplate(template)}
                          >
                            {billing.providerConfigured ? (
                              <CreditCard size={15} aria-hidden />
                            ) : (
                              <Lock size={15} aria-hidden />
                            )}
                            {isSubscriptionTemplate
                              ? `Subscribe — ${pricingLabel(template)}`
                              : `Buy — ${pricingLabel(template)}`}
                          </button>
                        )}
                        <Link
                          href={`/dashboard/templates/preview?template=${encodeURIComponent(template.key)}`}
                          className="btn-ghost px-4 py-2.5"
                        >
                          Preview
                        </Link>
                      </div>
                      {!owned && !billing.providerConfigured && (
                        <p className="mt-3 text-xs leading-relaxed text-faint">
                          Disabled because payments are not configured yet — see
                          the notice above.
                        </p>
                      )}
                    </li>
                  );
                })}
              </ul>
            </section>
          )}

          {/* ---------------------------------------------- transactions */}
          <section aria-labelledby="transactions-heading" className="card p-6">
            <h2 id="transactions-heading" className="font-serif text-2xl tracking-tight">
              Transaction history
            </h2>
            {billing.transactions.length === 0 ? (
              <p className="mt-4 flex items-start gap-2.5 text-sm leading-relaxed text-muted">
                <Receipt size={16} aria-hidden className="mt-0.5 shrink-0 text-faint" />
                No transactions yet. Purchases, subscription charges, and
                sandbox simulations will be listed here with their server-side
                status.
              </p>
            ) : (
              <div className="mt-4 overflow-x-auto">
                <table className="w-full min-w-[560px] text-left text-sm">
                  <thead>
                    <tr className="border-b border-line font-mono text-[11px] uppercase tracking-wider text-faint">
                      <th scope="col" className="py-2.5 pr-4 font-medium">Date</th>
                      <th scope="col" className="py-2.5 pr-4 font-medium">Item</th>
                      <th scope="col" className="py-2.5 pr-4 font-medium">Amount</th>
                      <th scope="col" className="py-2.5 pr-4 font-medium">Provider</th>
                      <th scope="col" className="py-2.5 pr-4 font-medium">Status</th>
                      {billing.sandbox && (
                        <th scope="col" className="py-2.5 font-medium">
                          <span className="sr-only">Sandbox actions</span>
                        </th>
                      )}
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-line">
                    {billing.transactions.map((transaction) => (
                      <tr key={String(transaction.id)}>
                        <td className="whitespace-nowrap py-3 pr-4 text-muted">
                          {formatDate(transaction.createdAt) ?? "—"}
                        </td>
                        <td className="py-3 pr-4">
                          <span className="font-medium">
                            {transaction.templateKey
                              ? templateName(transaction.templateKey, templates)
                              : transaction.planKey
                                ? `${planLabel(transaction.planKey)} subscription`
                                : humanize(transaction.purpose)}
                          </span>
                          <span className="block font-mono text-[11px] text-faint">
                            #{String(transaction.id)} · {humanize(transaction.purpose)}
                          </span>
                        </td>
                        <td className="whitespace-nowrap py-3 pr-4 font-medium">
                          {formatMinor(transaction.amountMinor, transaction.currency)}
                        </td>
                        <td className="whitespace-nowrap py-3 pr-4 text-muted">
                          {transaction.provider ? humanize(transaction.provider) : "—"}
                        </td>
                        <td className="whitespace-nowrap py-3 pr-4">
                          <StatusBadge status={transaction.status} />
                        </td>
                        {billing.sandbox && (
                          <td className="whitespace-nowrap py-3">
                            {isPendingStatus(transaction.status) && (
                              <button
                                type="button"
                                className="btn-ghost px-3 py-1.5 text-xs"
                                disabled={simulatingId !== null}
                                onClick={() => void simulatePending(transaction.id)}
                              >
                                {simulatingId === String(transaction.id) ? (
                                  <Loader2 size={13} className="animate-spin" aria-hidden />
                                ) : (
                                  <FlaskConical size={13} aria-hidden />
                                )}
                                Simulate
                              </button>
                            )}
                          </td>
                        )}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      ) : null}

      {checkoutTemplate && billing && (
        <CheckoutDialog
          template={checkoutTemplate}
          sandbox={billing.sandbox}
          provider={billing.provider ?? null}
          onClose={() => setCheckoutTemplate(null)}
          onPurchased={() => refreshAfterPurchase(checkoutTemplate.key)}
        />
      )}
    </div>
  );
}
