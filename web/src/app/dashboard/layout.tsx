"use client";

import { Suspense, useEffect, useState, type ReactNode } from "react";
import { brand } from "@/lib/brand";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import {
  Activity, BarChart3, Binary, Bot, BookOpen, Briefcase, Building2, CheckSquare,
  ChevronRight, CircleUserRound, Crown, Code, Cpu, Eye, FileCode2,
  FlaskConical, FolderKanban, GitFork, Github, Globe, Inbox,
  LayoutDashboard, FileText, LayoutTemplate, LogOut, Menu, Network,
  PenTool, ScrollText, Settings, ShieldCheck, Terminal, TrendingUp,
  Trophy, User, Users, X, type LucideIcon,
} from "lucide-react";
import { useAuth } from "@/lib/auth";
import { isSuperAdmin, meApi } from "@/lib/api";
import { NotificationBell } from "@/components/notifications";
import { LazyAskAiRail } from "@/components/showcase/lazy-public-widgets";
import { Spinner } from "@/components/ui";
import { ThemeToggle } from "@/components/theme";
import { activeNavHref } from "@/lib/nav-active";
import { WorkspaceSwitcher } from "@/components/workspace-switcher";

interface NavItem { href: string; label: string; icon: LucideIcon; badge?: string; soon?: boolean }
interface NavGroup { label: string; items: NavItem[] }

/**
 * Phase 3 — ONE clear sidebar (replaces the Phase 14 Zoho icon rail +
 * admin sidebar + right action rail). Same routes/functions, grouped:
 * Portfolio modules, Connect, Coming soon (Growth/Customers/Tasks),
 * Account & settings (Premium/Account/Settings). Solid blue #007A74
 * active item, no gradients/glow. Notifications, Ask AI, theme and
 * profile live in the topbar; mobile gets a drawer + bottom nav.
 */
const navGroups: NavGroup[] = [
  { label: "Portfolio", items: [
    { href: "/dashboard", label: "Dashboard", icon: LayoutDashboard },
    { href: "/dashboard/showcase", label: "Profile & Bio", icon: User },
    { href: "/dashboard/preview", label: "Homepage Builder", icon: LayoutTemplate },
    { href: "/dashboard/live-preview", label: "Live Preview", icon: Eye },
    { href: "/dashboard/resume", label: "Resume", icon: FileText },
    { href: "/dashboard/showcase#projects", label: "Projects", icon: FolderKanban },
    { href: "/dashboard/showcase#project-editor", label: "Project Editor", icon: FileCode2 },
    { href: "/dashboard/skills", label: "Skills", icon: Cpu },
    { href: "/dashboard/experience", label: "Internships & Career", icon: Briefcase },
    { href: "/dashboard/achievements", label: "Achievements & Certs", icon: Trophy },
    { href: "/dashboard/dsa", label: "DSA Notes Repo", icon: Binary },
    { href: "/dashboard/lab", label: "Engineering Lab", icon: FlaskConical },
    { href: "/dashboard/writing", label: "Technical Writing", icon: PenTool },
    { href: "/dashboard/research", label: "Research Papers", icon: BookOpen },
    { href: "/dashboard/stories", label: "Contribution Stories", icon: GitFork },
  ]},
  { label: "Connect & activity", items: [
    { href: "/dashboard/integrations?provider=GITHUB", label: "GitHub Sync", icon: Github },
    { href: "/dashboard/integrations?provider=LEETCODE", label: "LeetCode Sync", icon: Code },
    { href: "/dashboard/integrations?provider=GFG", label: "GeeksforGeeks (GFG)", icon: Terminal },
    { href: "/dashboard/integrations", label: "Integration Hub", icon: Network },
    { href: "/dashboard/activity", label: "Activity Stream", icon: Activity },
    { href: "/dashboard/inbox", label: "Contact & CRM", icon: Inbox },
    { href: "/dashboard/analytics", label: "Analytics", icon: BarChart3 },
    { href: "/dashboard/audit-logs", label: "Audit Logs", icon: ScrollText },
  ]},
  { label: "Social", items: [
    { href: "/social", label: "My Posts & Saved", icon: Users },
    { href: "/social/create", label: "Create Post", icon: PenTool },
  ]},
  { label: "Business", items: [
    { href: "/dashboard/organizations", label: "Organizations", icon: Building2 },
    { href: "/dashboard/business", label: "Create Business Portfolio", icon: Briefcase },
  ]},
  { label: "Coming soon", items: [
    { href: "/dashboard/billing", label: "Growth", icon: TrendingUp, badge: "Soon", soon: true },
    { href: "/dashboard/billing", label: "Customers", icon: Users, badge: "Soon", soon: true },
    { href: "/dashboard/billing", label: "Tasks", icon: CheckSquare, badge: "Soon", soon: true },
  ]},
  { label: "Account & settings", items: [
    { href: "/dashboard/billing", label: "Premium", icon: Crown, badge: "₹199/mo" },
    { href: "/dashboard/ai-config", label: "AI Assistant Config", icon: Bot },
    { href: "/dashboard/settings", label: "Site Settings", icon: Settings },
    { href: "/dashboard/account", label: "Account", icon: CircleUserRound },
  ]},
];

function breadcrumbFor(activeHref: string | null, pathname: string): string {
  for (const g of navGroups) for (const i of g.items) if (i.href === activeHref && !i.soon) return i.label;
  if (pathname === "/dashboard/education") return "Internships & Career";
  if (pathname === "/super-admin") return "Super Admin";
  return "Dashboard";
}

function DashboardLayoutInner({ children }: { children: ReactNode }) {
  const { user, loading, logout } = useAuth();
  const router = useRouter(); const pathname = usePathname(); const searchParams = useSearchParams();
  const [hash, setHash] = useState("");
  useEffect(() => { const sync = () => setHash(window.location.hash); sync();
    window.addEventListener("hashchange", sync);
    return () => window.removeEventListener("hashchange", sync); }, [pathname, searchParams]);
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [avatarUrl, setAvatarUrl] = useState<string | null>(null);
  useEffect(() => { if (!user) return; let cancelled = false;
    meApi.getProfile().then((p) => { const url = p.avatarUrl?.trim();
      if (!cancelled && url && (/^https?:\/\//i.test(url) || /^data:image\//i.test(url))) setAvatarUrl(url);
    }).catch(() => undefined); return () => { cancelled = true; }; }, [user]);
  useEffect(() => { if (!loading && !user) router.replace("/login"); }, [loading, user, router]);
  useEffect(() => { setSidebarOpen(false); }, [pathname, searchParams, hash]);

  if (loading || !user) return (
    <main id="main-content" tabIndex={-1} className="admin-shell flex min-h-screen items-center justify-center px-5">
      <Spinner label="Loading your dashboard…" /></main>);

  const allHrefs = [...navGroups.flatMap((g) => g.items.filter((i) => !i.soon).map((i) => i.href)),
    ...(isSuperAdmin(user.roles) ? ["/super-admin"] : [])];
  const activeHref = activeNavHref(allHrefs, { pathname,
    search: searchParams.toString() ? `?${searchParams.toString()}` : "", hash });
  const groups: NavGroup[] = isSuperAdmin(user.roles)
    ? [...navGroups, { label: "Platform", items: [{ href: "/super-admin", label: "Super Admin", icon: ShieldCheck }] }]
    : navGroups;
  const monogram = user.username.trim().slice(0, 2).toUpperCase() || "?";
  const role = isSuperAdmin(user.roles) ? "Super admin" : "Portfolio owner";
  const avatar = avatarUrl ? (
    // eslint-disable-next-line @next/next/no-img-element
    <img src={avatarUrl} alt="" width={32} height={32} decoding="async" className="h-8 w-8 shrink-0 rounded-full object-cover" />
  ) : (
    <span aria-hidden className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-[#007A74] text-xs font-bold text-white">{monogram}</span>);

  const sidebar = (
    <div className="flex h-full flex-col overflow-hidden">
      <div className="flex h-16 shrink-0 items-center justify-between border-b border-line px-5">
        <Link href="/dashboard" className="flex items-center gap-3">
          <span aria-hidden className="flex h-8 w-8 items-center justify-center rounded-lg bg-[#007A74] text-sm font-bold text-white">V</span>
          <span><span className="block text-sm font-semibold tracking-tight text-ink">{brand.name}</span>
          <span className="block text-xs text-faint">Dashboard</span></span>
        </Link>
        <button type="button" onClick={() => setSidebarOpen(false)} aria-label="Close navigation"
          className="rounded-lg bg-raised p-1.5 text-muted hover:text-ink lg:hidden"><X size={16} aria-hidden /></button>
      </div>
      <WorkspaceSwitcher username={user.username} />
      <nav aria-label="Dashboard" className="flex-1 space-y-6 overflow-y-auto px-3 py-4 text-[13px]">
        {groups.map((group) => (
          <div key={group.label}>
            <span className="mb-1.5 block px-3 text-[11px] font-semibold uppercase tracking-[0.14em] text-faint">{group.label}</span>
            <div className="space-y-0.5">
              {group.items.map((item) => {
                const active = !item.soon && item.href === activeHref;
                return (
                  <Link key={`${group.label}-${item.label}`} href={item.href}
                    aria-current={active ? "page" : undefined}
                    aria-label={item.soon ? `${item.label}, coming soon with Premium. View Premium plans` : undefined}
                    className={`flex w-full items-center justify-between rounded-lg px-3 py-2 font-medium transition-colors ${
                      active ? "bg-[#007A74] text-white"
                      : item.soon ? "text-faint hover:bg-raised hover:text-ink"
                      : "text-muted hover:bg-raised hover:text-ink"}`}>
                    <span className="flex items-center gap-2.5"><item.icon size={17} aria-hidden /><span>{item.label}</span></span>
                    {item.badge && <span className={`rounded-full px-1.5 py-0.5 text-[10px] font-semibold ${
                      active ? "bg-white/20 text-white" : "bg-accent-soft text-accent"}`}>{item.badge}</span>}
                  </Link>); })}
            </div>
          </div>))}
      </nav>
      <div className="shrink-0 border-t border-line p-3">
        <div className="flex items-center justify-between gap-2">
          <Link href="/dashboard/account" className="flex min-w-0 items-center gap-2.5">
            {avatar}<span className="min-w-0"><span className="block truncate text-xs font-medium text-ink">@{user.username}</span>
            <span className="block text-xs text-faint">{role}</span></span></Link>
          <button type="button" onClick={() => void logout()} title="Log out"
            className="flex shrink-0 items-center gap-1 rounded-lg border border-line bg-raised px-2 py-1 text-xs text-muted hover:text-ink">
            <LogOut size={12} aria-hidden /><span>Lock</span></button>
        </div>
      </div>
    </div>);

  const mobileNav = [
    { href: "/dashboard", label: "Home", icon: LayoutDashboard },
    { href: "/dashboard/live-preview", label: "Preview", icon: Eye },
    { href: "/dashboard/inbox", label: "Inbox", icon: Inbox },
    { href: "/dashboard/showcase", label: "Profile", icon: User },
  ];

  return (
    <div className="admin-shell flex min-h-screen font-sans">
      {sidebarOpen && <button type="button" aria-label="Close navigation" onClick={() => setSidebarOpen(false)}
        className="fixed inset-0 z-30 bg-black/60 lg:hidden" />}
      <aside className={`fixed inset-y-0 left-0 z-40 h-full w-72 shrink-0 border-r border-line bg-surface transition-transform duration-200 lg:sticky lg:top-0 lg:h-screen lg:translate-x-0 ${sidebarOpen ? "translate-x-0" : "-translate-x-full"}`}>
        {sidebar}</aside>
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-10 flex min-h-16 flex-wrap items-center justify-between gap-2 border-b border-line bg-surface px-3 py-2 sm:px-6 lg:px-8">
          <div className="flex items-center gap-2 text-sm text-muted">
            <button type="button" onClick={() => setSidebarOpen(true)} aria-label="Open navigation"
              className="mr-1 rounded-lg border border-line bg-raised p-2 text-ink lg:hidden"><Menu size={16} aria-hidden /></button>
            <span className="hidden sm:inline">{brand.name}</span>
            <ChevronRight size={12} aria-hidden className="hidden text-faint sm:inline" />
            <span className="font-medium text-ink">{breadcrumbFor(activeHref, pathname)}</span>
          </div>
          <div className="flex items-center gap-1.5 text-xs sm:gap-2">
            <NotificationBell />
            <LazyAskAiRail username={user.username} ownerName={user.username} rail />
            <ThemeToggle />
            <Link href={`/u/${user.username}`} title="Open public page"
              className="hidden items-center gap-1.5 rounded-lg bg-[#007A74] px-3 py-2 font-semibold text-white hover:bg-[#005F59] sm:inline-flex">
              <Globe size={14} aria-hidden /> /u/{user.username}</Link>
            <Link href="/dashboard/account" aria-label={`Account, @${user.username}`} className="rounded-full">{avatar}</Link>
          </div>
        </header>
        <main id="main-content" tabIndex={-1} className="mx-auto w-full max-w-7xl flex-1 p-3 pb-20 sm:p-6 lg:p-8 lg:pb-8">{children}</main>
      </div>
      <nav aria-label="Quick navigation" className="fixed inset-x-0 bottom-0 z-30 flex items-stretch justify-around border-t border-line bg-surface lg:hidden">
        {mobileNav.map((item) => { const active = pathname === item.href; return (
          <Link key={item.href} href={item.href} aria-current={active ? "page" : undefined}
            className={`flex flex-1 flex-col items-center gap-0.5 py-2 ${active ? "text-[#007A74]" : "text-muted"}`}>
            <item.icon size={20} aria-hidden /><span className="text-[10px] font-semibold leading-none">{item.label}</span></Link>); })}
        <button type="button" onClick={() => setSidebarOpen(true)} aria-label="Open full menu"
          className="flex flex-1 flex-col items-center gap-0.5 py-2 text-muted">
          <Menu size={20} aria-hidden /><span className="text-[10px] font-semibold leading-none">Menu</span></button>
      </nav>
    </div>);
}

export default function DashboardLayout({ children }: { children: ReactNode }) {
  return (<Suspense fallback={<main className="admin-shell flex min-h-screen items-center justify-center px-5">
    <Spinner label="Loading your dashboard…" /></main>}><DashboardLayoutInner>{children}</DashboardLayoutInner></Suspense>);
}
