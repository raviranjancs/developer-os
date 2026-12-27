"use client";

import { useEffect, type ReactNode } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import {
  Award,
  BarChart3,
  Briefcase,
  CreditCard,
  Eye,
  FileText,
  FlaskConical,
  GraduationCap,
  Inbox,
  LayoutDashboard,
  LayoutTemplate,
  LogOut,
  PenLine,
  Radio,
  Settings,
  ShieldCheck,
  Sparkles,
  Wrench,
  type LucideIcon,
} from "lucide-react";
import { useAuth } from "@/lib/auth";
import { isSuperAdmin } from "@/lib/api";
import { Logo, Spinner } from "@/components/ui";
import { ThemeToggle } from "@/components/theme";

interface NavItem {
  href: string;
  label: string;
  icon: LucideIcon;
}

const nav: NavItem[] = [
  { href: "/dashboard", label: "Overview", icon: LayoutDashboard },
  { href: "/dashboard/showcase", label: "Showcase", icon: Briefcase },
  { href: "/dashboard/preview", label: "Preview", icon: Eye },
  { href: "/dashboard/templates", label: "Templates", icon: LayoutTemplate },
  { href: "/dashboard/ai-studio", label: "AI Studio", icon: Sparkles },
  { href: "/dashboard/billing", label: "Billing", icon: CreditCard },
  { href: "/dashboard/experience", label: "Experience", icon: FileText },
  { href: "/dashboard/education", label: "Education", icon: GraduationCap },
  { href: "/dashboard/skills", label: "Skills", icon: Wrench },
  { href: "/dashboard/achievements", label: "Achievements", icon: Award },
  { href: "/dashboard/inbox", label: "Inbox", icon: Inbox },
  { href: "/dashboard/analytics", label: "Analytics", icon: BarChart3 },
  { href: "/dashboard/settings", label: "Settings", icon: Settings },
];

const comingSoon: { label: string; icon: LucideIcon }[] = [
  { label: "Resume Studio", icon: FileText },
  { label: "Writing", icon: PenLine },
  { label: "Lab", icon: FlaskConical },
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

  const isActive = (href: string) =>
    href === "/dashboard" ? pathname === href : pathname.startsWith(href);

  // Only link to /super-admin when the session already says this user is
  // a super-admin; the page itself still lets the server decide (403).
  const navItems: NavItem[] = isSuperAdmin(user.roles)
    ? [...nav, { href: "/super-admin", label: "Super admin", icon: ShieldCheck }]
    : nav;

  return (
    <div className="min-h-screen lg:grid lg:grid-cols-[248px_1fr]">
      {/* Sidebar (top bar + horizontal nav on small screens) */}
      <aside className="border-b border-line bg-surface lg:sticky lg:top-0 lg:flex lg:h-screen lg:flex-col lg:border-b-0 lg:border-r">
        <div className="flex items-center justify-between px-5 py-4">
          <Logo href="/dashboard" />
          <span className="badge lg:hidden">Dashboard</span>
        </div>
        <nav aria-label="Dashboard" className="flex gap-1 overflow-x-auto px-3 pb-3 lg:flex-col lg:overflow-visible lg:px-3">
          {navItems.map((item) => (
            <Link
              key={item.href}
              href={item.href}
              aria-current={isActive(item.href) ? "page" : undefined}
              className={`flex shrink-0 items-center gap-2.5 rounded px-3 py-2 text-sm font-medium transition ${
                isActive(item.href)
                  ? "bg-accent-soft text-accent"
                  : "text-muted hover:bg-bg hover:text-ink"
              }`}
            >
              <item.icon size={16} aria-hidden />
              {item.label}
            </Link>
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
                <m.icon size={15} aria-hidden />
                <span className="flex-1">{m.label}</span>
                <span className="badge">Soon</span>
              </li>
            ))}
          </ul>
        </div>
      </aside>

      <div className="min-w-0">
        <header className="sticky top-0 z-30 flex flex-wrap items-center gap-x-4 gap-y-2 border-b border-line bg-bg/95 px-5 py-3 backdrop-blur-sm sm:px-8">
          <div className="min-w-0 flex-1">
            <p className="truncate text-sm font-semibold">@{user.username}</p>
            <p className="truncate font-mono text-xs text-muted">/u/{user.username}</p>
          </div>
          <ThemeToggle />
          <button type="button" onClick={() => void logout()} className="btn-ghost px-3.5 py-2">
            <LogOut size={15} aria-hidden /> Log out
          </button>
        </header>
        <main id="main-content" tabIndex={-1} className="mx-auto w-full max-w-4xl px-5 py-8 sm:px-8 sm:py-10">{children}</main>
      </div>
    </div>
  );
}
