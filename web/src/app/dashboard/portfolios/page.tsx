"use client";

/**
 * My Portfolios — list/create/duplicate/delete/publish portfolios and
 * select which one the dashboard content editors edit (persisted as
 * veyra_active_portfolio_id; sent as X-Portfolio-Id on /me content
 * requests). Free: 1 portfolio, Premium: up to 5; over-limit portfolios
 * after a downgrade show as Locked with an upgrade note.
 */
import { useAuth } from "@/lib/auth";
import { PortfolioProjects } from "@/components/portfolio-projects";
import { Spinner } from "@/components/ui";

export default function MyPortfoliosPage() {
  const { user, loading } = useAuth();
  if (loading || !user) return <Spinner label="Loading your portfolios…" />;
  return <PortfolioProjects username={user.username} />;
}
