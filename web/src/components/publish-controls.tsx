"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import {
  Check,
  Copy,
  ExternalLink,
  Eye,
  EyeOff,
  Rocket,
} from "lucide-react";
import {
  ACTIVE_PORTFOLIO_EVENT,
  ApiError,
  getActivePortfolioId,
  isLockedPortfolio,
  portfolioApi,
  portfoliosApi,
  type Portfolio,
  type PortfolioStatus,
} from "@/lib/api";
import { Alert, Spinner } from "@/components/ui";

function formatPublishedAt(iso: string | null): string | null {
  if (!iso) return null;
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return null;
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: "medium",
    timeStyle: "short",
  }).format(date);
}

/**
 * Publish controls for the portfolio being edited: status badge,
 * publish / re-publish / unpublish, draft preview, and the public URL
 * with copy + open actions. Self-contained — used on the dashboard
 * overview and the Showcase editor.
 *
 * With an active portfolio selected (veyra_active_portfolio_id) these
 * controls act on that portfolio via /me/portfolios/{id}/publish, so
 * publishing from a content page can never accidentally publish the
 * default portfolio instead. With no selection they use the singular
 * /me/portfolio endpoints (the default portfolio).
 */

function statusFromPortfolio(portfolio: Portfolio): PortfolioStatus {
  return {
    username: "",
    status: portfolio.status,
    templateKey: portfolio.templateKey,
    publishedAt: portfolio.publishedAt,
    publicUrl: portfolio.publicUrl,
  };
}
export function PublishControls() {
  const [status, setStatus] = useState<PortfolioStatus | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState<"publish" | "unpublish" | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);
  const [activePortfolio, setActivePortfolio] = useState<Portfolio | null>(null);

  const load = useCallback(async () => {
    try {
      const activeId = getActivePortfolioId();
      if (activeId) {
        const list = await portfoliosApi.list();
        const active = list.portfolios.find((portfolio) => portfolio.id === activeId);
        if (active && !isLockedPortfolio(active)) {
          setActivePortfolio(active);
          setStatus(statusFromPortfolio(active));
          return;
        }
        setActivePortfolio(null);
      } else {
        setActivePortfolio(null);
      }
      setStatus(await portfolioApi.status());
    } catch (err) {
      setError(
        err instanceof Error ? err.message : "Could not load your publishing status.",
      );
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
    const onChanged = () => void load();
    window.addEventListener(ACTIVE_PORTFOLIO_EVENT, onChanged);
    return () => window.removeEventListener(ACTIVE_PORTFOLIO_EVENT, onChanged);
  }, [load]);

  async function act(kind: "publish" | "unpublish") {
    setBusy(kind);
    setError(null);
    setNotice(null);
    try {
      const next = activePortfolio
        ? statusFromPortfolio(
            kind === "publish"
              ? await portfoliosApi.publish(activePortfolio.id)
              : await portfoliosApi.unpublish(activePortfolio.id),
          )
        : kind === "publish"
          ? await portfolioApi.publish()
          : await portfolioApi.unpublish();
      setStatus(next);
      setNotice(
        kind === "publish"
          ? `Published. Your public page is live at ${next.publicUrl}.`
          : "Unpublished. Your public page is offline; your draft is untouched.",
      );
    } catch (err) {
      // A 400 here is actionable (e.g. profile missing full name/headline) —
      // surface the backend's message verbatim.
      if (err instanceof ApiError && err.status === 400) {
        setError(err.message);
      } else {
        setError(
          err instanceof Error
            ? err.message
            : kind === "publish"
              ? "Could not publish your page."
              : "Could not unpublish your page.",
        );
      }
    } finally {
      setBusy(null);
    }
  }

  async function copyUrl(publicUrl: string) {
    const absolute =
      typeof window !== "undefined" ? `${window.location.origin}${publicUrl}` : publicUrl;
    try {
      await navigator.clipboard.writeText(absolute);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 2000);
    } catch {
      setError(`Copy failed — your public URL is ${absolute}`);
    }
  }

  const published = status?.status === "PUBLISHED";
  const publishedAt = formatPublishedAt(status?.publishedAt ?? null);

  return (
    <section className="card p-6" aria-label="Publishing">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="eyebrow">Publishing</p>
          <h2 className="mt-2 font-serif text-2xl tracking-tight">
            {activePortfolio ? `“${activePortfolio.name}” public page` : "Your public page"}
          </h2>
        </div>
        {status &&
          (published ? (
            <span className="inline-flex items-center gap-1.5 rounded-full border border-success/40 bg-success/10 px-2.5 py-1 text-xs font-semibold text-success">
              <span className="h-1.5 w-1.5 rounded-full bg-success" aria-hidden />
              Published
            </span>
          ) : (
            <span className="badge">Draft</span>
          ))}
      </div>

      {loading ? (
        <div className="mt-5">
          <Spinner label="Loading publishing status…" />
        </div>
      ) : status ? (
        <>
          <p className="mt-3 max-w-xl text-sm leading-relaxed text-muted">
            {published
              ? `Live at the address below${publishedAt ? ` since ${publishedAt}` : ""}. Edits stay in your draft until you re-publish.`
              : publishedAt
                ? `Currently offline — last published ${publishedAt}. Your draft is saved and ready whenever you are.`
                : "Not published yet. Preview your draft, then publish it under your username when it reads the way you want."}
          </p>

          <div className="mt-5 flex flex-wrap items-center gap-2.5">
            <code className="rounded border border-line bg-bg px-3 py-2 font-mono text-sm text-ink">
              {status.publicUrl}
            </code>
            <button
              type="button"
              onClick={() => void copyUrl(status.publicUrl)}
              className="btn-ghost px-3.5 py-2"
              aria-live="polite"
            >
              {copied ? <Check size={15} aria-hidden /> : <Copy size={15} aria-hidden />}
              {copied ? "Copied" : "Copy link"}
            </button>
            {published && (
              <a
                href={status.publicUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="btn-ghost px-3.5 py-2"
              >
                <ExternalLink size={15} aria-hidden /> Open live page<span className="sr-only"> (opens in a new tab)</span>
              </a>
            )}
          </div>

          {error && (
            <div className="mt-5">
              <Alert kind="error">{error}</Alert>
            </div>
          )}
          {notice && (
            <div className="mt-5">
              <Alert kind="success">{notice}</Alert>
            </div>
          )}

          <div className="mt-6 flex flex-wrap items-center gap-3 border-t border-line pt-5">
            <button
              type="button"
              onClick={() => void act("publish")}
              disabled={busy !== null}
              className="btn-primary"
            >
              <Rocket size={15} aria-hidden />
              {busy === "publish"
                ? "Publishing…"
                : published
                  ? "Re-publish changes"
                  : "Publish Showcase"}
            </button>
            <Link href="/dashboard/preview" className="btn-ghost">
              <Eye size={15} aria-hidden /> Preview draft
            </Link>
            {published && (
              <button
                type="button"
                onClick={() => void act("unpublish")}
                disabled={busy !== null}
                className="btn-ghost text-danger hover:border-danger/50"
              >
                <EyeOff size={15} aria-hidden />
                {busy === "unpublish" ? "Unpublishing…" : "Unpublish"}
              </button>
            )}
          </div>
        </>
      ) : (
        <div className="mt-5 space-y-4">
          {error && <Alert kind="error">{error}</Alert>}
          <button
            type="button"
            onClick={() => {
              setLoading(true);
              setError(null);
              void load();
            }}
            className="btn-ghost"
          >
            Try again
          </button>
        </div>
      )}
    </section>
  );
}
