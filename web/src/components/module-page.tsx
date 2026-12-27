"use client";

import { useEffect, useState, type ReactNode } from "react";
import Link from "next/link";
import { ArrowRight, type LucideIcon } from "lucide-react";
import {
  analyticsApi,
  portfolioApi,
  type AnalyticsOverview,
  type PublicPortfolio,
} from "@/lib/api";
import { Alert, PageHeading, Spinner } from "@/components/ui";

/**
 * Phase 9 extra dashboard modules (Activity, Writing, Lab, Research).
 *
 * These tabs exist beyond Showcase/admin so each future module has a
 * home. They only ever show real data from existing owner APIs
 * (analytics, draft preview) — where a module has no backend yet the
 * page says so plainly instead of inventing content.
 */

export function ModuleShell({
  icon: Icon,
  eyebrow,
  title,
  description,
  status,
  children,
}: {
  icon: LucideIcon;
  eyebrow: string;
  title: string;
  description: string;
  status: string;
  children: ReactNode;
}) {
  return (
    <div>
      <PageHeading eyebrow={eyebrow} title={title} description={description} />
      <div className="card flex flex-wrap items-center gap-4 p-5">
        <span className="flex h-12 w-12 items-center justify-center rounded-[10px] border border-line bg-raised text-accent">
          <Icon size={24} aria-hidden />
        </span>
        <div className="min-w-0 flex-1">
          <p className="font-sans text-sm font-semibold">{status}</p>
          <p className="mt-0.5 text-sm leading-relaxed text-muted">
            Nothing here is sample data — counts and lists below come from
            your own Showcase and analytics.
          </p>
        </div>
        <span className="badge">Module</span>
      </div>
      <div className="mt-6 space-y-6">{children}</div>
    </div>
  );
}

export function StatGrid({ stats }: { stats: [string, number][] }) {
  return (
    <dl className="grid grid-cols-2 gap-3 sm:grid-cols-4">
      {stats.map(([label, value]) => (
        <div key={label} className="rounded-xl border border-[#1f2430] bg-[#10121a] p-4">
          <dd className="font-mono text-xl font-bold tracking-tight text-white">{value}</dd>
          <dt className="mt-1 font-mono text-[10px] uppercase tracking-[0.18em] text-faint">
            {label}
          </dt>
        </div>
      ))}
    </dl>
  );
}

export function EmptyModule({
  title,
  text,
  href,
  cta,
}: {
  title: string;
  text: string;
  href: string;
  cta: string;
}) {
  return (
    <div className="card border-dashed p-6">
      <h2 className="font-heading text-lg font-semibold">{title}</h2>
      <p className="mt-2 max-w-2xl text-sm leading-relaxed text-muted">{text}</p>
      <Link href={href} className="btn-ghost mt-4">
        {cta} <ArrowRight size={20} aria-hidden />
      </Link>
    </div>
  );
}

/** Draft snapshot (real owner data) with honest loading/error states. */
export function useDraft() {
  const [data, setData] = useState<PublicPortfolio | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    let live = true;
    portfolioApi
      .preview()
      .then((d) => live && setData(d))
      .catch(() => live && setError("Could not load your Showcase data. Is the backend running?"));
    return () => {
      live = false;
    };
  }, []);
  return { data, error };
}

export function DraftGate({
  data,
  error,
  children,
}: {
  data: PublicPortfolio | null;
  error: string | null;
  children: (data: PublicPortfolio) => ReactNode;
}) {
  if (error) return <Alert kind="error">{error}</Alert>;
  if (!data) return <Spinner label="Loading your data…" />;
  return <>{children(data)}</>;
}

/** 30-day analytics summary for the Activity tab. */
export function ActivitySummary() {
  const [data, setData] = useState<AnalyticsOverview | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    let live = true;
    analyticsApi
      .get(30)
      .then((d) => live && setData(d))
      .catch(() => live && setError("Could not load analytics. Is the backend running?"));
    return () => {
      live = false;
    };
  }, []);
  if (error) return <Alert kind="error">{error}</Alert>;
  if (!data) return <Spinner label="Loading activity…" />;
  return (
    <>
      <StatGrid
        stats={[
          ["Views · 30d", data.totalViews],
          ["Unique visitors · 30d", data.uniqueVisitors],
          ["Referrers", data.topReferrers.length],
          ["Days tracked", data.series.length],
        ]}
      />
      {data.totalViews === 0 ? (
        <EmptyModule
          title="No page activity yet"
          text="Publish your Showcase and share the link — views and visitors will appear here from real analytics, never estimates."
          href="/dashboard"
          cta="Go to publish controls"
        />
      ) : (
        <div className="card p-5">
          <h2 className="font-heading text-lg font-semibold">Top referrers</h2>
          {data.topReferrers.length === 0 ? (
            <p className="mt-2 text-sm text-muted">All visits so far were direct.</p>
          ) : (
            <ul className="mt-3 divide-y divide-line">
              {data.topReferrers.slice(0, 8).map((r) => (
                <li key={r.referrer} className="flex justify-between gap-4 py-2.5 text-sm">
                  <span className="truncate font-mono text-xs">{r.referrer || "Direct"}</span>
                  <span className="font-mono text-xs text-muted">{r.views} views</span>
                </li>
              ))}
            </ul>
          )}
          <Link href="/dashboard/analytics" className="btn-ghost mt-4">
            Full analytics <ArrowRight size={20} aria-hidden />
          </Link>
        </div>
      )}
    </>
  );
}
