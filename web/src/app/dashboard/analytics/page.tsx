"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";
import { BarChart3, Eye, Globe, RefreshCw, Users } from "lucide-react";
import {
  ApiError,
  analyticsApi,
  type AnalyticsOverview,
  type AnalyticsRange,
} from "@/lib/api";
import { Alert, PageHeading, Spinner } from "@/components/ui";

/**
 * Phase 8 owner analytics: views of the published Showcase page over
 * 7/30/90 days (GET /api/v1/me/analytics). Only real API data is shown —
 * an unpublished page or a quiet period renders an honest empty state,
 * and a failed request renders an error with retry, never sample numbers.
 */

const RANGES: { days: AnalyticsRange; label: string }[] = [
  { days: 7, label: "7 days" },
  { days: 30, label: "30 days" },
  { days: 90, label: "90 days" },
];

const numberFormat = new Intl.NumberFormat("en-IN");

function formatDate(iso: string): string {
  const parsed = new Date(`${iso}T00:00:00`);
  if (Number.isNaN(parsed.getTime())) return iso;
  return parsed.toLocaleDateString("en-IN", { day: "numeric", month: "short" });
}

function formatDateLong(iso: string): string {
  const parsed = new Date(`${iso}T00:00:00`);
  if (Number.isNaN(parsed.getTime())) return iso;
  return parsed.toLocaleDateString("en-IN", {
    weekday: "short",
    day: "numeric",
    month: "short",
    year: "numeric",
  });
}

/**
 * Daily views (accent) with unique visitors overlaid (ink). The SVG is
 * exposed as a single labelled image; the exact numbers live in the
 * screen-reader table rendered alongside it.
 */
function ViewsChart({ data }: { data: AnalyticsOverview }) {
  const series = data.series;
  const width = 720;
  const height = 240;
  const pad = { top: 16, right: 8, bottom: 28, left: 8 };
  const plotW = width - pad.left - pad.right;
  const plotH = height - pad.top - pad.bottom;
  const max = Math.max(1, ...series.map((d) => Math.max(d.views, d.uniqueVisitors)));
  const slot = plotW / Math.max(1, series.length);
  const barW = Math.max(2, Math.min(28, slot * 0.68));
  const labelEvery = Math.max(1, Math.ceil(series.length / 6));
  const busiest = series.reduce(
    (best, day) => (day.views > (best?.views ?? -1) ? day : best),
    series[0],
  );
  const summary =
    `Bar chart of daily page views for the last ${data.days} days. ` +
    `${numberFormat.format(data.totalViews)} total views from ` +
    `${numberFormat.format(data.uniqueVisitors)} unique visitors.` +
    (busiest && busiest.views > 0
      ? ` Busiest day: ${formatDateLong(busiest.date)} with ${numberFormat.format(busiest.views)} views.`
      : "") +
    " Exact daily numbers are in the table after this chart.";

  return (
    <figure>
      <div className="flex flex-wrap items-center gap-x-5 gap-y-1 text-xs text-muted">
        <span className="inline-flex items-center gap-1.5">
          <span aria-hidden className="h-2.5 w-2.5 rounded-sm bg-accent" /> Views
        </span>
        <span className="inline-flex items-center gap-1.5">
          <span aria-hidden className="h-2.5 w-2.5 rounded-sm bg-ink" /> Unique visitors
        </span>
        <span className="ml-auto font-mono text-[11px] uppercase tracking-wider text-faint">
          Peak {numberFormat.format(max)} / day
        </span>
      </div>
      <svg
        viewBox={`0 0 ${width} ${height}`}
        className="mt-3 h-auto w-full"
        role="img"
        aria-label={summary}
      >
        {/* baseline */}
        <line
          x1={pad.left}
          x2={width - pad.right}
          y1={pad.top + plotH}
          y2={pad.top + plotH}
          className="stroke-line"
          strokeWidth={1}
        />
        {series.map((day, i) => {
          const cx = pad.left + slot * i + slot / 2;
          const viewsH = (day.views / max) * plotH;
          const uniqueH = (day.uniqueVisitors / max) * plotH;
          const showLabel = i % labelEvery === 0 || i === series.length - 1;
          return (
            <g key={`${day.date}-${i}`}>
              <title>
                {`${formatDateLong(day.date)}: ${day.views} views, ${day.uniqueVisitors} unique visitors`}
              </title>
              <rect
                x={cx - barW / 2}
                y={pad.top + plotH - viewsH}
                width={barW}
                height={Math.max(viewsH, day.views > 0 ? 2 : 0)}
                rx={2}
                className="fill-accent"
              />
              <rect
                x={cx - barW / 4}
                y={pad.top + plotH - uniqueH}
                width={barW / 2}
                height={Math.max(uniqueH, day.uniqueVisitors > 0 ? 2 : 0)}
                rx={2}
                className="fill-ink"
              />
              {showLabel && (
                <text
                  x={cx}
                  y={height - 8}
                  textAnchor="middle"
                  className="fill-faint font-mono"
                  fontSize={11}
                >
                  {formatDate(day.date)}
                </text>
              )}
            </g>
          );
        })}
      </svg>
      <figcaption className="sr-only">{summary}</figcaption>
      {/* Exact numbers for assistive technology (chart is role="img"). */}
      <table className="sr-only">
        <caption>
          Daily views and unique visitors, last {data.days} days
        </caption>
        <thead>
          <tr>
            <th scope="col">Date</th>
            <th scope="col">Views</th>
            <th scope="col">Unique visitors</th>
          </tr>
        </thead>
        <tbody>
          {series.map((day, i) => (
            <tr key={`${day.date}-${i}`}>
              <th scope="row">{formatDateLong(day.date)}</th>
              <td>{day.views}</td>
              <td>{day.uniqueVisitors}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </figure>
  );
}

export default function AnalyticsPage() {
  const [range, setRange] = useState<AnalyticsRange>(30);
  const [data, setData] = useState<AnalyticsOverview | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const requestSeq = useRef(0);

  const load = useCallback(async (days: AnalyticsRange) => {
    const seq = ++requestSeq.current;
    setLoading(true);
    setError(null);
    try {
      const result = await analyticsApi.get(days);
      if (requestSeq.current !== seq) return; // a newer range superseded us
      setData(result);
    } catch (err) {
      if (requestSeq.current !== seq) return;
      setData(null);
      setError(
        err instanceof ApiError && err.status === 404
          ? "Analytics is not available on the server yet. Once it is enabled, views of your published page will appear here."
          : err instanceof Error
            ? err.message
            : "Could not load your analytics. Please try again.",
      );
    } finally {
      if (requestSeq.current === seq) setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load(range);
  }, [range, load]);

  const hasViews = (data?.totalViews ?? 0) > 0;
  const referrerTotal = data?.topReferrers.reduce((sum, r) => sum + r.views, 0) ?? 0;
  const averagePerDay = data ? data.totalViews / Math.max(1, data.days) : 0;

  return (
    <div className="space-y-8">
      <PageHeading
        eyebrow="Analytics"
        title="Who is viewing your page"
        description="Views of your published Showcase page, counted by the server. Draft previews and dashboard visits are not included."
        action={
          <div
            role="group"
            aria-label="Date range"
            className="inline-flex rounded border border-line bg-surface p-1"
          >
            {RANGES.map(({ days, label }) => (
              <button
                key={days}
                type="button"
                aria-pressed={range === days}
                onClick={() => setRange(days)}
                className={`rounded px-3.5 py-1.5 text-sm font-medium transition ${
                  range === days ? "bg-accent text-accent-ink" : "text-muted hover:text-ink"
                }`}
              >
                {label}
              </button>
            ))}
          </div>
        }
      />

      {error ? (
        <div className="space-y-4">
          <Alert kind="error">{error}</Alert>
          <button type="button" onClick={() => void load(range)} className="btn-ghost px-3.5 py-2">
            <RefreshCw size={15} aria-hidden /> Try again
          </button>
        </div>
      ) : loading && !data ? (
        <Spinner label="Loading your analytics…" />
      ) : data ? (
        <div aria-busy={loading} className={loading ? "space-y-8 opacity-60" : "space-y-8"}>
          <dl className="grid grid-cols-1 gap-4 sm:grid-cols-3">
            {(
              [
                {
                  icon: Eye,
                  label: `Total views · ${data.days} days`,
                  value: numberFormat.format(data.totalViews),
                },
                {
                  icon: Users,
                  label: "Unique visitors",
                  value: numberFormat.format(data.uniqueVisitors),
                },
                {
                  icon: BarChart3,
                  label: "Average views / day",
                  value: averagePerDay.toLocaleString("en-IN", {
                    maximumFractionDigits: averagePerDay < 10 ? 1 : 0,
                  }),
                },
              ] as const
            ).map((stat) => (
              <div key={stat.label} className="card p-5">
                <dt className="flex items-center gap-2 font-mono text-[11px] uppercase tracking-wider text-faint">
                  <stat.icon size={14} aria-hidden className="text-accent" />
                  {stat.label}
                </dt>
                <dd className="mt-2 font-serif text-4xl leading-none">{stat.value}</dd>
              </div>
            ))}
          </dl>

          <section aria-labelledby="analytics-chart-heading" className="card p-6">
            <h2 id="analytics-chart-heading" className="font-serif text-2xl tracking-tight">
              Views over time
            </h2>
            <div className="mt-5">
              {!hasViews ? (
                <div className="rounded-xl border border-dashed border-line px-5 py-10 text-center">
                  <BarChart3 size={28} aria-hidden className="mx-auto text-faint" />
                  <p className="mt-3 font-medium">No views in the last {data.days} days yet</p>
                  <p className="mx-auto mt-1.5 max-w-md text-sm leading-relaxed text-muted">
                    Views are counted once your Showcase page is published and
                    someone visits it. Publish your page, share the link, and
                    check back here.
                  </p>
                  <Link href="/dashboard" className="btn-ghost mt-5 px-3.5 py-2">
                    Go to publishing controls
                  </Link>
                </div>
              ) : data.series.length === 0 ? (
                <p className="text-sm leading-relaxed text-muted">
                  Your page received {numberFormat.format(data.totalViews)} views in
                  this period, but the daily breakdown is unavailable right now.
                </p>
              ) : (
                <ViewsChart data={data} />
              )}
            </div>
          </section>

          <section aria-labelledby="analytics-referrers-heading" className="card p-6">
            <h2
              id="analytics-referrers-heading"
              className="flex items-center gap-2 font-serif text-2xl tracking-tight"
            >
              <Globe size={20} aria-hidden className="text-accent" /> Top referrers
            </h2>
            {data.topReferrers.length === 0 ? (
              <p className="mt-3 text-sm leading-relaxed text-muted">
                {hasViews
                  ? "No referrer information was recorded for these views — visitors may have opened your link directly."
                  : "Referrers will appear here once visitors start arriving from other sites."}
              </p>
            ) : (
              <ul className="mt-5 divide-y divide-line">
                {data.topReferrers.map((ref, i) => {
                  const share = referrerTotal > 0 ? (ref.views / referrerTotal) * 100 : 0;
                  return (
                    <li key={`${ref.referrer}-${i}`} className="py-3.5">
                      <div className="flex items-baseline justify-between gap-4">
                        <span className="min-w-0 truncate font-medium" title={ref.referrer || undefined}>
                          {ref.referrer || "Direct / unknown"}
                        </span>
                        <span className="shrink-0 text-sm text-muted">
                          {numberFormat.format(ref.views)}{" "}
                          {ref.views === 1 ? "view" : "views"}
                          <span className="ml-2 font-mono text-xs text-faint">
                            {share.toFixed(share < 10 ? 1 : 0)}%
                          </span>
                        </span>
                      </div>
                      <div aria-hidden className="mt-2 h-1.5 overflow-hidden rounded-full bg-line">
                        <div
                          className="h-full rounded-full bg-accent"
                          style={{ width: `${Math.max(share, 1.5)}%` }}
                        />
                      </div>
                    </li>
                  );
                })}
              </ul>
            )}
          </section>
        </div>
      ) : null}
    </div>
  );
}
