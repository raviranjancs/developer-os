"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  Bot,
  CreditCard,
  Eye,
  KeyRound,
  LogOut,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  Sparkles,
  UserCheck,
  Users,
  type LucideIcon,
} from "lucide-react";
import { ApiError, superAdminApi, type SuperAdminOverview } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { Alert, Logo, Spinner } from "@/components/ui";
import { ThemeToggle } from "@/components/theme";

/**
 * Phase 8 super-admin overview: platform totals from
 * GET /api/v1/super-admin/overview. Access is decided by the server —
 * a 403 renders an honest "no access" state. The dashboard only links
 * here when the session roles already include SUPER_ADMIN, but this
 * page never assumes that; it asks the API and shows what it says.
 */

const numberFormat = new Intl.NumberFormat("en-IN");

interface StatDef {
  key: keyof SuperAdminOverview;
  label: string;
  hint: string;
  icon: LucideIcon;
}

const STATS: StatDef[] = [
  { key: "totalUsers", label: "Total users", hint: "Registered accounts", icon: Users },
  { key: "activeUsers", label: "Active users", hint: "Active accounts, per the server", icon: UserCheck },
  { key: "publishedPortfolios", label: "Published portfolios", hint: "Showcase pages currently live", icon: Eye },
  { key: "totalTransactions", label: "Transactions", hint: "All billing transactions", icon: CreditCard },
  { key: "paidTransactions", label: "Paid transactions", hint: "Transactions settled as paid", icon: CreditCard },
  { key: "totalEntitlements", label: "Entitlements", hint: "Template access grants", icon: KeyRound },
  { key: "aiCallsLast30Days", label: "AI calls · 30 days", hint: "AI Studio generations, last 30 days", icon: Bot },
];

type LoadState =
  | { kind: "loading" }
  | { kind: "ready"; data: SuperAdminOverview }
  | { kind: "forbidden" }
  | { kind: "error"; message: string };

export default function SuperAdminPage() {
  const { user, loading: authLoading, logout } = useAuth();
  const router = useRouter();
  const [state, setState] = useState<LoadState>({ kind: "loading" });

  useEffect(() => {
    if (!authLoading && !user) router.replace("/login");
  }, [authLoading, user, router]);

  const load = useCallback(async () => {
    setState({ kind: "loading" });
    try {
      setState({ kind: "ready", data: await superAdminApi.overview() });
    } catch (err) {
      if (err instanceof ApiError && err.status === 403) {
        setState({ kind: "forbidden" });
      } else if (err instanceof ApiError && err.status === 404) {
        setState({
          kind: "error",
          message:
            "The super-admin overview is not available on the server yet. No platform numbers can be shown until that endpoint is enabled.",
        });
      } else {
        setState({
          kind: "error",
          message:
            err instanceof Error
              ? err.message
              : "Could not load the platform overview. Please try again.",
        });
      }
    }
  }, []);

  useEffect(() => {
    if (user) void load();
  }, [user, load]);

  return (
    <div className="min-h-screen">
      <header className="border-b border-line bg-surface">
        <div className="mx-auto flex max-w-5xl flex-wrap items-center gap-x-4 gap-y-2 px-5 py-4 sm:px-8">
          <Logo href="/dashboard" />
          <span className="badge">
            <ShieldCheck size={12} aria-hidden /> Super admin
          </span>
          <div className="ml-auto flex items-center gap-2.5">
            {user && (
              <span className="hidden text-sm text-muted sm:inline">@{user.username}</span>
            )}
            <ThemeToggle />
            <Link href="/dashboard" className="btn-ghost px-3.5 py-2">
              Dashboard
            </Link>
            {user && (
              <button type="button" onClick={() => void logout()} className="btn-ghost px-3.5 py-2">
                <LogOut size={15} aria-hidden /> Log out
              </button>
            )}
          </div>
        </div>
      </header>

      <main id="main-content" tabIndex={-1} className="mx-auto w-full max-w-5xl px-5 py-8 sm:px-8 sm:py-10">
        <p className="eyebrow">Super admin</p>
        <h1 className="mt-2 font-serif text-4xl leading-tight tracking-tight">
          Platform overview
        </h1>
        <p className="mt-2 max-w-xl text-sm leading-relaxed text-muted">
          Live totals for the whole Shilp platform, as reported by the server.
        </p>

        <div className="mt-8">
          {authLoading || !user || state.kind === "loading" ? (
            <Spinner label="Loading platform overview…" />
          ) : state.kind === "forbidden" ? (
            <div className="card px-6 py-12 text-center">
              <ShieldAlert size={32} aria-hidden className="mx-auto text-faint" />
              <h2 className="mt-4 font-serif text-2xl tracking-tight">
                You don&rsquo;t have super-admin access
              </h2>
              <p className="mx-auto mt-2 max-w-md text-sm leading-relaxed text-muted">
                The server refused this request (403) for @{user.username}.
                Platform totals are only visible to accounts with the
                super-admin role. If you believe your account should have
                that role, ask a platform administrator to grant it.
              </p>
              <Link href="/dashboard" className="btn-primary mt-6 px-4 py-2.5">
                Back to your dashboard
              </Link>
            </div>
          ) : state.kind === "error" ? (
            <div className="space-y-4">
              <Alert kind="error">{state.message}</Alert>
              <button type="button" onClick={() => void load()} className="btn-ghost px-3.5 py-2">
                <RefreshCw size={15} aria-hidden /> Try again
              </button>
            </div>
          ) : (
            <>
              <dl className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
                {STATS.map((stat) => (
                  <div key={stat.key} className="card p-5">
                    <dt className="flex items-center gap-2 font-mono text-[11px] uppercase tracking-wider text-faint">
                      <stat.icon size={14} aria-hidden className="text-accent" />
                      {stat.label}
                    </dt>
                    <dd className="mt-2 font-serif text-4xl leading-none">
                      {numberFormat.format(state.data[stat.key])}
                    </dd>
                    <dd className="mt-1.5 text-xs leading-relaxed text-muted">{stat.hint}</dd>
                  </div>
                ))}
                <div className="rounded-xl border border-dashed border-line p-5">
                  <p className="flex items-center gap-2 font-mono text-[11px] uppercase tracking-wider text-faint">
                    <Sparkles size={14} aria-hidden /> More admin tools
                  </p>
                  <p className="mt-2 text-sm leading-relaxed text-muted">
                    This overview is read-only for now. User, template, and
                    billing management will join it as those admin APIs ship.
                  </p>
                </div>
              </dl>
              <button
                type="button"
                onClick={() => void load()}
                className="btn-ghost mt-6 px-3.5 py-2"
              >
                <RefreshCw size={15} aria-hidden /> Refresh totals
              </button>
            </>
          )}
        </div>
      </main>
    </div>
  );
}
