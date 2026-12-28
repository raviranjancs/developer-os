"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { ExternalLink, Monitor, RefreshCw, Rocket, Smartphone } from "lucide-react";
import { useAuth } from "@/lib/auth";
import { portfolioApi, type PortfolioStatus, type PublicPortfolio } from "@/lib/api";
import { Alert, PageHeading, Spinner } from "@/components/ui";
import { TemplateRenderer } from "@/components/templates";

/**
 * Phase 3 — Live Preview inside the dashboard.
 * Published mode: iframe of the real public page /u/{username}
 * (exact visitor view, true device widths).
 * Draft mode: the unpublished draft payload rendered with the same
 * template, in a device-width frame (responsive breakpoints follow
 * the browser width for the draft render — labelled honestly).
 * Draft vs published state comes from portfolioApi.status().
 */
export default function LivePreviewPage() {
  const { user } = useAuth();
  const [mode, setMode] = useState<"published" | "draft">("published");
  const [device, setDevice] = useState<"desktop" | "mobile">("desktop");
  const [status, setStatus] = useState<PortfolioStatus | null>(null);
  const [draft, setDraft] = useState<PublicPortfolio | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [refreshKey, setRefreshKey] = useState(0);
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(async () => {
    setRefreshing(true); setError(null);
    try {
      const [s, d] = await Promise.all([portfolioApi.status(), portfolioApi.preview()]);
      setStatus(s); setDraft(d);
      if (s.status !== "PUBLISHED") setMode("draft");
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not load your preview.");
    } finally { setRefreshing(false); }
  }, []);
  useEffect(() => { void load(); }, [load]);

  const published = status?.status === "PUBLISHED";
  const publicUrl = status?.publicUrl ?? (user ? `/u/${user.username}` : "#");
  const frameWidth = device === "mobile" ? "w-[390px] max-w-full" : "w-full";
  const seg = (active: boolean) =>
    `rounded-md px-3 py-1.5 text-sm font-medium transition-colors ${active ? "bg-[#007A74] text-white" : "text-muted hover:text-ink"}`;

  return (
    <div className="space-y-5">
      <PageHeading eyebrow="Portfolio" title="Live Preview"
        description="See your public page exactly as visitors do, or check your unpublished draft before publishing." />
      <div className="card flex flex-wrap items-center gap-3 p-3">
        <div className="flex rounded-lg border border-line bg-bg p-1" role="group" aria-label="Preview source">
          <button type="button" aria-pressed={mode === "published"} disabled={!published}
            title={published ? undefined : "Publish first to preview the live page"}
            onClick={() => setMode("published")} className={`${seg(mode === "published")} disabled:cursor-not-allowed disabled:opacity-50`}>
            Published{published ? "" : " (not live)"}</button>
          <button type="button" aria-pressed={mode === "draft"} onClick={() => setMode("draft")} className={seg(mode === "draft")}>Draft</button>
        </div>
        <div className="flex rounded-lg border border-line bg-bg p-1" role="group" aria-label="Device width">
          <button type="button" aria-pressed={device === "desktop"} onClick={() => setDevice("desktop")} className={`${seg(device === "desktop")} inline-flex items-center gap-1.5`}>
            <Monitor size={15} aria-hidden /> Desktop</button>
          <button type="button" aria-pressed={device === "mobile"} onClick={() => setDevice("mobile")} className={`${seg(device === "mobile")} inline-flex items-center gap-1.5`}>
            <Smartphone size={15} aria-hidden /> Mobile</button>
        </div>
        <button type="button" onClick={() => { setRefreshKey((k) => k + 1); void load(); }}
          className="btn-ghost px-3 py-2" disabled={refreshing}>
          <RefreshCw size={15} aria-hidden className={refreshing ? "animate-spin" : undefined} /> Refresh</button>
        <span className="ml-auto flex flex-wrap items-center gap-2">
          <span className={`rounded-full px-2.5 py-1 text-xs font-semibold ${published ? "bg-success/10 text-success" : "bg-accent-soft text-accent"}`}>
            {status ? (published ? "Live" : "Draft only — not published") : "Checking…"}</span>
          <Link href="/dashboard/preview" className="btn-ghost px-3 py-2"><Rocket size={15} aria-hidden /> Publish</Link>
          <a href={publicUrl} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1.5 rounded-lg bg-[#007A74] px-3 py-2 text-sm font-semibold text-white hover:bg-[#005F59]">
            <ExternalLink size={15} aria-hidden /> Open live</a>
        </span>
      </div>

      {error ? <Alert kind="error">{error}</Alert>
      : !status ? <Spinner label="Loading your preview…" />
      : mode === "published" && published ? (
        <div className="flex justify-center overflow-x-auto rounded-2xl border border-line bg-bg p-2 sm:p-4">
          <iframe key={refreshKey} src={publicUrl} title={`Published public page ${publicUrl}`}
            className={`${frameWidth} h-[75vh] shrink-0 rounded-xl border border-line bg-surface`} />
        </div>
      ) : (
        <div className="space-y-3">
          <p className="text-sm text-muted">Unpublished draft — visitors cannot see this until you publish.
            {device === "mobile" ? " Draft is shown in a phone-width frame; exact mobile breakpoints apply on the published page." : ""}</p>
          <div className="flex justify-center overflow-x-auto rounded-2xl border border-line bg-bg p-2 sm:p-4">
            <div className={`${frameWidth} max-h-[75vh] shrink-0 overflow-y-auto rounded-xl border border-line`}>
              {draft ? <TemplateRenderer data={draft} preview /> : <Spinner label="Loading draft…" />}
            </div>
          </div>
        </div>)}
    </div>);
}
