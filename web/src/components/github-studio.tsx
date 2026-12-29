"use client";
import { useCallback, useEffect, useState } from "react";
import { ExternalLink, GitFork, RefreshCw, Star } from "lucide-react";
import { apiFetch, integrationsApi } from "@/lib/api";
import { Alert, Spinner } from "@/components/ui";
import { safeHttpUrl } from "@/lib/safe-url";

interface Repo { name?: string; fullName?: string; description?: string | null; language?: string | null; stars?: number; forks?: number; url?: string; pushedAt?: string | null }
interface Recent { type?: string; title?: string; repo?: string | null; url?: string; createdAt?: string }
interface Stats { username?: string; profileUrl?: string; publicRepos?: number | null; followers?: number | null; following?: number | null; totalStars?: number | null; starsBasis?: string | null; repositories?: Repo[]; recent?: Recent[]; totalContributions?: number | null; heatmapLabel?: string | null; heatmapSource?: string | null; stale?: boolean }
interface Studio { connected: boolean; username?: string | null; enabled: boolean; tokenConfigured: boolean; tokenNote: string; health?: string | null; lastSyncAt?: string | null; stats?: Stats | null; statsFetchedAt?: string | null }

function fmtDate(v?: string | null) { if (!v) return null; const d = new Date(v); return Number.isNaN(d.getTime()) ? null : d.toLocaleString(); }
function num(v?: number | null) { return v === null || v === undefined ? "—" : String(v); }

/** Phase 9A GitHub Studio: repositories + activity from the existing
 *  integration stats cache, with honest server-token state. */
export function GitHubStudio() {
  const [data, setData] = useState<Studio | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [syncing, setSyncing] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const load = useCallback(async () => {
    try { setData(await apiFetch<Studio>("/api/v1/me/github-studio")); }
    catch (e) { setError(e instanceof Error ? e.message : "Could not load GitHub Studio."); }
  }, []);
  useEffect(() => { void load(); }, [load]);
  async function onSync() {
    setSyncing(true); setError(null); setNotice(null);
    try {
      const r = (await integrationsApi.sync("GITHUB")) as { message?: string; synced?: boolean } | null;
      setNotice(r?.message ?? "Sync finished.");
      await load();
    } catch (e) { setError(e instanceof Error ? e.message : "Sync failed."); }
    finally { setSyncing(false); }
  }
  if (error && !data) return <Alert kind="error">{error}</Alert>;
  if (!data) return <Spinner label="Loading GitHub Studio…" />;
  const s = data.stats ?? null;
  const repos = s?.repositories ?? [];
  const recent = s?.recent ?? [];
  return (
    <section aria-label="GitHub Studio" className="space-y-5">
      <div className="card p-5">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <h2 className="font-heading text-lg font-semibold">GitHub Studio</h2>
            <p className="mt-1 text-sm text-muted">
              {data.connected ? <>Connected as <span className="font-mono text-ink">@{data.username}</span>{data.enabled ? "" : " (disabled)"}{data.health ? ` · ${data.health}` : ""}</> : "Connect your GitHub username above to see repositories and activity here."}
            </p>
            {fmtDate(data.lastSyncAt) && <p className="mt-1 font-mono text-[11px] uppercase tracking-wider text-faint">Last synced {fmtDate(data.lastSyncAt)}</p>}
          </div>
          {data.connected && data.enabled && (
            <button type="button" onClick={() => void onSync()} disabled={syncing} className="btn-ghost px-4 py-2 disabled:opacity-50">
              <RefreshCw size={15} aria-hidden className={syncing ? "animate-spin" : ""} /> {syncing ? "Syncing…" : "Sync Now"}
            </button>
          )}
        </div>
        <p className={`mt-4 rounded-lg border px-3 py-2 text-sm ${data.tokenConfigured ? "border-line text-muted" : "border-amber-500/40 text-muted"}`}>
          <span className="font-semibold text-ink">{data.tokenConfigured ? "Token configured. " : "Token not configured. "}</span>{data.tokenNote}
        </p>
        {error && <div className="mt-3"><Alert kind="error">{error}</Alert></div>}
        {notice && !error && <div className="mt-3"><Alert kind="success">{notice}</Alert></div>}
        {data.connected && !s && <p className="mt-4 text-sm text-muted">No synced stats yet. Click Sync Now — if GitHub rate-limits the server, the exact reason is shown and nothing is invented.</p>}
        {s && (
          <>
            <dl className="mt-5 grid grid-cols-2 gap-3 sm:grid-cols-5">
              {[["Public repos", num(s.publicRepos)], ["Followers", num(s.followers)], ["Following", num(s.following)], ["Total stars", num(s.totalStars)], [s.heatmapLabel ? `Total ${s.heatmapLabel}` : "Contributions", num(s.totalContributions)]].map(([k, v]) => (
                <div key={k} className="rounded-lg border border-line bg-raised/40 p-3">
                  <dt className="text-[11px] uppercase tracking-wider text-faint">{k}</dt>
                  <dd className="mt-1 font-heading text-xl font-semibold">{v}</dd>
                </div>
              ))}
            </dl>
            {s.starsBasis && <p className="mt-2 text-xs text-faint">Stars: {s.starsBasis}.{s.heatmapSource ? ` Heatmap source: ${s.heatmapSource}.` : ""}{s.stale ? " Showing last synced data (stale)." : ""}</p>}
          </>
        )}
      </div>
      {s && (
        <div className="grid gap-5 lg:grid-cols-2">
          <section aria-label="Top repositories" className="card p-5">
            <h3 className="font-heading font-semibold">Top repositories</h3>
            {repos.length === 0 ? <p className="mt-3 text-sm text-muted">No repository data in the last sync (often GitHub rate limiting without a server token).</p> : (
              <ul className="mt-3 divide-y divide-line">
                {repos.map((r, i) => { const url = safeHttpUrl(r.url); return (
                  <li key={r.fullName ?? i} className="py-3">
                    {url ? <a href={url} target="_blank" rel="noopener noreferrer" className="inline-flex items-center gap-1 font-mono text-sm font-medium text-accent hover:underline">{r.fullName ?? r.name}<ExternalLink size={13} aria-hidden /></a> : <span className="font-mono text-sm font-medium">{r.fullName ?? r.name}</span>}
                    {r.description && <p className="mt-1 text-sm text-muted">{r.description}</p>}
                    <p className="mt-1 flex flex-wrap gap-3 text-xs text-faint">
                      {r.language && <span>{r.language}</span>}
                      <span className="inline-flex items-center gap-1"><Star size={12} aria-hidden />{r.stars ?? 0}</span>
                      <span className="inline-flex items-center gap-1"><GitFork size={12} aria-hidden />{r.forks ?? 0}</span>
                      {fmtDate(r.pushedAt) && <span>Pushed {fmtDate(r.pushedAt)}</span>}
                    </p>
                  </li>); })}
              </ul>
            )}
          </section>
          <section aria-label="Recent activity" className="card p-5">
            <h3 className="font-heading font-semibold">Recent activity</h3>
            {recent.length === 0 ? <p className="mt-3 text-sm text-muted">No recent public activity in the last sync.</p> : (
              <ul className="mt-3 divide-y divide-line">
                {recent.map((r, i) => { const url = safeHttpUrl(r.url); return (
                  <li key={i} className="py-3 text-sm">
                    <span className="font-medium">{r.title ?? r.type ?? "Activity"}</span>
                    <p className="mt-0.5 text-xs text-faint">{fmtDate(r.createdAt) ?? ""}{url && <> · <a href={url} target="_blank" rel="noopener noreferrer" className="text-accent hover:underline">View on GitHub</a></>}</p>
                  </li>); })}
              </ul>
            )}
          </section>
        </div>
      )}
    </section>
  );
}
