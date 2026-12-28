"use client";

/**
 * Sidebar active-portfolio switcher: shows which portfolio the
 * dashboard content editors are editing and lets the owner switch.
 * The selection persists in localStorage (veyra_active_portfolio_id)
 * and the API client sends it as X-Portfolio-Id on /me content
 * requests; no selection means the default portfolio.
 *
 * Switching reloads the page so every already-mounted content editor
 * re-reads under the new portfolio instead of showing the previous
 * portfolio's data. A stored id that no longer exists (deleted, locked
 * after a downgrade, or another account's) is cleared and the page
 * reloads once onto the default portfolio.
 */
import { useEffect, useState } from "react";
import Link from "next/link";
import { Layers } from "lucide-react";
import {
  ACTIVE_PORTFOLIO_EVENT,
  getActivePortfolioId,
  isLockedPortfolio,
  portfoliosApi,
  setActivePortfolioId,
  type Portfolio,
} from "@/lib/api";

export function ActivePortfolioSwitcher() {
  const [portfolios, setPortfolios] = useState<Portfolio[] | null>(null);
  const [activeId, setActiveId] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    portfoliosApi
      .list()
      .then((list) => {
        if (cancelled) return;
        const safe = Array.isArray(list?.portfolios) ? list.portfolios : [];
        const stored = getActivePortfolioId();
        const storedPortfolio = stored
          ? safe.find((portfolio) => portfolio.id === stored)
          : undefined;
        if (stored && (!storedPortfolio || isLockedPortfolio(storedPortfolio))) {
          // Stale selection: content on this page may already have been
          // read under it. Clear and reload once onto the default.
          setActivePortfolioId(null);
          window.location.reload();
          return;
        }
        setPortfolios(safe);
        setActiveId(stored);
      })
      .catch(() => {
        // Portfolios unavailable (backend down): hide the switcher; the
        // dashboard keeps editing the default portfolio.
        if (!cancelled) setPortfolios([]);
      });
    const onChanged = (event: Event) => {
      setActiveId((event as CustomEvent<string | null>).detail ?? null);
    };
    window.addEventListener(ACTIVE_PORTFOLIO_EVENT, onChanged);
    return () => {
      cancelled = true;
      window.removeEventListener(ACTIVE_PORTFOLIO_EVENT, onChanged);
    };
  }, []);

  if (!portfolios || portfolios.length === 0) return null;

  const defaultPortfolio =
    portfolios.find((portfolio) => portfolio.isDefault) ?? portfolios[0];
  const effectiveId = activeId ?? defaultPortfolio.id;

  function choose(id: string) {
    if (id === effectiveId) return;
    const target = portfolios?.find((portfolio) => portfolio.id === id);
    if (!target || isLockedPortfolio(target)) return;
    setActivePortfolioId(id);
    // Re-read every content editor under the newly selected portfolio.
    window.location.reload();
  }

  return (
    <div className="border-b border-line px-5 py-3">
      <label
        htmlFor="active-portfolio-switcher"
        className="mb-1.5 block text-[11px] font-semibold uppercase tracking-[0.14em] text-faint"
      >
        Editing portfolio
      </label>
      <div className="flex items-center gap-2">
        <Layers size={16} aria-hidden className="shrink-0 text-[#007A74]" />
        <select
          id="active-portfolio-switcher"
          value={effectiveId}
          onChange={(e) => choose(e.target.value)}
          className="min-w-0 flex-1 rounded-lg border border-line bg-raised px-2 py-1.5 text-[13px] font-medium text-ink"
        >
          {portfolios.map((portfolio) => {
            const locked = isLockedPortfolio(portfolio);
            return (
              <option key={portfolio.id} value={portfolio.id} disabled={locked}>
                {portfolio.name}
                {portfolio.isDefault ? " (default)" : ""}
                {locked ? " (locked)" : ""}
              </option>
            );
          })}
        </select>
      </div>
      <p className="mt-1.5 text-xs">
        <Link href="/dashboard/portfolios" className="font-medium text-muted hover:text-ink">
          My Portfolios
        </Link>
        <span className="text-faint"> · content pages edit the selected portfolio</span>
      </p>
    </div>
  );
}
