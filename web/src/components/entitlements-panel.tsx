"use client";

/**
 * VEYRA Phase 5 — entitlements display on the billing page
 * (GET /api/v1/me/entitlements). Fetched independently of the billing
 * overview so a failure here never hides plans/checkout; the error
 * is shown honestly with a retry. Limits render a usage bar only
 * when the API actually returns limit/used numbers.
 */
import { useCallback, useEffect, useState } from "react";
import { KeyRound } from "lucide-react";
import {
  entitlementsApi,
  type EntitlementsSummary,
  type FeatureEntitlement,
} from "@/lib/api";
import { formatDate, humanize, statusBadgeClass } from "@/lib/billing";
import { Alert, Spinner } from "@/components/ui";

function UsageBar({ entitlement }: { entitlement: FeatureEntitlement }) {
  const { limit, used, remaining } = entitlement;
  if (limit === undefined && used === undefined && remaining === undefined) {
    return null;
  }
  const percent =
    limit !== undefined && limit > 0 && used !== undefined
      ? Math.min(100, Math.round((used / limit) * 100))
      : null;
  return (
    <div className="mt-2.5">
      <p className="text-xs text-slate-400">
        {used !== undefined && limit !== undefined
          ? `${used.toLocaleString()} of ${limit.toLocaleString()} used`
          : limit !== undefined
            ? `Limit: ${limit.toLocaleString()}`
            : used !== undefined
              ? `${used.toLocaleString()} used`
              : ""}
        {remaining !== undefined && (
          <span className="text-slate-500">
            {" "}· {remaining.toLocaleString()} remaining
          </span>
        )}
      </p>
      {percent !== null && (
        <div
          className="mt-1.5 h-1.5 overflow-hidden rounded-full bg-[#232938]"
          role="progressbar"
          aria-valuenow={percent}
          aria-valuemin={0}
          aria-valuemax={100}
          aria-label={`${entitlement.label} usage`}
        >
          <div
            className={`h-full rounded-full ${percent >= 90 ? "bg-rose-400" : "bg-[#007A74]"}`}
            style={{ width: `${percent}%` }}
          />
        </div>
      )}
    </div>
  );
}

export function EntitlementsPanel() {
  const [summary, setSummary] = useState<EntitlementsSummary | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setError(null);
    try {
      setSummary(await entitlementsApi.get());
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not load entitlements.");
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <section
      aria-label="Your entitlements"
      className="rounded-2xl border border-[#232938] bg-[#12121f] p-5"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="flex items-center gap-2 text-sm font-semibold text-slate-100">
          <KeyRound size={16} aria-hidden /> Your entitlements
        </h2>
        {summary?.plan && (
          <span className="rounded-full border border-[#007A74]/30 bg-[#007A74]/10 px-2.5 py-0.5 text-[11px] font-semibold text-accent">
            {humanize(summary.plan)} plan
          </span>
        )}
      </div>
      <p className="mt-1 text-sm text-slate-400">
        Features and limits currently active on your account.
      </p>

      <div className="mt-4">
        {error ? (
          <div className="space-y-3">
            <Alert kind="error">{error}</Alert>
            <button
              type="button"
              onClick={() => void load()}
              className="rounded-lg border border-[#232938] bg-[#1f2430] px-3 py-2 text-sm text-slate-200 transition-colors hover:border-[#007A74]/40"
            >
              Retry
            </button>
          </div>
        ) : !summary ? (
          <Spinner label="Loading entitlements…" />
        ) : summary.items.length === 0 ? (
          <p className="text-sm text-slate-500">
            No entitlements on your account yet — Free features are always
            available, and Premium adds higher limits.
          </p>
        ) : (
          <ul className="grid gap-3 sm:grid-cols-2">
            {summary.items.map((entitlement) => (
              <li
                key={entitlement.key}
                className="rounded-xl border border-[#232938] bg-[#0f0f1a] p-4"
              >
                <div className="flex items-start justify-between gap-2">
                  <p className="min-w-0 font-medium text-slate-100">
                    {entitlement.label}
                  </p>
                  {entitlement.status && (
                    <span
                      className={`shrink-0 rounded-full border px-2 py-0.5 text-[11px] font-semibold ${statusBadgeClass(entitlement.status) || "border-[#232938] text-slate-400"}`}
                    >
                      {humanize(entitlement.status)}
                    </span>
                  )}
                </div>
                {entitlement.description && (
                  <p className="mt-1 text-sm leading-relaxed text-slate-400">
                    {entitlement.description}
                  </p>
                )}
                <UsageBar entitlement={entitlement} />
                {(entitlement.source || entitlement.expiresAt || entitlement.grantedAt) && (
                  <p className="mt-2.5 text-xs text-slate-500">
                    {[
                      entitlement.source ? humanize(entitlement.source) : null,
                      entitlement.grantedAt
                        ? `granted ${formatDate(entitlement.grantedAt) ?? ""}`.trim()
                        : null,
                      entitlement.expiresAt
                        ? `expires ${formatDate(entitlement.expiresAt) ?? ""}`.trim()
                        : null,
                    ]
                      .filter(Boolean)
                      .join(" · ")}
                  </p>
                )}
              </li>
            ))}
          </ul>
        )}
      </div>
    </section>
  );
}
