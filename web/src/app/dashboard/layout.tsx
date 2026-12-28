"use client";

import { Suspense, useEffect, useState, type ReactNode } from "react";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import {
  Activity,
  BarChart3,
  Binary,
  Bot,
  BookOpen,
  Briefcase,
  CheckSquare,
  ChevronRight,
  CircleUserRound,
  Crown,
  Code,
  Cpu,
  FileCode2,
  FlaskConical,
  FolderKanban,
  GitFork,
  Github,
  Globe,
  Inbox,
  LayoutDashboard,
  FileText,
  LayoutTemplate,
  LogOut,
  Menu,
  Network,
  PenTool,
  ScrollText,
  Settings,
  ShieldCheck,
  Terminal,
  TrendingUp,
  Trophy,
  User,
  Users,
  X,
  type LucideIcon,
} from "lucide-react";
import { useAuth } from "@/lib/auth";
import { isSuperAdmin, meApi } from "@/lib/api";
import { NotificationBell } from "@/components/notifications";
import { AskAi } from "@/components/showcase/ask-ai";
import { Spinner } from "@/components/ui";
import { ThemeToggle } from "@/components/theme";
import { activeNavHref } from "@/lib/nav-active";

interface NavItem {
  href: string;
  label: string;
  icon: LucideIcon;
  badge?: string;
  iconClassName?: string;
}

interface NavGroup {
  label: string;
  items: NavItem[];
}

/**
 * Phase 12/13 — dashboard = clone of the legacy raviranjan-os admin
 * panel (frontend/public/admin_cms.html): same sidebar menubar groups,
 * items and order, same dark indigo UI, adapted per-user. Phase 13
 * restored the remaining legacy items (AI Assistant Config, Analytics,
 * Audit Logs, notification bell) on the per-user /me APIs, plus a
 * separate Account tab for username / email verification.
 *
 * Phase 14 — Zoho-Mail-style shell around the same clone (user
 * screenshot 2026-12-28): far-left icon rail (Portfolio selected,
 * future business-growth slots disabled "Soon", profile at bottom),
 * the unchanged admin menubar as second column, main content, and a
 * far-right vertical button rail wired to existing functionality
 * only (notifications, Ask AI, public page, settings, account,
 * theme, lock). Layout only — no feature added or removed.
 */
const navGroups: NavGroup[] = [
  {
    label: "Operating system",
    items: [
      { href: "/dashboard", label: "Dashboard", icon: LayoutDashboard },
      { href: "/dashboard/showcase", label: "Profile & Bio", icon: User },
      { href: "/dashboard/preview", label: "Homepage Builder", icon: LayoutTemplate },
      { href: "/dashboard/resume", label: "Resume", icon: FileText },
      { href: "/dashboard/ai-config", label: "AI Assistant Config", icon: Bot },
      { href: "/dashboard/settings", label: "Site Settings", icon: Settings },
      { href: "/dashboard/account", label: "Account", icon: CircleUserRound },
      { href: "/dashboard/billing", label: "Premium", icon: Crown, badge: "₹199/mo", iconClassName: "text-amber-400" },
    ],
  },
  {
    label: "Engineering",
    items: [
      { href: "/dashboard/showcase#projects", label: "Projects", icon: FolderKanban },
      { href: "/dashboard/showcase#project-editor", label: "Project Editor", icon: FileCode2 },
      { href: "/dashboard/lab", label: "Engineering Lab", icon: FlaskConical },
    ],
  },
  {
    label: "Knowledge & career",
    items: [
      { href: "/dashboard/skills", label: "Skills Matrix", icon: Cpu },
      { href: "/dashboard/experience", label: "Internships & Career", icon: Briefcase },
      { href: "/dashboard/achievements", label: "Achievements & Certs", icon: Trophy },
      { href: "/dashboard/dsa", label: "DSA Notes Repo", icon: Binary },
    ],
  },
  {
    label: "Writing & research",
    items: [
      { href: "/dashboard/writing", label: "Technical Writing", icon: PenTool },
      { href: "/dashboard/research", label: "Research Papers", icon: BookOpen },
      { href: "/dashboard/stories", label: "Contribution Stories", icon: GitFork },
    ],
  },
  {
    label: "Operations & integration",
    items: [
      {
        href: "/dashboard/integrations?provider=GFG",
        label: "GeeksforGeeks (GFG)",
        icon: Terminal,
        iconClassName: "text-emerald-400",
      },
      {
        href: "/dashboard/integrations?provider=LEETCODE",
        label: "LeetCode Sync",
        icon: Code,
        iconClassName: "text-amber-400",
      },
      {
        href: "/dashboard/integrations?provider=GITHUB",
        label: "GitHub Sync",
        icon: Github,
        iconClassName: "text-indigo-400",
      },
      {
        href: "/dashboard/activity",
        label: "Activity Stream",
        icon: Activity,
        iconClassName: "text-purple-400",
      },
      { href: "/dashboard/integrations", label: "Integration Hub", icon: Network },
      { href: "/dashboard/inbox", label: "Contact & CRM", icon: Inbox },
      { href: "/dashboard/analytics", label: "Analytics", icon: BarChart3 },
      { href: "/dashboard/audit-logs", label: "Audit Logs", icon: ScrollText },
    ],
  },
];

function breadcrumbFor(activeHref: string | null, pathname: string): string {
  for (const group of navGroups) {
    for (const item of group.items) {
      if (item.href === activeHref) return item.label;
    }
  }
  if (pathname === "/dashboard/education") return "Internships & Career";
  if (pathname === "/super-admin") return "Super Admin";
  return "Dashboard";
}

function DashboardLayoutInner({ children }: { children: ReactNode }) {
  const { user, loading, logout } = useAuth();
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const [hash, setHash] = useState("");
  useEffect(() => {
    const sync = () => setHash(window.location.hash);
    sync();
    window.addEventListener("hashchange", sync);
    return () => window.removeEventListener("hashchange", sync);
  }, [pathname, searchParams]);
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [avatarUrl, setAvatarUrl] = useState<string | null>(null);

  // Sidebar avatar from the owner's profile (uploaded picture or URL).
  useEffect(() => {
    if (!user) return;
    let cancelled = false;
    meApi
      .getProfile()
      .then((profile) => {
        const url = profile.avatarUrl?.trim();
        if (!cancelled && url && (/^https?:\/\//i.test(url) || /^data:image\//i.test(url))) {
          setAvatarUrl(url);
        }
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, [user]);

  useEffect(() => {
    if (!loading && !user) router.replace("/login");
  }, [loading, user, router]);

  useEffect(() => {
    setSidebarOpen(false);
  }, [pathname, searchParams, hash]);

  if (loading || !user) {
    return (
      <main
        id="main-content"
        tabIndex={-1}
        className="admin-shell flex min-h-screen items-center justify-center px-5"
      >
        <Spinner label="Loading your dashboard…" />
      </main>
    );
  }

  // Phase 16: exactly one active item — query/hash aware matching
  // (see lib/nav-active.ts). Old prefix matching lit up 4-5 items.
  const allHrefs = [
    ...navGroups.flatMap((g) => g.items.map((i) => i.href)),
    ...(isSuperAdmin(user.roles) ? ["/super-admin"] : []),
  ];
  const activeHref = activeNavHref(allHrefs, {
    pathname,
    search: searchParams.toString() ? `?${searchParams.toString()}` : "",
    hash,
  });
  const isActive = (href: string) => href === activeHref;

  const groups: NavGroup[] = isSuperAdmin(user.roles)
    ? [
        ...navGroups,
        {
          label: "Platform",
          items: [{ href: "/super-admin", label: "Super Admin", icon: ShieldCheck }],
        },
      ]
    : navGroups;

  const monogram = user.username.trim().slice(0, 2).toUpperCase() || "?";
  const role = isSuperAdmin(user.roles) ? "SUPER_ADMIN" : "USER";

  const sidebar = (
    <div className="flex h-full flex-col overflow-hidden">
      {/* Brand header — legacy admin_cms.html */}
      <div className="flex h-16 shrink-0 items-center justify-between border-b border-[#232938] px-5">
        <div className="flex items-center space-x-3">
          <div
            aria-hidden
            className="flex h-7 w-7 items-center justify-center rounded-lg bg-indigo-600 text-xs font-bold text-white shadow-md"
          >
            S
          </div>
          <div>
            <div className="flex items-center gap-1.5">
              <span className="text-xs font-semibold tracking-tight text-slate-100">Shilp</span>
              <span className="rounded border border-indigo-500/20 bg-indigo-500/10 px-1 py-0.5 text-[10px] text-indigo-400">
                ADMIN
              </span>
            </div>
            <span className="block text-xs text-slate-500">Personal Developer OS</span>
          </div>
        </div>
        <button
          type="button"
          onClick={() => setSidebarOpen(false)}
          aria-label="Close admin navigation"
          className="rounded-lg bg-[#1f2430] p-1.5 text-slate-400 hover:text-slate-100 lg:hidden"
        >
          <X size={16} aria-hidden />
        </button>
      </div>

      {/* Navigation tree — legacy groups / items / order */}
      <nav
        aria-label="Dashboard"
        className="flex-1 space-y-6 overflow-y-auto px-2.5 py-4 text-[13px]"
      >
        {groups.map((group) => (
          <div key={group.label}>
            <span className="mb-1.5 block px-3 font-mono text-[10px] font-semibold uppercase tracking-[0.16em] text-slate-500">
              {group.label}
            </span>
            <div className="space-y-0.5">
              {group.items.map((item) => {
                const active = isActive(item.href);
                return (
                  <Link
                    key={`${item.label}-${item.href}`}
                    href={item.href}
                    aria-current={active ? "page" : undefined}
                    className={`group relative flex w-full items-center justify-between rounded-xl px-3 py-2 font-medium transition duration-150 ${
                      active
                        ? "border border-indigo-400/40 bg-indigo-500/15 text-indigo-200 shadow-glow"
                        : "border border-transparent text-slate-400 hover:translate-x-0.5 hover:border-admin-line hover:bg-admin-hover hover:text-slate-100"
                    }`}
                  >
                    <span className="flex items-center space-x-2.5">
                      {active && <span aria-hidden className="absolute left-0 top-1/2 h-5 w-1 -translate-y-1/2 rounded-r-full bg-indigo-400" />}
                      <item.icon size={17} aria-hidden className={item.iconClassName} />
                      <span>{item.label}</span>
                    </span>
                    {item.badge && (
                      <span className="rounded-full border border-emerald-500/20 bg-emerald-500/10 px-1.5 py-0.5 text-[10px] text-emerald-400">
                        {item.badge}
                      </span>
                    )}
                  </Link>
                );
              })}
            </div>
          </div>
        ))}
      </nav>

      {/* Footer user pill — legacy admin_cms.html */}
      <div className="shrink-0 border-t border-[#232938] p-3">
        <div className="flex items-center justify-between">
          <div className="flex min-w-0 items-center space-x-2.5">
            {avatarUrl ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img
                src={avatarUrl}
                alt=""
                width={28}
                height={28}
                className="h-7 w-7 shrink-0 rounded-full border border-indigo-500/30 object-cover"
              />
            ) : (
              <div
                aria-hidden
                className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full border border-indigo-500/30 bg-indigo-500/20 text-xs font-bold text-indigo-400"
              >
                {monogram}
              </div>
            )}
            <div className="min-w-0">
              <p className="truncate text-xs font-medium text-slate-100">@{user.username}</p>
              <p className="text-xs text-slate-500">{role}</p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => void logout()}
            title="Lock Admin & Return to Public Site"
            className="flex items-center space-x-1 rounded-lg border border-[#232938] bg-[#1f2430] px-2 py-1 text-xs text-slate-400 transition-colors hover:border-rose-500/30 hover:text-rose-400"
          >
            <LogOut size={12} aria-hidden />
            <span>Lock</span>
          </button>
        </div>
      </div>
    </div>
  );


  const futureSlots: { label: string; icon: LucideIcon }[] = [
    { label: "Growth", icon: TrendingUp },
    { label: "Customers", icon: Users },
    { label: "Tasks", icon: CheckSquare },
  ];

  const avatar = avatarUrl ? (
    // eslint-disable-next-line @next/next/no-img-element
    <img
      src={avatarUrl}
      alt=""
      width={32}
      height={32}
      className="h-8 w-8 shrink-0 rounded-full border border-indigo-500/30 object-cover"
    />
  ) : (
    <div
      aria-hidden
      className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-indigo-500/30 bg-indigo-500/20 text-xs font-bold text-indigo-400"
    >
      {monogram}
    </div>
  );

  /* Zone 1 — far-left icon rail (Zoho Mail style): Portfolio selected
     where Mail was, future-feature slots where Calendar/ToDo were,
     profile at the bottom. */
  const iconRail = (
    <nav
      aria-label="Modules"
      className="sticky top-0 hidden h-screen w-16 shrink-0 flex-col items-center border-r border-admin-line bg-admin-canvas shadow-raised py-3 lg:flex"
    >
      <Link
        href="/dashboard"
        aria-current="page"
        title="Portfolio"
        className="flex w-14 flex-col items-center gap-1 rounded-xl border border-indigo-500/30 bg-indigo-500/10 px-1 py-2 text-indigo-300"
      >
        <LayoutDashboard size={20} aria-hidden />
        <span className="text-[10px] font-semibold leading-none">Portfolio</span>
      </Link>
      <div className="mt-3 flex flex-col items-center gap-1">
        {futureSlots.map((slot) => (
          <Link
            key={slot.label}
            href="/dashboard/billing"
            title={`${slot.label} — Premium module, coming soon`}
            aria-label={`${slot.label}, Premium module coming soon. View Premium plans`}
            className="flex w-14 flex-col items-center gap-1 rounded-xl px-1 py-2 text-slate-500 transition-colors hover:bg-[#161924] hover:text-slate-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
          >
            <slot.icon size={20} aria-hidden />
            <span className="text-[10px] font-medium leading-none">{slot.label}</span>
            <span className="rounded-full border border-amber-400/30 bg-amber-400/10 px-1 py-px text-[8px] font-semibold uppercase tracking-wide text-amber-400">
              Premium
            </span>
          </Link>
        ))}
      </div>
      <div className="mt-auto flex flex-col items-center gap-1">
        <Link
          href="/dashboard/showcase"
          title={`Profile — @${user.username}`}
          aria-label={`Profile, @${user.username}`}
          className="flex w-14 flex-col items-center gap-1 rounded-xl px-1 py-2 text-slate-400 transition-colors hover:bg-[#161924] hover:text-slate-100"
        >
          {avatar}
          <span className="max-w-full truncate text-[10px] font-medium leading-none">
            @{user.username}
          </span>
        </Link>
      </div>
    </nav>
  );

  /* Zone 4 — far-right vertical button rail (Zoho Mail style), wired
     to existing functionality only. */
  const railButton =
    "flex h-10 w-10 items-center justify-center rounded-xl text-slate-400 transition-colors hover:bg-[#161924] hover:text-slate-100";
  const actionRail = (
    <div
      aria-label="Quick actions"
      className="sticky top-0 hidden h-screen w-14 shrink-0 flex-col items-center gap-1 border-l border-admin-line bg-admin-canvas shadow-raised py-3 lg:flex"
    >
      <NotificationBell rail />
      <AskAi username={user.username} ownerName={user.username} rail />
      <Link href={`/u/${user.username}`} title="Open public page" aria-label="Open public page" className={railButton}>
        <Globe size={20} aria-hidden />
      </Link>
      <Link href="/dashboard/settings" title="Site Settings" aria-label="Site Settings" aria-current={pathname === "/dashboard/settings" ? "page" : undefined} className={`${railButton} ${pathname === "/dashboard/settings" ? "bg-indigo-500/15 text-indigo-300 shadow-glow" : ""}`}>
        <Settings size={20} aria-hidden />
      </Link>
      <Link href="/dashboard/account" title="Account" aria-label="Account" aria-current={pathname === "/dashboard/account" ? "page" : undefined} className={`${railButton} ${pathname === "/dashboard/account" ? "bg-indigo-500/15 text-indigo-300 shadow-glow" : ""}`}>
        <CircleUserRound size={20} aria-hidden />
      </Link>
      <Link href="/dashboard/billing" title="Premium" aria-label="Premium plans" aria-current={pathname === "/dashboard/billing" ? "page" : undefined} className={`${railButton} text-amber-400 hover:text-amber-300 ${pathname === "/dashboard/billing" ? "bg-amber-400/15 shadow-glow" : ""}`}>
        <Crown size={20} aria-hidden />
      </Link>
      <div className="mt-auto flex flex-col items-center gap-1">
        <ThemeToggle />
        <button
          type="button"
          onClick={() => void logout()}
          title="Lock Admin & Return to Public Site"
          aria-label="Lock and log out"
          className={`${railButton} hover:text-rose-400`}
        >
          <LogOut size={20} aria-hidden />
        </button>
      </div>
    </div>
  );

  /* Mobile: far-left rail becomes a bottom bar; right rail folds into
     the header (notification bell stays there below lg). */
  const mobileBar = (
    <nav
      aria-label="Modules"
      className="fixed inset-x-0 bottom-0 z-30 flex items-stretch justify-around border-t border-[#232938] bg-[#0a0a12]/95 backdrop-blur lg:hidden"
    >
      <Link
        href="/dashboard"
        aria-current="page"
        className="flex flex-1 flex-col items-center gap-0.5 py-2 text-indigo-300"
      >
        <LayoutDashboard size={20} aria-hidden />
        <span className="text-[10px] font-semibold leading-none">Portfolio</span>
      </Link>
      {futureSlots.map((slot) => (
        <Link
          key={slot.label}
          href="/dashboard/billing"
          aria-label={`${slot.label}, Premium module coming soon. View Premium plans`}
          className="flex flex-1 flex-col items-center gap-0.5 py-2 text-slate-500"
        >
          <slot.icon size={20} aria-hidden />
          <span className="text-[10px] font-medium leading-none">{slot.label} · Premium</span>
        </Link>
      ))}
      <Link
        href="/dashboard/showcase"
        aria-label={`Profile, @${user.username}`}
        className="flex flex-1 flex-col items-center gap-0.5 py-2 text-slate-400"
      >
        {avatar}
        <span className="max-w-full truncate px-1 text-[10px] font-medium leading-none">
          @{user.username}
        </span>
      </Link>
    </nav>
  );

  return (
    <div className="admin-shell flex min-h-screen font-sans">
      {iconRail}
      {/* Mobile backdrop */}
      {sidebarOpen && (
        <button
          type="button"
          aria-label="Close admin navigation"
          onClick={() => setSidebarOpen(false)}
          className="fixed inset-0 z-30 bg-black/70 backdrop-blur-sm lg:hidden"
        />
      )}

      {/* Sidebar: drawer on mobile, fixed on desktop (legacy) */}
      <aside
        className={`fixed inset-y-0 left-0 z-40 h-full w-64 shrink-0 border-r border-admin-line bg-admin-panel shadow-raised transition-transform duration-200 ease-in-out lg:sticky lg:top-0 lg:h-screen lg:translate-x-0 ${
          sidebarOpen ? "translate-x-0" : "-translate-x-full"
        }`}
      >
        {sidebar}
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        {/* Top header — legacy breadcrumb bar, no extra product chrome */}
        <header className="sticky top-0 z-10 flex min-h-16 flex-wrap items-center justify-between gap-2 border-b border-admin-line bg-admin-panel/85 px-3 py-2 shadow-card backdrop-blur-xl sm:px-6 lg:px-8">
          <div className="flex items-center space-x-2 text-xs text-slate-400">
            <button
              type="button"
              onClick={() => setSidebarOpen(true)}
              aria-label="Open admin navigation"
              className="mr-1 rounded-lg border border-[#232938] bg-[#161924] p-2 text-slate-200 lg:hidden"
            >
              <Menu size={16} aria-hidden />
            </button>
            <span className="hidden sm:inline">Shilp</span>
            <ChevronRight size={12} aria-hidden className="hidden text-slate-600 sm:inline" />
            <span className="font-medium capitalize text-slate-100">
              {breadcrumbFor(activeHref, pathname)}
            </span>
          </div>
          <div className="flex items-center gap-2 text-xs">
            <span className="lg:hidden">
              <NotificationBell />
            </span>
            <ThemeToggle />
            <Link
              href={`/u/${user.username}`}
              className="rounded-lg border border-[#232938] bg-[#161924] px-2.5 py-1.5 text-slate-300 transition-colors hover:border-indigo-500/40 hover:text-slate-100"
            >
              /u/{user.username}
            </Link>
          </div>
        </header>

        <main
          id="main-content"
          tabIndex={-1}
          className="mx-auto w-full max-w-7xl flex-1 animate-fade-up p-3 pb-16 sm:p-6 lg:p-8"
        >
          {children}
        </main>
      </div>

      {actionRail}
      {mobileBar}
    </div>
  );
}

export default function DashboardLayout({ children }: { children: ReactNode }) {
  return (
    <Suspense
      fallback={
        <main className="admin-shell flex min-h-screen items-center justify-center px-5">
          <Spinner label="Loading your dashboard…" />
        </main>
      }
    >
      <DashboardLayoutInner>{children}</DashboardLayoutInner>
    </Suspense>
  );
}
