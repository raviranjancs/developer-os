"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { Check, CreditCard, Eye, Loader2, Lock, RefreshCw } from "lucide-react";
import {
  ApiError,
  billingApi,
  getMyTemplate,
  getTemplates,
  portfolioApi,
  selectTemplate,
  type BillingOverview,
  type TemplateDto,
} from "@/lib/api";
import { entitlementActive } from "@/lib/billing";
import {
  FALLBACK_TEMPLATES,
  isPremium,
  pickerTheme,
  pricingLabel,
  type AccentKey,
  type ModeKey,
} from "@/lib/templates";
import { Alert, PageHeading, Spinner } from "@/components/ui";
import { ThemePicker } from "@/components/templates/theme-picker";
import { CheckoutDialog } from "@/components/billing/checkout-dialog";
import {
  PaymentsNotConfiguredNotice,
  SandboxBanner,
} from "@/components/billing/notices";

/**
 * Template gallery (Phases 5–6). Lists published templates, previews any
 * of them with the owner's own draft data, and applies free/entitled
 * ones with the chosen accent + mode. Premium templates without an
 * entitlement offer Buy (one-time) / Subscribe via the billing checkout;
 * when no payment provider is configured — or billing state cannot be
 * loaded — those buttons are disabled with the reason stated, never
 * faked. If the templates API is unreachable the seeded catalogue is
 * shown with a clear notice and a retry.
 */

/** Small abstract specimen per template, drawn with divs (no images). */
function Specimen({ templateKey }: { templateKey: string }) {
  const bar = (w: string, cls = "bg-line") => (
    <div aria-hidden className={`h-1.5 rounded-full ${cls}`} style={{ width: w }} />
  );
  switch (templateKey) {
    case "minimal-developer":
      return (
        <div aria-hidden className="space-y-2.5 px-8 py-6 font-mono">
          <p className="text-[10px] text-faint">~/you</p>
          <p className="font-sans text-lg font-semibold tracking-tight">Your Name</p>
          {bar("70%")}
          {bar("55%")}
          <p className="pt-2 text-[10px] uppercase tracking-wider text-accent">01 / projects</p>
          {bar("80%")}
        </div>
      );
    case "editorial":
      return (
        <div aria-hidden className="space-y-2 px-6 py-6 text-center">
          <p className="border-y-2 border-double border-ink py-1 font-mono text-[9px] uppercase tracking-[0.3em] text-muted">
            The Portfolio
          </p>
          <p className="font-serif text-2xl leading-tight">Your Name</p>
          <p className="font-serif text-sm italic text-accent">your headline, in italic</p>
          <div className="flex justify-center gap-2 pt-1">
            <span className="font-serif text-xl leading-none text-accent">A</span>
            <span className="space-y-1.5 pt-1">{bar("90px")}{bar("70px")}</span>
          </div>
        </div>
      );
    case "technical-engineer":
      return (
        <div aria-hidden className="space-y-2 px-5 py-5 font-mono">
          <p className="text-[10px] uppercase tracking-wider text-faint">
            profile<span className="text-accent">://</span>you
          </p>
          <p className="font-sans text-lg font-bold uppercase tracking-tight">Your Name</p>
          <div className="grid grid-cols-3 gap-px border border-line bg-line">
            {["92%", "85%", "78%"].map((v) => (
              <span key={v} className="bg-surface px-2 py-1.5 text-[10px] text-accent">
                {v}
              </span>
            ))}
          </div>
          <p className="text-[10px] uppercase tracking-wider text-faint">[01] projects · 04 entries</p>
        </div>
      );
    case "modern-professional":
      return (
        <div aria-hidden className="space-y-2.5 px-6 py-6">
          <div className="flex items-center gap-3">
            <span className="h-9 w-9 rounded-lg bg-accent-soft" />
            <span className="space-y-1.5">
              <span className="block font-sans text-base font-bold tracking-tight">Your Name</span>
              {bar("90px", "bg-accent/50")}
            </span>
          </div>
          <span className="block h-1 w-8 rounded-full bg-accent" />
          <div className="grid grid-cols-2 gap-2">
            <span className="space-y-1.5 rounded-lg border border-line p-2">{bar("80%")}{bar("60%")}</span>
            <span className="space-y-1.5 rounded-lg border border-line p-2">{bar("75%")}{bar("55%")}</span>
          </div>
        </div>
      );
    case "oneaios-developer":
      return (
        <div aria-hidden className="space-y-2 bg-[#10121a] px-5 py-5 font-mono">
          <p className="text-[10px] text-sky-400">$ whoami · @you</p>
          <p className="font-heading text-lg font-bold tracking-tight text-slate-50">Your Name</p>
          <div className="grid grid-cols-3 gap-1.5">
            {["01 Identity", "02 Tech", "03 Status"].map((v) => (
              <span key={v} className="rounded border border-[#232938] bg-[#161924] px-1.5 py-1 text-[9px] uppercase tracking-wider text-slate-300">{v}</span>
            ))}
          </div>
          <p className="text-[10px] uppercase tracking-wider text-slate-500">Featured Projects</p>
        </div>
      );
    case "showcase-default":
    default:
      return (
        <div aria-hidden className="space-y-2.5 px-6 py-6">
          <p className="eyebrow">Showcase</p>
          <p className="font-serif text-2xl leading-tight tracking-tight">Your Name</p>
          <p className="font-serif italic text-accent">your headline</p>
          {bar("85%")}
          {bar("65%")}
        </div>
      );
  }
}

export default function TemplatesPage() {
  const [templates, setTemplates] = useState<TemplateDto[] | null>(null);
  const [usingFallback, setUsingFallback] = useState(false);
  const [selectedKey, setSelectedKey] = useState<string | null>(null);
  const [savedTheme, setSavedTheme] = useState<{ accent: AccentKey; mode: ModeKey } | null>(null);
  const [accent, setAccent] = useState<AccentKey>("ink");
  const [mode, setMode] = useState<ModeKey>("auto");
  const [published, setPublished] = useState<boolean | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [applyingKey, setApplyingKey] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [billing, setBilling] = useState<BillingOverview | null>(null);
  const [billingLoaded, setBillingLoaded] = useState(false);
  const [checkoutTemplate, setCheckoutTemplate] = useState<TemplateDto | null>(null);

  const load = useCallback(async (): Promise<BillingOverview | null> => {
    setLoadError(null);
    const [listResult, mineResult, statusResult, billingResult] =
      await Promise.allSettled([
        getTemplates(),
        getMyTemplate(),
        portfolioApi.status(),
        billingApi.get(),
      ]);

    let freshBilling: BillingOverview | null = null;
    if (billingResult.status === "fulfilled") {
      freshBilling = billingResult.value;
      setBilling(freshBilling);
    }
    setBillingLoaded(true);

    let mineKey: string | null = null;
    if (mineResult.status === "fulfilled") {
      mineKey = mineResult.value.template.key;
      setSelectedKey(mineKey);
      const theme = pickerTheme(mineResult.value.themeOptions);
      setSavedTheme(theme);
      setAccent(theme.accent);
      setMode(theme.mode);
    }

    if (listResult.status === "fulfilled" && listResult.value.length > 0) {
      setTemplates(
        [...listResult.value].sort((a, b) => a.sortOrder - b.sortOrder),
      );
      setUsingFallback(false);
      const selected = listResult.value.find((t) => t.selected);
      if (selected && !mineKey) setSelectedKey(selected.key);
    } else {
      // API unreachable: honest seeded catalogue, nothing marked selected
      // or entitled beyond what /me/template actually told us.
      setTemplates(
        FALLBACK_TEMPLATES.map((t) => ({ ...t, selected: t.key === mineKey })),
      );
      setUsingFallback(true);
      if (mineResult.status === "rejected") {
        setLoadError(
          "Could not reach the Shilp API, so your current selection could not be loaded. Showing the template catalogue — retry once the backend is back.",
        );
      }
    }

    if (statusResult.status === "fulfilled") {
      setPublished(statusResult.value.status === "PUBLISHED");
    }
    return freshBilling;
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const themeChanged =
    savedTheme !== null && (savedTheme.accent !== accent || savedTheme.mode !== mode);

  async function apply(template: TemplateDto) {
    setApplyingKey(template.key);
    setSuccess(null);
    setActionError(null);
    try {
      const result = await selectTemplate(template.key, { accent, mode });
      setSelectedKey(result.template.key);
      const theme = pickerTheme(result.themeOptions);
      setSavedTheme(theme);
      setAccent(theme.accent);
      setMode(theme.mode);
      setTemplates((prev) =>
        prev?.map((t) => ({ ...t, selected: t.key === result.template.key })) ?? prev,
      );
      setSuccess(
        published
          ? `${result.template.name} applied with the ${theme.accent} accent. Your live page still shows the previous design — re-publish from Showcase to make this live.`
          : `${result.template.name} applied with the ${theme.accent} accent. It will go live the next time you publish.`,
      );
    } catch (err) {
      if (
        err instanceof ApiError &&
        (err.code === "TEMPLATE_ENTITLEMENT_REQUIRED" || err.status === 403)
      ) {
        setActionError(
          `${template.name} is a premium template and your account does not have it yet. Buy or subscribe from its card below, or preview it with your own data first.`,
        );
        void load();
      } else {
        setActionError(
          err instanceof Error ? err.message : "Could not apply that template. Please retry.",
        );
      }
    } finally {
      setApplyingKey(null);
    }
  }

  return (
    <div className="space-y-8">
      <PageHeading
        eyebrow="Templates"
        title="Choose your design"
        description="Same content, six designs. Preview any template with your own draft data, apply a free one, or buy/subscribe to a premium design — accent and mode travel with your selection."
      />

      {billing?.sandbox && <SandboxBanner />}
      {billingLoaded && billing && !billing.providerConfigured && (
        <PaymentsNotConfiguredNotice />
      )}
      {billingLoaded && !billing && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded border border-line bg-surface px-4 py-3 text-sm text-muted">
          <span>
            Billing status could not be loaded, so buying and subscribing are
            paused until it can be checked. Previewing and applying free
            templates still work.
          </span>
          <button type="button" onClick={() => void load()} className="btn-ghost px-3.5 py-2">
            <RefreshCw size={15} aria-hidden /> Retry
          </button>
        </div>
      )}

      {loadError && (
        <div className="space-y-3">
          <Alert kind="error">{loadError}</Alert>
          <button type="button" onClick={() => void load()} className="btn-ghost px-3.5 py-2">
            <RefreshCw size={15} aria-hidden /> Retry
          </button>
        </div>
      )}
      {usingFallback && !loadError && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded border border-line bg-surface px-4 py-3 text-sm text-muted">
          <span>
            The templates API could not be reached, so this is the seeded catalogue.
            Applying will work once the backend is back.
          </span>
          <button type="button" onClick={() => void load()} className="btn-ghost px-3.5 py-2">
            <RefreshCw size={15} aria-hidden /> Retry
          </button>
        </div>
      )}
      {success && (
        <div className="space-y-3">
          <Alert kind="success">{success}</Alert>
          {published && (
            <Link href="/dashboard/showcase" className="btn-ghost px-3.5 py-2">
              Go to Showcase to re-publish
            </Link>
          )}
        </div>
      )}
      {actionError && <Alert kind="error">{actionError}</Alert>}

      <section aria-labelledby="theme-heading" className="card p-6">
        <h2 id="theme-heading" className="font-serif text-2xl tracking-tight">
          Accent &amp; mode
        </h2>
        <p className="mt-1.5 text-sm leading-relaxed text-muted">
          Applied together with your template selection, and carried into previews.
          {themeChanged && selectedKey
            ? " You have unsaved theme changes — apply your current template again to save them."
            : ""}
        </p>
        <div className="mt-5">
          <ThemePicker accent={accent} mode={mode} onAccent={setAccent} onMode={setMode} />
        </div>
      </section>

      {!templates ? (
        <Spinner label="Loading templates…" />
      ) : (
        <ul className="grid gap-5 sm:grid-cols-2">
          {templates.map((template) => {
            const selected = template.key === selectedKey || template.selected;
            const locked = isPremium(template) && !template.entitled;
            const applying = applyingKey === template.key;
            return (
              <li
                key={template.key}
                className={`card flex flex-col overflow-hidden ${
                  selected ? "border-accent/60" : ""
                }`}
              >
                <div className="border-b border-line bg-bg">
                  <Specimen templateKey={template.key} />
                </div>
                <div className="flex flex-1 flex-col p-6">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="badge">{template.category}</span>
                    <span
                      className={`badge ${isPremium(template) ? "border-accent/40 bg-accent-soft text-accent" : ""}`}
                    >
                      {pricingLabel(template)}
                    </span>
                    <span className="badge">v{template.version}</span>
                    {selected && (
                      <span className="badge border-success/40 bg-success/10 text-success">
                        <Check size={10} aria-hidden /> Selected
                      </span>
                    )}
                    {isPremium(template) && template.entitled && !selected && (
                      <span className="badge border-success/40 bg-success/10 text-success">
                        <Check size={10} aria-hidden /> Owned
                      </span>
                    )}
                  </div>
                  <h3 className="mt-3 font-serif text-2xl leading-tight tracking-tight">
                    {template.name}
                  </h3>
                  <p className="mt-2 flex-1 text-sm leading-relaxed text-muted">
                    {template.description}
                  </p>

                  {locked && (
                    <p className="mt-4 flex items-start gap-2 rounded border border-line bg-bg px-3.5 py-3 text-sm leading-relaxed text-muted">
                      <Lock size={15} aria-hidden className="mt-0.5 shrink-0 text-accent" />
                      <span>
                        {template.pricingType === "SUBSCRIPTION"
                          ? "Premium — unlocked while your Pro subscription is active. Preview it with your own data before subscribing."
                          : "Premium — a one-time purchase, yours permanently. Preview it with your own data before buying."}
                        {billing && !billing.providerConfigured
                          ? " Payments are not configured yet, so checkout is disabled."
                          : !billing
                            ? " Checkout is paused until billing status loads."
                            : billing.sandbox
                              ? " Sandbox mode: checkout is simulated, no real money."
                              : ""}
                      </span>
                    </p>
                  )}

                  <div className="mt-5 flex flex-wrap items-center gap-2.5">
                    <Link
                      href={`/dashboard/templates/preview?template=${encodeURIComponent(template.key)}&accent=${accent}&mode=${mode}`}
                      className="btn-ghost px-4 py-2.5"
                    >
                      <Eye size={15} aria-hidden /> Preview
                    </Link>
                    {locked ? (
                      <button
                        type="button"
                        disabled={!billing?.providerConfigured}
                        aria-disabled={!billing?.providerConfigured}
                        title={
                          billing?.providerConfigured
                            ? undefined
                            : billing
                              ? "Payments are not configured yet"
                              : "Billing status unavailable"
                        }
                        onClick={() => setCheckoutTemplate(template)}
                        className="btn-primary px-4 py-2.5"
                      >
                        {billing?.providerConfigured ? (
                          <CreditCard size={15} aria-hidden />
                        ) : (
                          <Lock size={15} aria-hidden />
                        )}
                        {template.pricingType === "SUBSCRIPTION"
                          ? `Subscribe — ${pricingLabel(template)}`
                          : `Buy — ${pricingLabel(template)}`}
                      </button>
                    ) : selected && !themeChanged ? (
                      <button type="button" disabled className="btn-primary px-4 py-2.5">
                        <Check size={15} aria-hidden /> Selected
                      </button>
                    ) : (
                      <button
                        type="button"
                        disabled={applyingKey !== null}
                        onClick={() => void apply(template)}
                        className="btn-primary px-4 py-2.5"
                      >
                        {applying ? (
                          <Loader2 size={15} className="animate-spin" aria-hidden />
                        ) : (
                          <Check size={15} aria-hidden />
                        )}
                        {applying
                          ? "Applying…"
                          : selected
                            ? "Apply theme"
                            : "Apply template"}
                      </button>
                    )}
                  </div>
                </div>
              </li>
            );
          })}
        </ul>
      )}

      {checkoutTemplate && billing && (
        <CheckoutDialog
          template={checkoutTemplate}
          sandbox={billing.sandbox}
          provider={billing.provider ?? null}
          onClose={() => setCheckoutTemplate(null)}
          onPurchased={async () => {
            const refreshed = await load();
            return (
              refreshed?.entitlements.some(
                (e) => e.templateKey === checkoutTemplate.key && entitlementActive(e),
              ) ?? false
            );
          }}
          onApply={() => void apply(checkoutTemplate)}
        />
      )}
    </div>
  );
}
