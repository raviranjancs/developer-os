"use client";

import { useEffect, useState } from "react";
import { BarChart3, Eye, Users } from "lucide-react";
import { analyticsApi, type AnalyticsOverview, type AnalyticsRange } from "@/lib/api";
import { Alert, PageHeading, Spinner } from "@/components/ui";
import { SubTabs } from "@/components/sub-tabs";

/**
 * Phase 13 — legacy Analytics restored as a real page (it was a
 * Phase 12 redirect stub): views of the owner's published public
 * page from GET /api/v1/me/analytics. Numbers are the backend's;
 * nothing is estimated.
 */
const RANGES: { id: string; label: string; days: AnalyticsRange }[] = [
  { id: "7", label: "7 days", days: 7 },
  { id: "30", label: "30 days", days: 30 },
  { id: "90", label: "90 days", days: 90 },
];

export default function AnalyticsPage() {
  const [range, setRange] = useState("30");
  const [data, setData] = useState<AnalyticsOverview | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const days = RANGES.find((r) => r.id === range)?.days ?? 30;
    let cancelled = false;
    setData(null);
    setError(null);
    analyticsApi
      .get(days)
      .then((overview) => {
        if (!cancelled) setData(overview);
      })
      .catch((e: unknown) => {
        if (!cancelled) {
          setError(e instanceof Error ? e.message : "Could not load analytics.");
        }
      });
    return () => {
      cancelled = true;
    };
  }, [range]);

  const maxViews = data ? Math.max(1, ...data.series.map((d) => d.views)) : 1;

  return (
    <div className="space-y-8">
      <PageHeading
        eyebrow="Admin Panel"
        title="Analytics"
        description="Views of your published public page. Counts come from the server; unpublished pages collect nothing."
      />

      <SubTabs label="Analytics range" active={range} onChange={setRange} tabs={RANGES} />

      {error ? (
        <Alert kind="error">{error}</Alert>
      ) : !data ? (
        <Spinner label="Loading analytics…" />
      ) : (
        <>
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="card p-5">
              <p className="flex items-center gap-2 font-mono text-[11px] uppercase tracking-wider text-faint">
                <Eye size={14} aria-hidden /> Total views · {data.days} days
              </p>
              <p className="mt-2 font-serif text-4xl tracking-tight">{data.totalViews}</p>
            </div>
            <div className="card p-5">
              <p className="flex items-center gap-2 font-mono text-[11px] uppercase tracking-wider text-faint">
                <Users size={14} aria-hidden /> Unique visitors · {data.days} days
              </p>
              <p className="mt-2 font-serif text-4xl tracking-tight">{data.uniqueVisitors}</p>
            </div>
          </div>

          <section aria-label="Views per day" className="card p-5 sm:p-6">
            <h2 className="flex items-center gap-2 font-serif text-2xl tracking-tight">
              <BarChart3 size={20} aria-hidden className="text-accent" /> Views per day
            </h2>
            {data.series.length === 0 ? (
              <p className="mt-3 text-sm text-muted">
                No views recorded in this period yet. Publish your page and share
                your /u/ link to start collecting.
              </p>
            ) : (
              <ul className="mt-5 space-y-2">
                {data.series.map((day) => (
                  <li key={day.date} className="flex items-center gap-3 text-sm">
                    <span className="w-24 shrink-0 font-mono text-xs text-muted">{day.date}</span>
                    <span className="h-4 flex-1 overflow-hidden rounded bg-line/40">
                      <span
                        className="block h-full rounded bg-accent"
                        style={{ width: `${Math.round((day.views / maxViews) * 100)}%` }}
                      />
                    </span>
                    <span className="w-28 shrink-0 text-right font-mono text-xs text-muted">
                      {day.views} views · {day.uniqueVisitors} unique
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section aria-label="Top referrers" className="card p-5 sm:p-6">
            <h2 className="font-serif text-2xl tracking-tight">Top referrers</h2>
            {data.topReferrers.length === 0 ? (
              <p className="mt-3 text-sm text-muted">No referrer data in this period yet.</p>
            ) : (
              <ul className="mt-4 divide-y divide-line">
                {data.topReferrers.map((ref) => (
                  <li
                    key={ref.referrer || "direct"}
                    className="flex items-center justify-between gap-3 py-3 text-sm"
                  >
                    <span className="min-w-0 truncate font-mono text-[13px]">
                      {ref.referrer || "Direct / unknown"}
                    </span>
                    <span className="shrink-0 text-muted">{ref.views} views</span>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </>
      )}
    </div>
  );
}
