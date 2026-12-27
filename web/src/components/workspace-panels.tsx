"use client";

import { useCallback, useEffect, useState, type ReactNode } from "react";
import Link from "next/link";
import {
  BarChart3,
  CreditCard,
  ExternalLink,
  Globe,
  Inbox,
  Rocket,
  Server,
  UserRound,
  type LucideIcon,
} from "lucide-react";
import { Alert, Spinner } from "@/components/ui";
import { SubTabs } from "@/components/sub-tabs";
import { PublishControls } from "@/components/publish-controls";
import {
  API_BASE,
  analyticsApi,
  billingApi,
  healthApi,
  inboxApi,
  meApi,
  portfolioApi,
  type AnalyticsOverview,
  type AnalyticsRange,
  type BackendHealth,
  type BillingOverview,
  type Me,
  type PortfolioStatus,
} from "@/lib/api";

/**
 * Workspace service panels (Render-dashboard style): Overview service
 * cards + timeline, and the Platform/Deploy panel (Analytics |
 * Publish / Deploy | Plan / Billing). Every value is real: this
 * browser's origin, the backend's Actuator health endpoint, and the
 * owner's portfolio/analytics/billing/inbox APIs. There is no
 * deploy-history API, so no deploys are shown or invented; the
 * timeline uses publish/analytics/billing timestamps only.
 */

export type PlatformTab = "analytics" | "publish" | "plan";

interface PlatformData {
  health: BackendHealth;
  portfolio: PortfolioStatus | null;
  analytics: AnalyticsOverview | null;
  me: Me | null;
  billing: BillingOverview | null;
  inboxTotal: number | null;
  inboxNew: number | null;
}

function settled<T>(result: PromiseSettledResult<T>): T | null {
  return result.status === "fulfilled" ? result.value : null;
}

function formatDateTime(value: string | null | undefined): string | null {
  if (!value) return null;
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

function StatusDot({ tone }: { tone: "up" | "down" | "unknown" }) {
  const color =
    tone === "up" ? "bg-emerald-400" : tone === "down" ? "bg-red-400" : "bg-amber-400";
  return <span aria-hidden className={`h-2 w-2 shrink-0 rounded-full ${color}`} />;
}

function ServiceCard({
  icon: Icon,
  name,
  status,
  tone,
  children,
}: {
  icon: LucideIcon;
  name: string;
  status: string;
  tone: "up" | "down" | "unknown";
  children: ReactNode;
}) {
  return (
    <section aria-label={name} className="card flex flex-col p-5">
      <div className="flex items-start justify-between gap-3">
        <span className="flex h-11 w-11 items-center justify-center rounded-[10px] border border-line bg-raised text-accent">
          <Icon size={22} aria-hidden />
        </span>
        <span className="inline-flex items-center gap-2 rounded-full border border-line px-2.5 py-1 font-mono text-[10px] uppercase tracking-wider text-muted">
          <StatusDot tone={tone} /> {status}
        </span>
      </div>
      <h2 className="mt-4 font-heading text-lg font-semibold">{name}</h2>
      <div className="mt-2 flex-1 space-y-1.5 text-sm leading-relaxed text-muted">{children}</div>
    </section>
  );
}

function Row({ label, value }: { label: string; value: ReactNode }) {
  return (
    <p className="flex flex-wrap items-baseline justify-between gap-x-4">
      <span className="font-mono text-[11px] uppercase tracking-wider text-faint">{label}</span>
      <span className="min-w-0 break-all text-right font-medium text-ink">{value}</span>
    </p>
  );
}

interface TimelineEvent {
  at: string;
  label: string;
  detail: string;
}

function buildTimeline(data: PlatformData): TimelineEvent[] {
  const events: TimelineEvent[] = [];
  if (data.portfolio?.publishedAt) {
    events.push({
      at: data.portfolio.publishedAt,
      label: "Showcase published",
      detail: `Template ${data.portfolio.templateKey} · ${data.portfolio.publicUrl}`,
    });
  }
  for (const day of data.analytics?.series ?? []) {
    if (day.views > 0) {
      events.push({
        at: day.date,
        label: "Public page activity",
        detail: `${day.views} views · ${day.uniqueVisitors} unique visitors`,
      });
    }
  }
  for (const tx of data.billing?.transactions ?? []) {
    events.push({
      at: tx.createdAt,
      label: `Billing transaction ${tx.status.toLowerCase()}`,
      detail: [tx.purpose, tx.templateKey ?? tx.planKey, tx.provider]
        .filter(Boolean)
        .join(" · "),
    });
  }
  return events
    .filter((e) => !Number.isNaN(new Date(e.at).getTime()))
    .sort((a, b) => new Date(b.at).getTime() - new Date(a.at).getTime())
    .slice(0, 10);
}

export interface WorkspaceServices {
  data: PlatformData | null;
  origin: string;
  refreshing: boolean;
  onRefresh: () => Promise<void>;
  healthUp: boolean;
  published: boolean;
  publicUrl: string | null;
  plan: string | null;
  timeline: TimelineEvent[];
}

/** Live service signals shared by the Workspace Overview and Platform panels. */
export function useWorkspaceServices(): WorkspaceServices {
  const [data, setData] = useState<PlatformData | null>(null);
  const [origin, setOrigin] = useState("");
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(async () => {
    const [health, portfolio, analytics, me, billing, inbox, inboxNew] =
      await Promise.allSettled([
        healthApi.check(),
        portfolioApi.status(),
        analyticsApi.get(30),
        meApi.get(),
        billingApi.get(),
        inboxApi.list(0, 1),
        inboxApi.list(0, 1, "NEW"),
      ]);
    setData({
      // healthApi never rejects: unreachable backends report UNREACHABLE.
      health:
        settled(health) ??
        ({ status: "UNREACHABLE", httpStatus: null, components: [], checkedAt: "" } as BackendHealth),
      portfolio: settled(portfolio),
      analytics: settled(analytics),
      me: settled(me),
      billing: settled(billing),
      inboxTotal: settled(inbox)?.totalElements ?? null,
      inboxNew: settled(inboxNew)?.totalElements ?? null,
    });
  }, []);

  useEffect(() => {
    setOrigin(window.location.origin);
    void load();
  }, [load]);

  const onRefresh = useCallback(async () => {
    setRefreshing(true);
    try {
      await load();
    } finally {
      setRefreshing(false);
    }
  }, [load]);

  const healthUp = data?.health.status === "UP";
  const published = data?.portfolio?.status === "PUBLISHED";
  const publicUrl = data?.portfolio
    ? data.portfolio.publicUrl.startsWith("/")
      ? `${origin}${data.portfolio.publicUrl}`
      : data.portfolio.publicUrl
    : null;
  const plan = data?.billing?.subscription
    ? `${data.billing.subscription.planKey} · ${data.billing.subscription.status}`
    : data?.billing
      ? "Free"
      : null;
  const timeline = data ? buildTimeline(data) : [];

  return { data, origin, refreshing, onRefresh, healthUp, published, publicUrl, plan, timeline };
}

export function OverviewPanel({
  services,
  onOpenPlatform,
}: {
  services: WorkspaceServices;
  onOpenPlatform: (tab: PlatformTab) => void;
}) {
  const { data, origin, healthUp, published, publicUrl, plan, timeline } = services;
  if (!data) return <Spinner label="Checking your services…" />;
  return (
    <>
      {!healthUp && (
        <Alert kind="error">
          Backend health reports {data.health.status}
          {data.health.httpStatus ? ` (HTTP ${data.health.httpStatus})` : ""} at {API_BASE}.
          Dashboard data below may be stale or unavailable until it recovers.
        </Alert>
      )}

      <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
        <ServiceCard icon={Globe} name="Frontend (web)" status="Live" tone="up">
          <Row label="Origin" value={origin || "—"} />
          <p>You are viewing this dashboard from this origin right now.</p>
        </ServiceCard>

        <ServiceCard
          icon={Server}
          name="Backend API"
          status={data.health.status}
          tone={healthUp ? "up" : data.health.status === "UNREACHABLE" ? "down" : "unknown"}
        >
          <Row label="Base URL" value={API_BASE} />
          <Row
            label="Health check"
            value={`/actuator/health${data.health.httpStatus ? ` · HTTP ${data.health.httpStatus}` : ""}`}
          />
          {data.health.components.length > 0 ? (
            data.health.components.map((c) => (
              <Row key={c.name} label={c.name} value={c.status} />
            ))
          ) : (
            <p>Component detail is not exposed by this backend.</p>
          )}
          {formatDateTime(data.health.checkedAt) && (
            <Row label="Checked" value={formatDateTime(data.health.checkedAt)} />
          )}
        </ServiceCard>

        <ServiceCard
          icon={Rocket}
          name="Public page"
          status={data.portfolio ? data.portfolio.status : "Unavailable"}
          tone={published ? "up" : "unknown"}
        >
          {data.portfolio ? (
            <>
              <Row label="Template" value={data.portfolio.templateKey} />
              <Row
                label="Published"
                value={formatDateTime(data.portfolio.publishedAt) ?? "Not published yet"}
              />
              {publicUrl && (
                <a
                  href={publicUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center gap-1.5 break-all font-mono text-xs text-accent hover:underline"
                >
                  {publicUrl}
                  <ExternalLink size={13} aria-hidden />
                  <span className="sr-only">(opens in a new tab)</span>
                </a>
              )}
            </>
          ) : (
            <p>Could not load publish status from the API.</p>
          )}
        </ServiceCard>

        <ServiceCard
          icon={UserRound}
          name="Account & plan"
          status={data.me ? (data.me.emailVerified ? "Verified" : "Email unverified") : "Unavailable"}
          tone={data.me?.emailVerified ? "up" : "unknown"}
        >
          {data.me ? (
            <>
              <Row label="Username" value={`@${data.me.username}`} />
              <Row label="Email" value={data.me.email} />
              <Row label="Roles" value={data.me.roles.join(", ") || "—"} />
              <Row label="Profile complete" value={`${data.me.profileCompletionPercent}%`} />
            </>
          ) : (
            <p>Could not load your account from the API.</p>
          )}
          <Row label="Plan" value={plan ?? "Unavailable"} />
          {data.billing && (
            <Row label="Entitlements" value={data.billing.entitlements.length} />
          )}
          <button type="button" onClick={() => onOpenPlatform("plan")} className="font-medium text-accent hover:underline">
            Plan & billing summary
          </button>
        </ServiceCard>

        <ServiceCard
          icon={BarChart3}
          name="Analytics · 30 days"
          status={data.analytics ? "Tracking" : "Unavailable"}
          tone={data.analytics ? "up" : "unknown"}
        >
          {data.analytics ? (
            <>
              <Row label="Views" value={data.analytics.totalViews} />
              <Row label="Unique visitors" value={data.analytics.uniqueVisitors} />
              <Row label="Referrers" value={data.analytics.topReferrers.length} />
            </>
          ) : (
            <p>Could not load analytics from the API.</p>
          )}
          <button type="button" onClick={() => onOpenPlatform("analytics")} className="font-medium text-accent hover:underline">
            Full analytics
          </button>
        </ServiceCard>

        <ServiceCard
          icon={Inbox}
          name="Inbox"
          status={data.inboxTotal !== null ? `${data.inboxNew ?? 0} new` : "Unavailable"}
          tone={data.inboxTotal !== null ? "up" : "unknown"}
        >
          {data.inboxTotal !== null ? (
            <>
              <Row label="Messages" value={data.inboxTotal} />
              <Row label="New" value={data.inboxNew ?? "—"} />
            </>
          ) : (
            <p>Could not load inbox counts from the API.</p>
          )}
          <Link href="/dashboard/inbox" className="inline-block font-medium text-accent hover:underline">
            Open inbox
          </Link>
        </ServiceCard>
      </div>

      <section aria-label="Recent activity timeline" className="card p-5">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h2 className="font-heading text-lg font-semibold">Timeline</h2>
          <span className="inline-flex items-center gap-1.5 font-mono text-[11px] uppercase tracking-wider text-faint">
            <CreditCard size={13} aria-hidden /> Publish · analytics · billing only
          </span>
        </div>
        <p className="mt-1 text-sm text-muted">
          Shilp has no deploy-history API, so deploys are not listed here — this
          timeline is built only from your publish time, page analytics, and
          billing transactions.
        </p>
        {timeline.length === 0 ? (
          <p className="mt-4 rounded-xl border border-dashed border-line px-5 py-6 text-center text-sm text-muted">
            No timeline events yet. Publish your Showcase and share the link —
            real events will appear here.
          </p>
        ) : (
          <ol className="mt-4 space-y-0">
            {timeline.map((event, i) => (
              <li
                key={`${event.at}-${event.label}-${i}`}
                className="relative border-l border-line pb-5 pl-6 last:pb-0"
              >
                <span
                  aria-hidden
                  className="absolute -left-[5px] top-1.5 h-2.5 w-2.5 rounded-full border-2 border-bg bg-accent"
                />
                <p className="text-sm font-semibold">{event.label}</p>
                <p className="mt-0.5 font-mono text-[11px] uppercase tracking-wider text-faint">
                  {formatDateTime(event.at) ?? event.at}
                </p>
                {event.detail && <p className="mt-1 text-sm text-muted">{event.detail}</p>}
              </li>
            ))}
          </ol>
        )}
      </section>
    </>
  );
}

export function PlatformPanel({
  services,
  tab,
  onTabChange,
}: {
  services: WorkspaceServices;
  tab: PlatformTab;
  onTabChange: (tab: PlatformTab) => void;
}) {
  const { data, origin, publicUrl, plan } = services;
  return (
    <div className="space-y-6">
      <SubTabs
        label="Platform views"
        active={tab}
        onChange={onTabChange}
        tabs={[
          { id: "analytics", label: "Analytics" },
          { id: "publish", label: "Publish / Deploy" },
          { id: "plan", label: "Plan / Billing" },
        ]}
      />
      {!data ? (
        <Spinner label="Checking your services…" />
      ) : tab === "analytics" ? (
        <AnalyticsTab initial={data.analytics} />
      ) : tab === "publish" ? (
        <PublishTab data={data} origin={origin} publicUrl={publicUrl} />
      ) : (
        <PlanTab data={data} plan={plan} />
      )}
    </div>
  );
}

/* ------------------------------------------------------------------- tabs */

function AnalyticsTab({ initial }: { initial: AnalyticsOverview | null }) {
  const [range, setRange] = useState<AnalyticsRange>(30);
  const [data, setData] = useState<AnalyticsOverview | null>(initial);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  async function changeRange(next: AnalyticsRange) {
    setRange(next);
    setLoading(true);
    setError(null);
    try {
      setData(await analyticsApi.get(next));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not load analytics.");
    } finally {
      setLoading(false);
    }
  }

  const maxViews = Math.max(1, ...(data?.series.map((d) => d.views) ?? [1]));

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="font-serif text-2xl tracking-tight">Analytics</h2>
          <p className="mt-1 text-sm text-muted">
            Real visits to your published page — the same data as the Analytics tab.
          </p>
        </div>
        <div className="flex gap-1" role="group" aria-label="Analytics range">
          {([7, 30, 90] as AnalyticsRange[]).map((days) => (
            <button
              key={days}
              type="button"
              onClick={() => void changeRange(days)}
              aria-pressed={range === days}
              className={`rounded-md border px-3 py-1.5 font-mono text-xs transition-colors ${
                range === days
                  ? "border-sky-500/30 bg-sky-500/10 text-sky-400"
                  : "border-line text-slate-400 hover:text-slate-200"
              }`}
            >
              {days}d
            </button>
          ))}
        </div>
      </div>

      {error && <Alert kind="error">{error}</Alert>}
      {loading ? (
        <Spinner label="Loading analytics…" />
      ) : !data ? (
        <Alert kind="error">Could not load analytics from the API.</Alert>
      ) : (
        <>
          <dl className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            {(
              [
                [`Views · ${data.days}d`, data.totalViews],
                [`Unique visitors · ${data.days}d`, data.uniqueVisitors],
                ["Referrers", data.topReferrers.length],
                ["Days tracked", data.series.length],
              ] as [string, number][]
            ).map(([label, value]) => (
              <div key={label} className="rounded-xl border border-[#1f2430] bg-[#10121a] p-4">
                <dd className="font-mono text-xl font-bold tracking-tight text-white">{value}</dd>
                <dt className="mt-1 font-mono text-[10px] uppercase tracking-[0.18em] text-faint">
                  {label}
                </dt>
              </div>
            ))}
          </dl>

          <section aria-label="Views per day" className="card p-5">
            <h3 className="font-heading text-base font-semibold">Views per day</h3>
            {data.series.length === 0 ? (
              <p className="mt-2 text-sm text-muted">
                No page activity in this range yet. Publish your Showcase and share
                the link — views will appear here from real analytics.
              </p>
            ) : (
              <ul className="mt-4 space-y-2">
                {data.series.map((day) => (
                  <li key={day.date} className="flex items-center gap-3 text-sm">
                    <span className="w-24 shrink-0 font-mono text-xs text-muted">{day.date}</span>
                    <div
                      className="h-2 flex-1 overflow-hidden rounded-full bg-line"
                      role="progressbar"
                      aria-valuenow={day.views}
                      aria-valuemin={0}
                      aria-valuemax={maxViews}
                      aria-label={`${day.date}: ${day.views} views`}
                    >
                      <div
                        className="h-full rounded-full bg-accent"
                        style={{ width: `${(day.views / maxViews) * 100}%` }}
                      />
                    </div>
                    <span className="w-28 shrink-0 text-right font-mono text-xs text-muted">
                      {day.views} views · {day.uniqueVisitors} unique
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section aria-label="Top referrers" className="card p-5">
            <h3 className="font-heading text-base font-semibold">Top referrers</h3>
            {data.topReferrers.length === 0 ? (
              <p className="mt-2 text-sm text-muted">All visits in this range were direct.</p>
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
              Open Analytics tab
            </Link>
          </section>
        </>
      )}
    </div>
  );
}

function PublishTab({
  data,
  origin,
  publicUrl,
}: {
  data: PlatformData;
  origin: string;
  publicUrl: string | null;
}) {
  return (
    <div className="space-y-6">
      <div>
        <h2 className="font-serif text-2xl tracking-tight">Publish / Deploy status</h2>
        <p className="mt-1 max-w-2xl text-sm leading-relaxed text-muted">
          Publishing snapshots your current content — including Writing, Lab,
          Research, DSA, Stories, and enabled integrations — to your public page.
          Shilp exposes no deploy-history API for the frontend/backend services,
          so service deploys are not listed; the live signals below are the real
          status.
        </p>
      </div>

      <div className="grid gap-4 md:grid-cols-2">
        <ServiceCard
          icon={Rocket}
          name="Public page"
          status={data.portfolio ? data.portfolio.status : "Unavailable"}
          tone={data.portfolio?.status === "PUBLISHED" ? "up" : "unknown"}
        >
          {data.portfolio ? (
            <>
              <Row label="Template" value={data.portfolio.templateKey} />
              <Row
                label="Last published"
                value={formatDateTime(data.portfolio.publishedAt) ?? "Not published yet"}
              />
              {publicUrl && (
                <a
                  href={publicUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center gap-1.5 break-all font-mono text-xs text-accent hover:underline"
                >
                  {publicUrl}
                  <ExternalLink size={13} aria-hidden />
                  <span className="sr-only">(opens in a new tab)</span>
                </a>
              )}
            </>
          ) : (
            <p>Could not load publish status from the API.</p>
          )}
        </ServiceCard>

        <ServiceCard
          icon={Server}
          name="Services"
          status={data.health.status}
          tone={data.health.status === "UP" ? "up" : "unknown"}
        >
          <Row label="Frontend" value={origin || "—"} />
          <Row label="Backend" value={API_BASE} />
          <Row label="Backend health" value={data.health.status} />
          {data.health.components.map((c) => (
            <Row key={c.name} label={c.name} value={c.status} />
          ))}
        </ServiceCard>
      </div>

      <PublishControls />
    </div>
  );
}

function PlanTab({ data, plan }: { data: PlatformData; plan: string | null }) {
  const billing = data.billing;
  return (
    <div className="space-y-6">
      <div>
        <h2 className="font-serif text-2xl tracking-tight">Plan / Billing summary</h2>
        <p className="mt-1 text-sm text-muted">
          Read-only summary from your billing account. Purchases and cancellation
          live in the Billing tab.
        </p>
      </div>

      {!billing ? (
        <Alert kind="error">Could not load billing from the API.</Alert>
      ) : (
        <>
          <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
            <ServiceCard icon={CreditCard} name="Current plan" status={plan ?? "Free"} tone="up">
              {billing.subscription ? (
                <>
                  <Row label="Plan" value={billing.subscription.planKey} />
                  <Row label="Status" value={billing.subscription.status} />
                  <Row
                    label="Period ends"
                    value={formatDateTime(billing.subscription.currentPeriodEnd) ?? "—"}
                  />
                  <Row
                    label="Cancels at period end"
                    value={billing.subscription.cancelAtPeriodEnd ? "Yes" : "No"}
                  />
                </>
              ) : (
                <p>Free plan — no active subscription.</p>
              )}
              <Row
                label="Payments"
                value={
                  billing.providerConfigured
                    ? `${billing.provider ?? "Configured"}${billing.sandbox ? " · sandbox" : ""}`
                    : "Not configured"
                }
              />
            </ServiceCard>

            <ServiceCard
              icon={UserRound}
              name="Account"
              status={data.me?.emailVerified ? "Verified" : "Email unverified"}
              tone={data.me?.emailVerified ? "up" : "unknown"}
            >
              {data.me ? (
                <>
                  <Row label="Username" value={`@${data.me.username}`} />
                  <Row label="Email" value={data.me.email} />
                  <Row label="Roles" value={data.me.roles.join(", ") || "—"} />
                </>
              ) : (
                <p>Could not load your account from the API.</p>
              )}
            </ServiceCard>

            <ServiceCard
              icon={Rocket}
              name="Entitlements"
              status={`${billing.entitlements.length} owned`}
              tone="up"
            >
              {billing.entitlements.length === 0 ? (
                <p>No template entitlements yet — free templates are always available.</p>
              ) : (
                billing.entitlements.map((e) => (
                  <Row
                    key={String(e.id)}
                    label={e.templateKey}
                    value={`${e.status}${e.expiresAt ? ` · until ${formatDateTime(e.expiresAt)}` : ""}`}
                  />
                ))
              )}
            </ServiceCard>
          </div>

          <section aria-label="Recent transactions" className="card p-5">
            <h3 className="font-heading text-base font-semibold">Recent transactions</h3>
            {billing.transactions.length === 0 ? (
              <p className="mt-2 text-sm text-muted">No transactions yet.</p>
            ) : (
              <ul className="mt-3 divide-y divide-line">
                {billing.transactions.slice(0, 8).map((tx) => (
                  <li key={String(tx.id)} className="flex flex-wrap items-baseline justify-between gap-2 py-3 text-sm">
                    <span className="font-medium">
                      {[tx.purpose, tx.templateKey ?? tx.planKey].filter(Boolean).join(" · ")}
                    </span>
                    <span className="font-mono text-xs text-muted">
                      {(tx.amountMinor / 100).toFixed(2)} {tx.currency} · {tx.status} ·{" "}
                      {formatDateTime(tx.createdAt) ?? tx.createdAt}
                    </span>
                  </li>
                ))}
              </ul>
            )}
            <Link href="/dashboard/billing" className="btn-ghost mt-4">
              Open Billing tab
            </Link>
          </section>
        </>
      )}
    </div>
  );
}
