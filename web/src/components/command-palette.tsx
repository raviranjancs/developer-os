"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import {
  ArrowRight,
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
  Globe,
  GraduationCap,
  Inbox,
  LayoutDashboard,
  LayoutGrid,
  LayoutTemplate,
  PenLine,
  Plug,
  Plus,
  ScrollText,
  Search,
  Server,
  Settings,
  Sparkles,
  Wrench,
  Zap,
  type LucideIcon,
} from "lucide-react";
import { useDialog } from "@/lib/use-dialog";

interface CommandItem {
  label: string;
  group: string;
  href: string;
  icon: LucideIcon;
  keywords: string;
}

/**
 * ⌘K command palette (Phase 11, Render-style top bar): jump to any
 * dashboard page/module or start a create action. Arrow keys move,
 * Enter opens, Escape closes; mouse hover/click works too.
 */
export function CommandPalette({
  open,
  onClose,
  username,
}: {
  open: boolean;
  onClose: () => void;
  username: string;
}) {
  const router = useRouter();
  const [query, setQuery] = useState("");
  const [active, setActive] = useState(0);
  const listRef = useRef<HTMLUListElement>(null);
  const dialogRef = useDialog<HTMLDivElement>({ onClose });

  const items = useMemo<CommandItem[]>(
    () => [
      { label: "New Portfolio", group: "Create", href: "/dashboard?new=portfolio", icon: Plus, keywords: "create portfolio project premium" },
      { label: "New Article", group: "Create", href: "/dashboard/workspace?section=writing", icon: PenLine, keywords: "write blog post article" },
      { label: "New Project", group: "Create", href: "/dashboard/showcase", icon: Briefcase, keywords: "add project showcase" },
      { label: "Build Resume", group: "Create", href: "/dashboard/workspace?section=resume", icon: ScrollText, keywords: "resume cv builder" },
      { label: "Overview / Projects", group: "Admin Panel", href: "/dashboard", icon: LayoutDashboard, keywords: "home projects portfolios dashboard" },
      { label: "Showcase", group: "Admin Panel", href: "/dashboard/showcase", icon: Briefcase, keywords: "profile projects portfolio" },
      { label: "Preview", group: "Admin Panel", href: "/dashboard/preview", icon: Eye, keywords: "draft preview" },
      { label: "Templates", group: "Admin Panel", href: "/dashboard/templates", icon: LayoutTemplate, keywords: "design theme template gallery" },
      { label: "Writing", group: "Admin Panel", href: "/dashboard/workspace?section=writing", icon: PenLine, keywords: "articles blog" },
      { label: "Engineering Lab", group: "Admin Panel", href: "/dashboard/workspace?section=lab", icon: FlaskConical, keywords: "experiments lab" },
      { label: "Research", group: "Admin Panel", href: "/dashboard/workspace?section=research", icon: BookOpen, keywords: "papers research" },
      { label: "DSA", group: "Admin Panel", href: "/dashboard/workspace?section=dsa", icon: Code2, keywords: "problems algorithms leetcode" },
      { label: "Contribution Stories", group: "Admin Panel", href: "/dashboard/workspace?section=stories", icon: GitPullRequest, keywords: "open source stories pr" },
      { label: "Experience", group: "Admin Panel", href: "/dashboard/experience", icon: FileText, keywords: "jobs work history" },
      { label: "Education", group: "Admin Panel", href: "/dashboard/education", icon: GraduationCap, keywords: "degree college" },
      { label: "Skills", group: "Admin Panel", href: "/dashboard/skills", icon: Wrench, keywords: "tools stack" },
      { label: "Achievements", group: "Admin Panel", href: "/dashboard/achievements", icon: Award, keywords: "awards certifications" },
      { label: "AI Studio", group: "Admin Panel", href: "/dashboard/ai-studio", icon: Sparkles, keywords: "ai bio headline generate" },
      { label: "Inbox", group: "Admin Panel", href: "/dashboard/inbox", icon: Inbox, keywords: "messages contact inquiries" },
      { label: "Analytics", group: "Admin Panel", href: "/dashboard/analytics", icon: BarChart3, keywords: "views visitors stats" },
      { label: "Workspace", group: "Extra Tools", href: "/dashboard/workspace", icon: LayoutGrid, keywords: "modules workspace" },
      { label: "Resume Builder", group: "Extra Tools", href: "/dashboard/workspace?section=resume", icon: ScrollText, keywords: "resume cv" },
      { label: "Integrations", group: "Extra Tools", href: "/dashboard/workspace?section=integrations", icon: Plug, keywords: "github leetcode gfg connect" },
      { label: "Platform / Deploy", group: "Extra Tools", href: "/dashboard/workspace?section=platform", icon: Server, keywords: "deploy health platform status" },
      { label: "Billing", group: "Account", href: "/dashboard/billing", icon: CreditCard, keywords: "plan subscription payment upgrade pro" },
      { label: "Upgrade to Pro", group: "Account", href: "/dashboard/billing", icon: Zap, keywords: "premium pro upgrade multiple portfolios" },
      { label: "Settings", group: "Account", href: "/dashboard/settings", icon: Settings, keywords: "account password profile" },
      { label: `Open public page /u/${username}`, group: "Account", href: `/u/${username}`, icon: Globe, keywords: "public live page view site" },
    ],
    [username],
  );

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return items;
    return items.filter((item) =>
      `${item.label} ${item.group} ${item.keywords}`.toLowerCase().includes(q),
    );
  }, [items, query]);

  useEffect(() => {
    if (open) {
      setQuery("");
      setActive(0);
    }
  }, [open ]);

  useEffect(() => {
    setActive(0);
  }, [query]);

  useEffect(() => {
    listRef.current
      ?.querySelector(`[data-index="${active}"]`)
      ?.scrollIntoView({ block: "nearest" });
  }, [active]);

  if (!open) return null;

  const choose = (item: CommandItem) => {
    onClose();
    router.push(item.href);
  };

  const onKeyDown = (e: React.KeyboardEvent) => {
    if (e.key === "ArrowDown") {
      e.preventDefault();
      setActive((a) => Math.min(a + 1, filtered.length - 1));
    } else if (e.key === "ArrowUp") {
      e.preventDefault();
      setActive((a) => Math.max(a - 1, 0));
    } else if (e.key === "Enter") {
      e.preventDefault();
      const item = filtered[active];
      if (item) choose(item);
    }
  };

  let lastGroup = "";

  return (
    <div
      className="fixed inset-0 z-50 flex items-start justify-center bg-black/60 px-4 pt-[12vh]"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div
        ref={dialogRef}
        role="dialog"
        aria-modal="true"
        aria-label="Search pages and actions"
        className="w-full max-w-xl overflow-hidden rounded-xl border border-[#232838] bg-[#10121a] shadow-2xl"
      >
        <div className="flex items-center gap-3 border-b border-[#1f2430] px-4">
          <Search size={18} className="shrink-0 text-slate-500" aria-hidden />
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={onKeyDown}
            placeholder="Search pages, modules, actions…"
            aria-label="Search pages and actions"
            role="combobox"
            aria-expanded="true"
            aria-controls="command-palette-list"
            aria-activedescendant={
              filtered[active] ? `command-palette-item-${active}` : undefined
            }
            className="h-12 w-full bg-transparent text-sm text-slate-100 outline-none placeholder:text-slate-500"
          />
          <kbd className="shrink-0 rounded border border-[#232838] bg-[#141822] px-1.5 py-0.5 font-mono text-[10px] text-slate-400">
            ESC
          </kbd>
        </div>
        <ul
          ref={listRef}
          id="command-palette-list"
          role="listbox"
          aria-label="Results"
          className="max-h-[50vh] overflow-y-auto p-2"
        >
          {filtered.length === 0 && (
            <li className="px-3 py-6 text-center text-sm text-slate-500">
              No matches for “{query}”.
            </li>
          )}
          {filtered.map((item, index) => {
            const showGroup = item.group !== lastGroup;
            lastGroup = item.group;
            return (
              <li key={`${item.group}-${item.label}`} role="presentation">
                {showGroup && (
                  <p className="px-3 pb-1 pt-3 font-mono text-[10px] font-semibold uppercase tracking-wider text-slate-500 first:pt-1">
                    {item.group}
                  </p>
                )}
                <button
                  type="button"
                  id={`command-palette-item-${index}`}
                  data-index={index}
                  role="option"
                  aria-selected={index === active}
                  onMouseEnter={() => setActive(index)}
                  onClick={() => choose(item)}
                  className={`flex w-full items-center gap-3 rounded-md px-3 py-2 text-left text-sm ${
                    index === active
                      ? "bg-sky-500/10 text-sky-300"
                      : "text-slate-300"
                  }`}
                >
                  <item.icon size={17} aria-hidden className="shrink-0" />
                  <span className="flex-1 truncate">{item.label}</span>
                  {index === active && (
                    <ArrowRight size={15} aria-hidden className="shrink-0" />
                  )}
                </button>
              </li>
            );
          })}
        </ul>
      </div>
    </div>
  );
}
