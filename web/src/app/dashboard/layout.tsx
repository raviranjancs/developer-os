"use client";

/**
 * VEYRA Phase 3 dashboard shell: grouped navigation
 * (Workspace/Identity/Create/Developer/Business/Manage/Account),
 * collapsible sidebar (preference in localStorage — no DB change),
 * workspace switcher, global search + Cmd/Ctrl+K command palette,
 * notification center, create menu, avatar menu, breadcrumbs and a
 * mobile bottom nav. Only real routes are linked; unreleased modules
 * carry an honest "Soon" badge and link to Premium, never a fake page.
 */
import { Suspense, useEffect, useRef, useState, type ReactNode } from "react";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import {
  Activity, BarChart3, Binary, Bookmark, Bot, BookOpen, Briefcase,
  Building2, ChevronLeft, ChevronRight, CircleUserRound, Code, Compass,
  Crown, Eye, FileCode2, FileText, FlaskConical, FolderKanban, GitFork, Layers,
  Github, Globe, GraduationCap, Inbox, LayoutDashboard, LayoutTemplate,
  LogOut, Menu, Network, PenTool, Play, Plus, ScrollText, Search, Settings, Sigma,
  ShieldCheck, Trophy, User, Users, X, type LucideIcon,
} from "lucide-react";
import { brand } from "@/lib/brand";
import { useAuth } from "@/lib/auth";
import { ACTIVE_PORTFOLIO_EVENT, isSuperAdmin, meApi } from "@/lib/api";
import { NotificationBell } from "@/components/notifications";
import { LazyAskAiRail } from "@/components/showcase/lazy-public-widgets";
import dynamic from "next/dynamic";

// Interaction-only: split out of the dashboard shell bundle and only
// mounted after the first open, so its chunk is not even fetched for
// users who never press Cmd+K.
const CommandPalette = dynamic(
  () => import("@/components/command-palette").then((m) => m.CommandPalette),
  { ssr: false },
);
import { Spinner } from "@/components/ui";
import { ThemeToggle } from "@/components/theme";
import { activeNavHref } from "@/lib/nav-active";
import { WorkspaceSwitcher } from "@/components/workspace-switcher";
import { ActivePortfolioSwitcher } from "@/components/active-portfolio-switcher";

interface NavItem { href: string; label: string; icon: LucideIcon; badge?: string; soon?: boolean }
interface NavGroup { label: string; items: NavItem[] }

const soon = (label: string, icon: LucideIcon): NavItem =>
  ({ href: "/dashboard/billing", label, icon, badge: "Soon", soon: true });

function navGroups(username: string): NavGroup[] {
  return [
    { label: "Workspace", items: [
      { href: "/dashboard", label: "Overview", icon: LayoutDashboard },
      { href: "/social", label: "My Posts", icon: Users },
      { href: "/social#saved", label: "Saved", icon: Bookmark },
      { href: `/u/${username}/posts`, label: "My Network", icon: Network },
      { href: "/search", label: "Search / Explore", icon: Compass },
    ]},
    { label: "Identity", items: [
      { href: "/dashboard/portfolios", label: "My Portfolios", icon: Layers },
      { href: "/dashboard/showcase", label: "Personal Profile", icon: User },
      { href: "/dashboard/preview", label: "Homepage Builder", icon: LayoutTemplate },
      { href: "/dashboard/live-preview", label: "Live Preview", icon: Eye },
      { href: "/dashboard/organizations", label: "Organizations", icon: Building2 },
    ]},
    { label: "Create", items: [
      { href: "/social/create", label: "Create Post", icon: PenTool },
      { href: "/dashboard/showcase#projects", label: "Projects", icon: FolderKanban },
      { href: "/dashboard/showcase#project-editor", label: "Project Editor", icon: FileCode2 },
      { href: "/dashboard/resume", label: "Resume Studio", icon: FileText },
      { href: "/dashboard/writing", label: "Writing Studio", icon: PenTool },
      { href: "/dashboard/latex", label: "LaTeX Editor", icon: Sigma },
      soon("Media Studio", LayoutTemplate),
    ]},
    { label: "Developer", items: [
      { href: "/dashboard/integrations", label: "GitHub Studio", icon: Github },
      { href: "/dashboard/snippets", label: "Code Snippets", icon: Code },
      { href: "/dashboard/playground", label: "Code Playground", icon: Play },
      { href: "/dashboard/activity", label: "Activity Stream", icon: Activity },
      { href: "/dashboard/dsa", label: "DSA Notes", icon: Binary },
      { href: "/dashboard/lab", label: "Technical Lab", icon: FlaskConical },
      { href: "/dashboard/research", label: "Research Papers", icon: BookOpen },
      { href: "/dashboard/stories", label: "Contribution Stories", icon: GitFork },
      { href: "/dashboard/skills", label: "Skills", icon: Code },
      { href: "/dashboard/experience", label: "Experience", icon: Briefcase },
      { href: "/dashboard/education", label: "Education", icon: GraduationCap },
      { href: "/dashboard/achievements", label: "Achievements & Certs", icon: Trophy },
    ]},
    { label: "Business", items: [
      { href: "/dashboard/business", label: "Business Portfolio", icon: Briefcase },
      { href: "/dashboard/organizations", label: "Team", icon: Users },
      { href: "/dashboard/inbox", label: "Enquiries", icon: Inbox },
      soon("Business Analytics", BarChart3),
    ]},
    { label: "Manage", items: [
      { href: "/dashboard/inbox", label: "Inbox", icon: Inbox },
      { href: "/dashboard/analytics", label: "Analytics", icon: BarChart3 },
      { href: "/dashboard/audit-logs", label: "Audit Logs", icon: ScrollText },
      soon("Templates", LayoutTemplate),
    ]},
    { label: "Account", items: [
      { href: "/dashboard/billing", label: "Subscription", icon: Crown, badge: "₹199/mo" },
      { href: "/dashboard/ai-studio", label: "AI Studio", icon: Bot },
      { href: "/dashboard/ai-config", label: "AI Assistant Config", icon: Bot },
      { href: "/dashboard/settings", label: "Site Settings", icon: Settings },
      { href: "/dashboard/account", label: "Account & Security", icon: CircleUserRound },
    ]},
  ];
}

const COLLAPSE_KEY = "veyra_sidebar_collapsed";

function useOutsideClose(open: boolean, close: () => void) {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!open) return;
    const onDown = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) close();
    };
    const onKey = (e: KeyboardEvent) => { if (e.key === "Escape") close(); };
    document.addEventListener("mousedown", onDown);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onDown);
      document.removeEventListener("keydown", onKey);
    };
  }, [open, close]);
  return ref;
}

function DashboardLayoutInner({ children }: { children: ReactNode }) {
  const { user, loading, logout } = useAuth();
  const router = useRouter(); const pathname = usePathname(); const searchParams = useSearchParams();
  const [hash, setHash] = useState("");
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(false);
  const [paletteOpen, setPaletteOpen] = useState(false);
  const [paletteMounted, setPaletteMounted] = useState(false);
  const togglePalette = () => { setPaletteMounted(true); setPaletteOpen((o) => !o); };
  const [createOpen, setCreateOpen] = useState(false);
  const [avatarOpen, setAvatarOpen] = useState(false);
  const [avatarUrl, setAvatarUrl] = useState<string | null>(null);
  const [activePortfolioVersion, setActivePortfolioVersion] = useState(0);
  const createRef = useOutsideClose(createOpen, () => setCreateOpen(false));
  const avatarRef = useOutsideClose(avatarOpen, () => setAvatarOpen(false));

  useEffect(() => { const sync = () => setHash(window.location.hash); sync();
    window.addEventListener("hashchange", sync);
    return () => window.removeEventListener("hashchange", sync); }, [pathname, searchParams]);
  useEffect(() => {
    try { setCollapsed(window.localStorage.getItem(COLLAPSE_KEY) === "1"); } catch { /* ignore */ }
  }, []);
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
        e.preventDefault(); togglePalette();
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, []);
  // Profile (and its avatar) is per-portfolio content: refetch when the
  // active editing portfolio changes.
  useEffect(() => {
    const onChanged = () => setActivePortfolioVersion((v) => v + 1);
    window.addEventListener(ACTIVE_PORTFOLIO_EVENT, onChanged);
    return () => window.removeEventListener(ACTIVE_PORTFOLIO_EVENT, onChanged);
  }, []);
  useEffect(() => { if (!user) return; let cancelled = false;
    meApi.getProfile().then((p) => { const url = p.avatarUrl?.trim();
      if (!cancelled && url && (/^https?:\/\//i.test(url) || /^data:image\//i.test(url))) setAvatarUrl(url);
      else if (!cancelled) setAvatarUrl(null);
    }).catch(() => undefined); return () => { cancelled = true; }; }, [user, activePortfolioVersion]);
  useEffect(() => { if (!loading && !user) router.replace("/login"); }, [loading, user, router]);
  useEffect(() => { setSidebarOpen(false); setCreateOpen(false); setAvatarOpen(false); },
    [pathname, searchParams, hash]);

  if (loading || !user) return (
    <main id="main-content" tabIndex={-1} className="admin-shell flex min-h-screen items-center justify-center px-5">
      <Spinner label="Loading your dashboard…" /></main>);

  const groups = navGroups(user.username);
  const allHrefs = [...groups.flatMap((g) => g.items.filter((i) => !i.soon).map((i) => i.href)),
    ...(isSuperAdmin(user.roles) ? ["/super-admin"] : [])];
  const activeHref = activeNavHref(allHrefs, { pathname,
    search: searchParams.toString() ? `?${searchParams.toString()}` : "", hash });
  const displayGroups: NavGroup[] = isSuperAdmin(user.roles)
    ? [...groups, { label: "Platform", items: [{ href: "/super-admin", label: "Super Admin", icon: ShieldCheck }] }]
    : groups;
  const activeGroup = displayGroups.find((g) => g.items.some((i) => !i.soon && i.href === activeHref));
  const activeItem = activeGroup?.items.find((i) => !i.soon && i.href === activeHref);
  const monogram = user.username.trim().slice(0, 2).toUpperCase() || "?";
  const role = isSuperAdmin(user.roles) ? "Super admin" : "Portfolio owner";
  const avatar = avatarUrl ? (
    // eslint-disable-next-line @next/next/no-img-element
    <img src={avatarUrl} alt="" width={32} height={32} decoding="async" className="h-8 w-8 shrink-0 rounded-full object-cover" />
  ) : (
    <span aria-hidden className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-[#007A74] text-xs font-bold text-white">{monogram}</span>);

  const toggleCollapsed = () => setCollapsed((c) => {
    try { window.localStorage.setItem(COLLAPSE_KEY, c ? "0" : "1"); } catch { /* ignore */ }
    return !c;
  });

  const sidebar = (
    <div className="flex h-full flex-col overflow-hidden">
      <div className="flex h-16 shrink-0 items-center justify-between border-b border-line px-4">
        <Link href="/dashboard" className="flex items-center gap-3" title={`${brand.name} dashboard`}>
          <span aria-hidden className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-[#007A74] text-sm font-bold text-white">V</span>
          {!collapsed && <span><span className="block text-sm font-semibold tracking-tight text-ink">{brand.name}</span>
          <span className="block text-xs text-faint">Dashboard</span></span>}
        </Link>
        <button type="button" onClick={() => setSidebarOpen(false)} aria-label="Close navigation"
          className="rounded-lg bg-raised p-1.5 text-muted hover:text-ink lg:hidden"><X size={16} aria-hidden /></button>
        <button type="button" onClick={toggleCollapsed}
          aria-label={collapsed ? "Expand sidebar" : "Collapse sidebar"} aria-expanded={!collapsed}
          className="hidden rounded-lg bg-raised p-1.5 text-muted hover:text-ink lg:block">
          {collapsed ? <ChevronRight size={16} aria-hidden /> : <ChevronLeft size={16} aria-hidden />}</button>
      </div>
      {!collapsed && <WorkspaceSwitcher username={user.username} />}
      {!collapsed && <ActivePortfolioSwitcher />}
      <nav aria-label="Dashboard" className="flex-1 space-y-5 overflow-y-auto px-3 py-4 text-[13px]">
        {displayGroups.map((group) => (
          <div key={group.label}>
            {!collapsed && <span className="mb-1.5 block px-3 text-[11px] font-semibold uppercase tracking-[0.14em] text-faint">{group.label}</span>}
            <div className="space-y-0.5">
              {group.items.map((item) => {
                const active = !item.soon && item.href === activeHref;
                return (
                  <Link key={`${group.label}-${item.label}`} href={item.href} title={collapsed ? item.label : undefined}
                    aria-current={active ? "page" : undefined}
                    aria-label={item.soon ? `${item.label}, coming soon. View Premium plans` : item.label}
                    className={`flex w-full items-center rounded-lg px-3 py-2 font-medium transition-colors ${collapsed ? "justify-center" : "justify-between"} ${
                      active ? "bg-[#007A74] text-white"
                      : item.soon ? "text-faint hover:bg-raised hover:text-ink"
                      : "text-muted hover:bg-raised hover:text-ink"}`}>
                    <span className="flex items-center gap-2.5"><item.icon size={17} aria-hidden />
                      {!collapsed && <span>{item.label}</span>}</span>
                    {!collapsed && item.badge && <span className={`rounded-full px-1.5 py-0.5 text-[10px] font-semibold ${
                      active ? "bg-white/20 text-white" : "bg-accent-soft text-accent"}`}>{item.badge}</span>}
                  </Link>); })}
            </div>
          </div>))}
      </nav>
      <div className="shrink-0 border-t border-line p-3">
        <div className={`flex items-center gap-2 ${collapsed ? "justify-center" : "justify-between"}`}>
          <Link href="/dashboard/account" className="flex min-w-0 items-center gap-2.5" title={`@${user.username}`}>
            {avatar}{!collapsed && <span className="min-w-0"><span className="block truncate text-xs font-medium text-ink">@{user.username}</span>
            <span className="block text-xs text-faint">{role}</span></span>}</Link>
          {!collapsed && <button type="button" onClick={() => void logout()} title="Log out"
            className="flex shrink-0 items-center gap-1 rounded-lg border border-line bg-raised px-2 py-1 text-xs text-muted hover:text-ink">
            <LogOut size={12} aria-hidden /><span>Lock</span></button>}
        </div>
      </div>
    </div>);

  const createItems = [
    { href: "/dashboard/portfolios?new=portfolio", label: "New portfolio" },
    { href: "/social/create", label: "New post" },
    { href: "/dashboard/showcase#projects", label: "New project" },
    { href: "/dashboard/writing", label: "New article" },
    { href: "/dashboard/latex", label: "New LaTeX document" },
    { href: "/dashboard/snippets", label: "New code snippet" },
    { href: "/dashboard/playground", label: "New playground" },
    { href: "/dashboard/organizations", label: "New organization" },
    { href: "/dashboard/business", label: "Business portfolio" },
  ];
  const mobileNav = [
    { href: "/dashboard", label: "Home", icon: LayoutDashboard },
    { href: "/social/create", label: "Create", icon: Plus },
    { href: "/dashboard/inbox", label: "Inbox", icon: Inbox },
    { href: "/dashboard/showcase", label: "Profile", icon: User },
  ];
  const menuClass = "absolute right-0 top-full z-40 mt-2 w-56 overflow-hidden rounded-xl border border-line bg-surface py-1 shadow-raised";
  const menuItemClass = "block px-4 py-2 text-sm text-muted hover:bg-raised hover:text-ink";

  return (
    <div className="admin-shell flex min-h-screen font-sans">
      {sidebarOpen && <button type="button" aria-label="Close navigation" onClick={() => setSidebarOpen(false)}
        className="fixed inset-0 z-30 bg-black/60 lg:hidden" />}
      <aside className={`fixed inset-y-0 left-0 z-40 h-full w-72 shrink-0 border-r border-line bg-surface transition-all duration-200 lg:sticky lg:top-0 lg:h-screen lg:translate-x-0 ${collapsed ? "lg:w-20" : "lg:w-72"} ${sidebarOpen ? "translate-x-0" : "-translate-x-full"}`}>
        {sidebar}</aside>
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex min-h-16 flex-wrap items-center justify-between gap-2 border-b border-line bg-surface px-3 py-2 sm:px-6 lg:px-8">
          <div className="flex min-w-0 items-center gap-2 text-sm text-muted">
            <button type="button" onClick={() => setSidebarOpen(true)} aria-label="Open navigation"
              className="mr-1 rounded-lg border border-line bg-raised p-2 text-ink lg:hidden"><Menu size={16} aria-hidden /></button>
            <nav aria-label="Breadcrumb" className="flex min-w-0 items-center gap-1.5">
              <Link href="/dashboard" className="hidden hover:text-ink sm:inline">{brand.name}</Link>
              {activeGroup && <><ChevronRight size={12} aria-hidden className="hidden text-faint sm:inline" />
                <span className="hidden sm:inline">{activeGroup.label}</span></>}
              <ChevronRight size={12} aria-hidden className="text-faint" />
              <span aria-current="page" className="truncate font-medium text-ink">{activeItem?.label ?? "Dashboard"}</span>
            </nav>
          </div>
          <div className="flex items-center gap-1.5 text-xs sm:gap-2">
            <button type="button" onClick={() => { setPaletteMounted(true); setPaletteOpen(true); }}
              aria-label="Search pages and actions (Ctrl+K)"
              className="flex items-center gap-2 rounded-lg border border-line bg-raised px-2.5 py-2 text-muted hover:text-ink">
              <Search size={15} aria-hidden /><span className="hidden md:inline">Search</span>
              <kbd className="hidden rounded border border-line px-1 font-mono text-[10px] md:inline">⌘K</kbd>
            </button>
            <div className="relative" ref={createRef}>
              <button type="button" onClick={() => setCreateOpen((o) => !o)}
                aria-haspopup="menu" aria-expanded={createOpen}
                className="flex items-center gap-1 rounded-lg bg-[#007A74] px-3 py-2 font-semibold text-white hover:bg-[#005F59]">
                <Plus size={15} aria-hidden /><span className="hidden sm:inline">Create</span></button>
              {createOpen && <div role="menu" aria-label="Create" className={menuClass}>
                {createItems.map((i) => <Link key={i.label} role="menuitem" href={i.href} className={menuItemClass}>{i.label}</Link>)}
              </div>}
            </div>
            <NotificationBell />
            <LazyAskAiRail username={user.username} ownerName={user.username} rail />
            <ThemeToggle />
            <Link href={`/u/${user.username}`} title="Open public page"
              className="hidden items-center gap-1.5 rounded-lg border border-line bg-raised px-3 py-2 font-semibold text-ink hover:text-accent xl:inline-flex">
              <Globe size={14} aria-hidden /> /u/{user.username}</Link>
            <div className="relative" ref={avatarRef}>
              <button type="button" onClick={() => setAvatarOpen((o) => !o)}
                aria-haspopup="menu" aria-expanded={avatarOpen}
                aria-label={`Account menu, @${user.username}`} className="rounded-full">{avatar}</button>
              {avatarOpen && <div role="menu" aria-label="Account" className={menuClass}>
                <p className="border-b border-line px-4 py-2 text-sm font-medium text-ink">@{user.username}
                  <span className="block text-xs font-normal text-faint">{role}</span></p>
                <Link role="menuitem" href="/dashboard/account" className={menuItemClass}>Account &amp; security</Link>
                <Link role="menuitem" href={`/u/${user.username}`} className={menuItemClass}>View public page</Link>
                <Link role="menuitem" href="/dashboard/billing" className={menuItemClass}>Subscription</Link>
                <button type="button" role="menuitem" onClick={() => void logout()}
                  className={`${menuItemClass} w-full text-left`}>Log out</button>
              </div>}
            </div>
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
      {paletteMounted && <CommandPalette open={paletteOpen} onClose={() => setPaletteOpen(false)} username={user.username} />}
    </div>);
}

export default function DashboardLayout({ children }: { children: ReactNode }) {
  return (<Suspense fallback={<main id="main-content" tabIndex={-1} className="admin-shell flex min-h-screen items-center justify-center px-5">
    <Spinner label="Loading your dashboard…" /></main>}><DashboardLayoutInner>{children}</DashboardLayoutInner></Suspense>);
}
