"use client";

import { useEffect, useRef, useState, type ReactNode } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import {
  Award,
  BarChart3,
  BookOpen,
  Briefcase,
  Check,
  ChevronDown,
  ChevronsUpDown,
  CircleHelp,
  Code2,
  CreditCard,
  Eye,
  FileText,
  FlaskConical,
  GitPullRequest,
  Globe,
  GraduationCap,
  Inbox,
  LayoutDashboard,
  LayoutGrid,
  LayoutTemplate,
  LogOut,
  PenLine,
  Plug,
  Plus,
  Radio,
  ScrollText,
  Search,
  Server,
  Settings,
  ShieldCheck,
  Sparkles,
  Wrench,
  Zap,
  type LucideIcon,
} from "lucide-react";
import { useAuth } from "@/lib/auth";
import { isSuperAdmin, portfoliosApi } from "@/lib/api";
import { Logo, Spinner } from "@/components/ui";
import { CommandPalette } from "@/components/command-palette";

interface NavItem {
  href: string;
  label: string;
  icon: LucideIcon;
}

interface NavGroup { label: string; items: NavItem[] }

// Two menubars (user structure), restyled Render-style in Phase 11
// (dark shell, group labels, sky active state) without dropping links:
// 1) Admin Panel — same as the cloned raviranjan-os admin panel:
//    all portfolio content modules.
// 2) Extra Tools — another menubar for things not related to the
//    portfolio: Resume Builder, Integrations, Platform, Workspace.
// Module pages live as Workspace sections (deep-linked); the menubar
// entries above are the navigation the user sees.
const navGroups: NavGroup[] = [
  { label: "Admin Panel", items: [
    { href: "/dashboard", label: "Overview", icon: LayoutDashboard },
    { href: "/dashboard/showcase", label: "Showcase", icon: Briefcase },
    { href: "/dashboard/preview", label: "Preview", icon: Eye },
    { href: "/dashboard/templates", label: "Templates", icon: LayoutTemplate },
    { href: "/dashboard/workspace?section=writing", label: "Writing", icon: PenLine },
    { href: "/dashboard/workspace?section=lab", label: "Engineering Lab", icon: FlaskConical },
    { href: "/dashboard/workspace?section=research", label: "Research", icon: BookOpen },
    { href: "/dashboard/workspace?section=dsa", label: "DSA", icon: Code2 },
    { href: "/dashboard/workspace?section=stories", label: "Contribution Stories", icon: GitPullRequest },
    { href: "/dashboard/experience", label: "Experience", icon: FileText },
    { href: "/dashboard/education", label: "Education", icon: GraduationCap },
    { href: "/dashboard/skills", label: "Skills", icon: Wrench },
    { href: "/dashboard/achievements", label: "Achievements", icon: Award },
    { href: "/dashboard/ai-studio", label: "AI Studio", icon: Sparkles },
    { href: "/dashboard/inbox", label: "Inbox", icon: Inbox },
    { href: "/dashboard/analytics", label: "Analytics", icon: BarChart3 },
  ]},
  { label: "Extra Tools", items: [
    { href: "/dashboard/workspace", label: "Workspace", icon: LayoutGrid },
    { href: "/dashboard/workspace?section=resume", label: "Resume Builder", icon: ScrollText },
    { href: "/dashboard/workspace?section=integrations", label: "Integrations", icon: Plug },
    { href: "/dashboard/workspace?section=platform", label: "Platform / Deploy", icon: Server },
  ]},
  { label: "Account", items: [
    { href: "/dashboard/billing", label: "Billing", icon: CreditCard },
    { href: "/dashboard/settings", label: "Settings", icon: Settings },
  ]},
];

const comingSoon: { label: string; icon: LucideIcon }[] = [
  { label: "Signals", icon: Radio },
];

/** + New dropdown entries (Render-style top bar). */
const newItems: { href: string; label: string; hint: string; icon: LucideIcon }[] = [
  { href: "/dashboard?new=portfolio", label: "New Portfolio", hint: "Premium: up to 5 portfolios", icon: Briefcase },
  { href: "/dashboard/workspace?section=writing", label: "New Article", hint: "Writing module", icon: PenLine },
  { href: "/dashboard/showcase", label: "New Project", hint: "Showcase projects", icon: LayoutGrid },
  { href: "/dashboard/workspace?section=resume", label: "Resume Builder", hint: "Build a resume", icon: ScrollText },
  { href: "/dashboard/templates", label: "Browse Templates", hint: "Designs for your page", icon: LayoutTemplate },
  { href: "/dashboard/billing", label: "Upgrade / Billing", hint: "Plans and purchases", icon: CreditCard },
];

/** Small dropdown: closes on outside click and Escape. */
function useMenu() {
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!open) return;
    const onPointer = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false);
    };
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") setOpen(false);
    };
    document.addEventListener("mousedown", onPointer);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onPointer);
      document.removeEventListener("keydown", onKey);
    };
  }, [open ]);
  return { open, setOpen, ref };
}

const menuPanelClass =
  "absolute right-0 top-full z-40 mt-2 w-64 overflow-hidden rounded-lg border border-[#232838] bg-[#12141d] py-1.5 shadow-2xl";
const menuItemClass =
  "flex w-full items-center gap-2.5 px-3.5 py-2 text-left text-sm text-slate-300 transition-colors hover:bg-[#1a1e2b] hover:text-slate-100";

export default function DashboardLayout({ children }: { children: ReactNode }) {
  const { user, loading, logout } = useAuth();
  const router = useRouter();
  const pathname = usePathname();
  const [paletteOpen, setPaletteOpen] = useState(false);
  /** null = unknown yet (fetch pending/failed): show Upgrade, never fake Pro. */
  const [premium, setPremium] = useState<boolean | null>(null);
  const workspaceMenu = useMenu();
  const newMenu = useMenu();
  const avatarMenu = useMenu();

  useEffect(() => {
    if (!loading && !user) router.replace("/login");
  }, [loading, user, router]);

  // Premium state for the Upgrade/Pro top-bar affordance. The portfolios
  // list carries the server-decided premium flag (active Pro plan).
  useEffect(() => {
    if (!user) return;
    let cancelled = false;
    portfoliosApi
      .list()
      .then((list) => {
        if (!cancelled) setPremium(list.premium);
      })
      .catch(() => {
        if (!cancelled) setPremium(null);
      });
    return () => {
      cancelled = true;
    };
  }, [user, pathname]);

  // ⌘K / Ctrl+K opens the command palette from anywhere in the dashboard.
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        setPaletteOpen((open) => !open);
      }
    };
    document.addEventListener("keydown", onKey);
    return () => document.removeEventListener("keydown", onKey);
  }, []);

  if (loading || !user) {
    return (
      <main id="main-content" tabIndex={-1} className="flex min-h-screen items-center justify-center px-5">
        <Spinner label="Loading your dashboard…" />
      </main>
    );
  }

  const isActive = (href: string) => {
    const path = href.split("?")[0];
    return path === "/dashboard" ? pathname === path : pathname.startsWith(path);
  };

  // Only link to /super-admin when the session already says this user is
  // a super-admin; the page itself still lets the server decide (403).
  const groups: NavGroup[] = isSuperAdmin(user.roles)
    ? [...navGroups, { label: "Admin", items: [{ href: "/super-admin", label: "Super admin", icon: ShieldCheck }] }]
    : navGroups;

  const initial = user.username.trim().charAt(0).toUpperCase() || "?";

  return (
    <div className="admin-shell min-h-screen font-sans lg:grid lg:grid-cols-[256px_1fr]">
      {/* Sidebar (top bar + horizontal nav on small screens) */}
      <aside className="border-b border-line bg-[#0c0e14] lg:sticky lg:top-0 lg:flex lg:h-screen lg:flex-col lg:border-b-0 lg:border-r">
        <div className="flex h-16 items-center justify-between border-b border-[#1f2430] px-5">
          <Logo href="/dashboard" />
          <span className="rounded border border-sky-500/20 bg-sky-500/10 px-1.5 py-0.5 font-mono text-[9px] uppercase tracking-wider text-sky-400">Admin</span>
        </div>
        <nav aria-label="Dashboard" className="flex gap-4 overflow-x-auto px-2 py-3 text-xs lg:flex-col lg:gap-5 lg:overflow-y-auto lg:pb-4">
          {groups.map((group) => (
            <div key={group.label} className="flex shrink-0 gap-1 lg:flex-col">
              <p className="mb-1 hidden px-3 font-mono text-[10px] font-semibold uppercase tracking-[0.18em] text-slate-500 lg:block">
                {group.label}
              </p>
              {group.items.map((item) => (
                <Link
                  key={item.href}
                  href={item.href}
                  aria-current={isActive(item.href) ? "page" : undefined}
                  className={`relative flex shrink-0 items-center gap-2.5 rounded-md border px-3 py-1.5 font-medium transition-colors ${
                    isActive(item.href)
                      ? "border-sky-500/30 bg-sky-500/10 text-sky-400 before:absolute before:inset-y-1.5 before:left-0 before:w-0.5 before:rounded-full before:bg-sky-400"
                      : "border-transparent text-slate-400 hover:bg-[#141822] hover:text-slate-200"
                  }`}
                >
                  <item.icon size={20} aria-hidden />
                  {item.label}
                </Link>
              ))}
            </div>
          ))}
        </nav>
        <div className="hidden px-3 pb-5 lg:mt-auto lg:block">
          <p className="px-3 pb-2 font-mono text-[10px] uppercase tracking-[0.18em] text-faint">
            Modules
          </p>
          <ul className="space-y-0.5">
            {comingSoon.map((m) => (
              <li
                key={m.label}
                aria-disabled="true"
                className="flex cursor-not-allowed items-center gap-2.5 rounded px-3 py-1.5 text-sm text-faint"
              >
                <m.icon size={20} aria-hidden />
                <span className="flex-1">{m.label}</span>
                <span className="badge">Soon</span>
              </li>
            ))}
          </ul>
          <div className="mt-4 rounded-lg border border-[#1f2430] bg-[#10121a] p-3.5">
            <p className="flex items-center gap-1.5 text-sm font-semibold text-slate-200">
              <Zap size={15} className="text-sky-400" aria-hidden />
              {premium ? "Pro plan" : "Free plan"}
            </p>
            <p className="mt-1 text-xs leading-relaxed text-slate-500">
              {premium
                ? "Up to 5 portfolios, subscription templates unlocked."
                : "One portfolio. Pro unlocks up to 5 portfolios."}
            </p>
            {!premium && (
              <Link
                href="/dashboard/billing"
                className="mt-2.5 inline-flex items-center gap-1 text-xs font-semibold text-sky-400 hover:text-sky-300"
              >
                Upgrade to Pro
              </Link>
            )}
          </div>
        </div>
      </aside>

      <div className="min-w-0">
        {/* Render-style top bar: workspace switcher, Search ⌘K, + New,
            Upgrade/Pro, help, avatar. */}
        <header className="sticky top-0 z-30 flex flex-wrap items-center gap-x-3 gap-y-2 border-b border-line bg-[#10121a]/95 px-4 py-2.5 backdrop-blur sm:px-6">
          <div className="relative" ref={workspaceMenu.ref}>
            <button
              type="button"
              onClick={() => workspaceMenu.setOpen(!workspaceMenu.open)}
              aria-haspopup="menu"
              aria-expanded={workspaceMenu.open}
              className="flex items-center gap-2.5 rounded-md px-2 py-1.5 text-left transition-colors hover:bg-[#171b28]"
            >
              <span className="flex h-7 w-7 items-center justify-center rounded-md bg-sky-500/15 font-mono text-xs font-bold text-sky-400">
                {initial}
              </span>
              <span className="min-w-0">
                <span className="block max-w-[10rem] truncate text-sm font-semibold leading-tight text-slate-100 sm:max-w-[14rem]">
                  {user.username}&rsquo;s Workspace
                </span>
                <span className="block truncate font-mono text-[11px] leading-tight text-slate-500">
                  /u/{user.username}
                </span>
              </span>
              <ChevronsUpDown size={15} className="shrink-0 text-slate-500" aria-hidden />
            </button>
            {workspaceMenu.open && (
              <div role="menu" aria-label="Workspace" className={`${menuPanelClass} left-0 right-auto`}>
                <p className="px-3.5 pb-1 pt-2 font-mono text-[10px] font-semibold uppercase tracking-wider text-slate-500">
                  Workspaces
                </p>
                <span className={`${menuItemClass} cursor-default`} role="menuitem" aria-current="true">
                  <Check size={15} className="text-sky-400" aria-hidden />
                  <span className="flex-1 truncate">My Workspace</span>
                  <span className="font-mono text-[11px] text-slate-500">@{user.username}</span>
                </span>
                <Link href={`/u/${user.username}`} role="menuitem" className={menuItemClass} onClick={() => workspaceMenu.setOpen(false)}>
                  <Globe size={15} aria-hidden /> View public page
                </Link>
                <Link href="/dashboard/settings" role="menuitem" className={menuItemClass} onClick={() => workspaceMenu.setOpen(false)}>
                  <Settings size={15} aria-hidden /> Workspace settings
                </Link>
                <Link href="/dashboard/billing" role="menuitem" className={menuItemClass} onClick={() => workspaceMenu.setOpen(false)}>
                  <CreditCard size={15} aria-hidden /> Plan &amp; billing
                </Link>
              </div>
            )}
          </div>

          <button
            type="button"
            onClick={() => setPaletteOpen(true)}
            aria-haspopup="dialog"
            className="order-last flex w-full items-center gap-2.5 rounded-md border border-[#232838] bg-[#0c0e14] px-3 py-2 text-sm text-slate-500 transition-colors hover:border-sky-500/40 hover:text-slate-300 sm:order-none sm:mx-auto sm:w-64 lg:w-80"
          >
            <Search size={16} aria-hidden />
            <span className="flex-1 text-left">Search</span>
            <kbd className="rounded border border-[#232838] bg-[#141822] px-1.5 py-0.5 font-mono text-[10px] text-slate-400">
              ⌘K
            </kbd>
          </button>

          <div className="ml-auto flex items-center gap-2 sm:ml-0">
            <div className="relative" ref={newMenu.ref}>
              <button
                type="button"
                onClick={() => newMenu.setOpen(!newMenu.open)}
                aria-haspopup="menu"
                aria-expanded={newMenu.open}
                className="flex items-center gap-1.5 rounded-md bg-sky-500 px-3.5 py-2 text-sm font-semibold text-white transition-colors hover:bg-sky-400"
              >
                <Plus size={16} aria-hidden /> New
                <ChevronDown size={14} aria-hidden />
              </button>
              {newMenu.open && (
                <div role="menu" aria-label="Create new" className={menuPanelClass}>
                  {newItems.map((item) => (
                    <Link
                      key={item.label}
                      href={item.href}
                      role="menuitem"
                      className={menuItemClass}
                      onClick={() => newMenu.setOpen(false)}
                    >
                      <item.icon size={16} className="shrink-0 text-slate-400" aria-hidden />
                      <span className="min-w-0">
                        <span className="block truncate">{item.label}</span>
                        <span className="block truncate text-xs text-slate-500">{item.hint}</span>
                      </span>
                    </Link>
                  ))}
                </div>
              )}
            </div>

            {premium ? (
              <span className="hidden items-center gap-1.5 rounded-md border border-sky-500/30 bg-sky-500/10 px-3 py-2 text-sm font-semibold text-sky-400 sm:inline-flex">
                <Zap size={15} aria-hidden /> Pro
              </span>
            ) : (
              <Link
                href="/dashboard/billing"
                className="hidden items-center gap-1.5 rounded-md border border-[#232838] px-3.5 py-2 text-sm font-semibold text-slate-200 transition-colors hover:border-sky-500/40 hover:text-sky-300 sm:inline-flex"
              >
                <Zap size={15} className="text-sky-400" aria-hidden /> Upgrade
              </Link>
            )}

            <Link
              href="/#how"
              aria-label="Help — how Shilp works"
              className="hidden rounded-md p-2 text-slate-400 transition-colors hover:bg-[#171b28] hover:text-slate-200 sm:block"
            >
              <CircleHelp size={19} aria-hidden />
            </Link>

            <div className="relative" ref={avatarMenu.ref}>
              <button
                type="button"
                onClick={() => avatarMenu.setOpen(!avatarMenu.open)}
                aria-haspopup="menu"
                aria-expanded={avatarMenu.open}
                aria-label={`Account menu for ${user.username}`}
                className="flex h-8 w-8 items-center justify-center rounded-full bg-gradient-to-br from-sky-500 to-indigo-600 text-sm font-bold text-white"
              >
                {initial}
              </button>
              {avatarMenu.open && (
                <div role="menu" aria-label="Account" className={menuPanelClass}>
                  <p className="truncate px-3.5 pb-1 pt-2 text-sm font-semibold text-slate-100">
                    @{user.username}
                  </p>
                  <p className="truncate px-3.5 pb-2 font-mono text-[11px] text-slate-500">
                    /u/{user.username} · {premium ? "Pro" : "Free"} plan
                  </p>
                  <Link href="/dashboard/settings" role="menuitem" className={menuItemClass} onClick={() => avatarMenu.setOpen(false)}>
                    <Settings size={15} aria-hidden /> Settings
                  </Link>
                  <Link href="/dashboard/billing" role="menuitem" className={menuItemClass} onClick={() => avatarMenu.setOpen(false)}>
                    <CreditCard size={15} aria-hidden /> Billing
                  </Link>
                  <button
                    type="button"
                    role="menuitem"
                    onClick={() => void logout()}
                    className={menuItemClass}
                  >
                    <LogOut size={15} aria-hidden /> Log out
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>
        <main id="main-content" tabIndex={-1} className="mx-auto w-full max-w-6xl px-5 py-8 sm:px-8 sm:py-10">{children}</main>
      </div>

      {paletteOpen && (
        <CommandPalette
          open={paletteOpen}
          onClose={() => setPaletteOpen(false)}
          username={user.username}
        />
      )}
    </div>
  );
}
