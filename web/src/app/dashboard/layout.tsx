"use client";

import { useEffect, useState, type ReactNode } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import {
  Activity,
  BarChart3,
  Binary,
  Bot,
  BookOpen,
  Briefcase,
  ChevronRight,
  CircleUserRound,
  Code,
  Cpu,
  FileCode2,
  FlaskConical,
  FolderKanban,
  GitFork,
  Github,
  Inbox,
  LayoutDashboard,
  LayoutTemplate,
  LogOut,
  Menu,
  Network,
  PenTool,
  ScrollText,
  Settings,
  ShieldCheck,
  Terminal,
  Trophy,
  User,
  X,
  type LucideIcon,
} from "lucide-react";
import { useAuth } from "@/lib/auth";
import { isSuperAdmin, meApi } from "@/lib/api";
import { NotificationBell } from "@/components/notifications";
import { Spinner } from "@/components/ui";
import { ThemeToggle } from "@/components/theme";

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
 */
const navGroups: NavGroup[] = [
  {
    label: "Operating system",
    items: [
      { href: "/dashboard", label: "Dashboard", icon: LayoutDashboard },
      { href: "/dashboard/showcase", label: "Profile & Bio", icon: User },
      { href: "/dashboard/preview", label: "Homepage Builder", icon: LayoutTemplate },
      { href: "/dashboard/ai-config", label: "AI Assistant Config", icon: Bot },
      { href: "/dashboard/settings", label: "Site Settings", icon: Settings },
      { href: "/dashboard/account", label: "Account", icon: CircleUserRound },
    ],
  },
  {
    label: "Engineering",
    items: [
      { href: "/dashboard/showcase#projects", label: "Projects", icon: FolderKanban },
      { href: "/dashboard/showcase#projects", label: "Project Editor", icon: FileCode2 },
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

function breadcrumbFor(pathname: string): string {
  for (const group of navGroups) {
    for (const item of group.items) {
      const path = item.href.split(/[?#]/)[0];
      if (path !== "/dashboard" && pathname.startsWith(path)) return item.label;
    }
  }
  if (pathname === "/dashboard/education") return "Internships & Career";
  return "Dashboard";
}

export default function DashboardLayout({ children }: { children: ReactNode }) {
  const { user, loading, logout } = useAuth();
  const router = useRouter();
  const pathname = usePathname();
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
  }, [pathname]);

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

  const isActive = (href: string) => {
    const path = href.split(/[?#]/)[0];
    return path === "/dashboard" ? pathname === path : pathname.startsWith(path);
  };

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
        className="flex-1 space-y-5 overflow-y-auto px-2 py-3 text-xs"
      >
        {groups.map((group) => (
          <div key={group.label}>
            <span className="mb-1 block px-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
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
                    className={`flex w-full items-center justify-between rounded-lg px-3 py-1.5 font-medium transition-colors ${
                      active
                        ? "border border-indigo-500/30 bg-indigo-500/10 text-indigo-400"
                        : "border border-transparent text-slate-400 hover:bg-[#161924] hover:text-slate-100"
                    }`}
                  >
                    <span className="flex items-center space-x-2.5">
                      <item.icon size={16} aria-hidden className={item.iconClassName} />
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

  return (
    <div className="admin-shell flex min-h-screen font-sans">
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
        className={`fixed inset-y-0 left-0 z-40 h-full w-64 shrink-0 border-r border-[#232938] bg-[#0f0f1a] transition-transform duration-200 ease-in-out lg:sticky lg:top-0 lg:h-screen lg:translate-x-0 ${
          sidebarOpen ? "translate-x-0" : "-translate-x-full"
        }`}
      >
        {sidebar}
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        {/* Top header — legacy breadcrumb bar, no extra product chrome */}
        <header className="sticky top-0 z-10 flex min-h-16 flex-wrap items-center justify-between gap-2 border-b border-[#232938] bg-[#0f0f1a]/80 px-3 py-2 backdrop-blur sm:px-6 lg:px-8">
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
              {breadcrumbFor(pathname)}
            </span>
          </div>
          <div className="flex items-center gap-2 text-xs">
            <NotificationBell />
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
          className="mx-auto w-full max-w-7xl flex-1 p-3 pb-16 sm:p-6 lg:p-8"
        >
          {children}
        </main>
      </div>
    </div>
  );
}
