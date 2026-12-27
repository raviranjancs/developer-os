"use client";

import { useEffect, type ReactNode } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import {
  Award,
  BarChart3,
  BookOpen,
  Briefcase,
  Code2,
  CreditCard,
  Eye,
  FileText,
  FlaskConical,
  GitPullRequest,
  GraduationCap,
  Inbox,
  LayoutDashboard,
  LayoutGrid,
  LayoutTemplate,
  LogOut,
  PenLine,
  Plug,
  Radio,
  ScrollText,
  Server,
  Settings,
  ShieldCheck,
  Sparkles,
  Wrench,
  type LucideIcon,
} from "lucide-react";
import { useAuth } from "@/lib/auth";
import { isSuperAdmin } from "@/lib/api";
import { Logo, Spinner } from "@/components/ui";

interface NavItem {
  href: string;
  label: string;
  icon: LucideIcon;
}

interface NavGroup { label: string; items: NavItem[] }

// Two menubars (user structure):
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

export default function DashboardLayout({ children }: { children: ReactNode }) {
  const { user, loading, logout } = useAuth();
  const router = useRouter();
  const pathname = usePathname();

  useEffect(() => {
    if (!loading && !user) router.replace("/login");
  }, [loading, user, router]);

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
              <p className="mb-1 hidden px-3 font-mono text-[10px] font-semibold uppercase tracking-wider text-slate-500 lg:block">
                {group.label}
              </p>
              {group.items.map((item) => (
                <Link
                  key={item.href}
                  href={item.href}
                  aria-current={isActive(item.href) ? "page" : undefined}
                  className={`flex shrink-0 items-center gap-2.5 rounded-md border px-3 py-1.5 font-medium transition-colors ${
                    isActive(item.href)
                      ? "border-sky-500/30 bg-sky-500/10 text-sky-400"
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
        </div>
      </aside>

      <div className="min-w-0">
        <header className="sticky top-0 z-30 flex flex-wrap items-center gap-x-4 gap-y-2 border-b border-line bg-[#10121a]/95 px-5 py-3 sm:px-8">
          <div className="min-w-0 flex-1">
            <p className="truncate text-sm font-semibold">@{user.username}</p>
            <p className="truncate font-mono text-xs text-muted">/u/{user.username}</p>
          </div>
          <span className="badge hidden sm:inline-flex">Admin panel</span>
          <button type="button" onClick={() => void logout()} className="btn-ghost px-3.5 py-2">
            <LogOut size={20} aria-hidden /> Log out
          </button>
        </header>
        <main id="main-content" tabIndex={-1} className="mx-auto w-full max-w-6xl px-5 py-8 sm:px-8 sm:py-10">{children}</main>
      </div>
    </div>
  );
}
