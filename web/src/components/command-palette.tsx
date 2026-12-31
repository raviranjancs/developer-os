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
  Loader2,
  Compass,
  BellRing,
  PenLine,
  Plug,
  Plus,
  ScrollText,
  Search,
  Server,
  Settings,
  Sigma,
  Sparkles,
  Wrench,
  Zap,
  type LucideIcon,
} from "lucide-react";
import { useDialog } from "@/lib/use-dialog";
import { searchApi, type SearchResultItem } from "@/lib/api";
import { SearchTypeBadge, SearchTypeIcon } from "@/components/search-shared";
import { safeHttpUrl, safeInternalPath } from "@/lib/safe-url";

interface CommandItem {
  label: string;
  group: string;
  href: string;
  icon: LucideIcon;
  keywords: string;
}

/**
 * ⌘K command palette: jump to any dashboard page/module, start a
 * create action, or open a global search result (VEYRA Phase 5 —
 * GET /api/v1/public/search, debounced from 2 characters, shown
 * above the local matches with a "see all results" row into
 * /search). Arrow keys move across both lists, Enter opens,
 * Escape closes; mouse hover/click works too. A failed global
 * search never blocks the local commands.
 */
type PaletteRow =
  | { kind: "local"; group: string; item: CommandItem }
  | { kind: "global"; group: string; item: SearchResultItem }
  | { kind: "see-all"; group: string };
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
  const [globalItems, setGlobalItems] = useState<SearchResultItem[]>([]);
  const [globalLoading, setGlobalLoading] = useState(false);
  const [globalError, setGlobalError] = useState(false);
  const listRef = useRef<HTMLUListElement>(null);
  const dialogRef = useDialog<HTMLDivElement>({ onClose });

  const items = useMemo<CommandItem[]>(
    () => [
      { label: "New Portfolio", group: "Create", href: "/dashboard/portfolios?new=portfolio", icon: LayoutGrid, keywords: "create portfolio premium multiple" },
      { label: "New Post", group: "Create", href: "/social/create", icon: PenLine, keywords: "create post social share" },
      { label: "New Project", group: "Create", href: "/dashboard/showcase#projects", icon: Briefcase, keywords: "add project showcase" },
      { label: "New Article", group: "Create", href: "/dashboard/writing", icon: PenLine, keywords: "write blog article" },
      { label: "New Organization", group: "Create", href: "/dashboard/organizations", icon: LayoutGrid, keywords: "organization team company" },
      { label: "Build Resume", group: "Create", href: "/dashboard/resume", icon: ScrollText, keywords: "resume cv builder" },
      { label: "LaTeX Editor", group: "Create", href: "/dashboard/latex", icon: Sigma, keywords: "latex tex pdf document compile resume paper" },
      { label: "Code Snippets", group: "Developer", href: "/dashboard/snippets", icon: Sigma, keywords: "snippet code share gist" },
      { label: "Code Playground", group: "Developer", href: "/dashboard/playground", icon: Code2, keywords: "playground run code java python javascript sandbox editor" },
      { label: "Search / Explore", group: "Workspace", href: "/search", icon: Compass, keywords: "search explore discover people businesses organizations" },
      { label: "Overview", group: "Workspace", href: "/dashboard", icon: LayoutDashboard, keywords: "home dashboard" },
      { label: "My Posts", group: "Workspace", href: "/social", icon: PenLine, keywords: "posts saved social" },
      { label: "My Portfolios", group: "Identity", href: "/dashboard/portfolios", icon: LayoutGrid, keywords: "portfolios multiple premium locked select active editing" },
      { label: "Personal Profile", group: "Identity", href: "/dashboard/showcase", icon: Briefcase, keywords: "profile bio portfolio" },
      { label: "Homepage Builder", group: "Identity", href: "/dashboard/preview", icon: LayoutTemplate, keywords: "sections publish draft" },
      { label: "Live Preview", group: "Identity", href: "/dashboard/live-preview", icon: Eye, keywords: "preview public page" },
      { label: "Organizations", group: "Identity", href: "/dashboard/organizations", icon: LayoutGrid, keywords: "organization team members invites" },
      { label: "GitHub Studio", group: "Developer", href: "/dashboard/integrations", icon: Plug, keywords: "github leetcode gfg connect sync" },
      { label: "Activity Stream", group: "Developer", href: "/dashboard/activity", icon: Zap, keywords: "activity heatmap stats" },
      { label: "Engineering Lab", group: "Developer", href: "/dashboard/lab", icon: FlaskConical, keywords: "experiments lab" },
      { label: "Research", group: "Developer", href: "/dashboard/research", icon: BookOpen, keywords: "papers research" },
      { label: "DSA Notes", group: "Developer", href: "/dashboard/dsa", icon: Code2, keywords: "problems algorithms leetcode" },
      { label: "Contribution Stories", group: "Developer", href: "/dashboard/stories", icon: GitPullRequest, keywords: "open source stories pr" },
      { label: "Experience", group: "Developer", href: "/dashboard/experience", icon: FileText, keywords: "jobs work history internships" },
      { label: "Education", group: "Developer", href: "/dashboard/education", icon: GraduationCap, keywords: "degree college" },
      { label: "Skills", group: "Developer", href: "/dashboard/skills", icon: Wrench, keywords: "tools stack" },
      { label: "Achievements", group: "Developer", href: "/dashboard/achievements", icon: Award, keywords: "awards certifications" },
      { label: "Business Portfolio", group: "Business", href: "/dashboard/business", icon: Briefcase, keywords: "business services products enquiries" },
      { label: "Inbox", group: "Manage", href: "/dashboard/inbox", icon: Inbox, keywords: "messages contact enquiries crm" },
      { label: "Analytics", group: "Manage", href: "/dashboard/analytics", icon: BarChart3, keywords: "views visitors stats" },
      { label: "AI Assistant Config", group: "Account", href: "/dashboard/ai-config", icon: Sparkles, keywords: "ai byok provider model key" },
      { label: "Subscription", group: "Account", href: "/dashboard/billing", icon: CreditCard, keywords: "plan premium payment upgrade" },
      { label: "Site Settings", group: "Account", href: "/dashboard/settings", icon: Settings, keywords: "settings theme title" },
      { label: "Notification Preferences", group: "Account", href: "/dashboard/settings#notifications", icon: BellRing, keywords: "notifications email preferences alerts digest" },
      { label: "Account & Security", group: "Account", href: "/dashboard/account", icon: Settings, keywords: "account username email password" },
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

  // Global results for the typed query (public search API).
  useEffect(() => {
    const term = query.trim();
    if (!open || term.length < 2) {
      setGlobalItems([]);
      setGlobalLoading(false);
      setGlobalError(false);
      return;
    }
    const controller = new AbortController();
    setGlobalLoading(true);
    const timer = window.setTimeout(() => {
      searchApi
        .search({ q: term, page: 0, size: 6, signal: controller.signal })
        .then((data) => {
          if (controller.signal.aborted) return;
          setGlobalItems(data.items);
          setGlobalError(false);
        })
        .catch(() => {
          if (controller.signal.aborted) return;
          setGlobalItems([]);
          setGlobalError(true);
        })
        .finally(() => {
          if (!controller.signal.aborted) setGlobalLoading(false);
        });
    }, 300);
    return () => {
      window.clearTimeout(timer);
      controller.abort();
    };
  }, [open, query]);

  const rows = useMemo<PaletteRow[]>(() => {
    const local: PaletteRow[] = filtered.map((item) => ({
      kind: "local",
      group: item.group,
      item,
    }));
    if (query.trim().length < 2) return local;
    const global: PaletteRow[] = globalItems.map((item) => ({
      kind: "global",
      group: "Global results",
      item,
    }));
    return [...global, { kind: "see-all", group: "Global results" }, ...local];
  }, [filtered, globalItems, query]);

  // Keep the highlighted row in range as global results arrive/leave.
  useEffect(() => {
    setActive((a) => Math.min(a, Math.max(rows.length - 1, 0)));
  }, [rows.length]);

  useEffect(() => {
    listRef.current
      ?.querySelector(`[data-index="${active}"]`)
      ?.scrollIntoView({ block: "nearest" });
  }, [active]);

  if (!open) return null;

  const choose = (row: PaletteRow) => {
    onClose();
    if (row.kind === "local") {
      router.push(row.item.href);
    } else if (row.kind === "see-all") {
      router.push(`/search?q=${encodeURIComponent(query.trim())}`);
    } else if (safeInternalPath(row.item.url)) {
      router.push(safeInternalPath(row.item.url) as string);
    } else if (safeHttpUrl(row.item.url)) {
      window.open(safeHttpUrl(row.item.url) as string, "_blank", "noopener,noreferrer");
    } else {
      router.push(`/search?q=${encodeURIComponent(row.item.title)}`);
    }
  };

  const onKeyDown = (e: React.KeyboardEvent) => {
    if (e.key === "ArrowDown") {
      e.preventDefault();
      setActive((a) => Math.min(a + 1, rows.length - 1));
    } else if (e.key === "ArrowUp") {
      e.preventDefault();
      setActive((a) => Math.max(a - 1, 0));
    } else if (e.key === "Enter") {
      e.preventDefault();
      const row = rows[active];
      if (row) choose(row);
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
        aria-label="Search pages, actions and people"
        className="w-full max-w-xl overflow-hidden rounded-xl border border-line bg-surface shadow-2xl"
      >
        <div className="flex items-center gap-3 border-b border-line px-4">
          <Search size={18} className="shrink-0 text-faint" aria-hidden />
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={onKeyDown}
            placeholder="Search pages, actions, people, projects…"
            aria-label="Search pages, actions and people"
            role="combobox"
            aria-expanded="true"
            aria-controls="command-palette-list"
            aria-activedescendant={
              rows[active] ? `command-palette-item-${active}` : undefined
            }
            className="h-12 w-full bg-transparent text-sm text-ink outline-none placeholder:text-faint"
          />
          <kbd className="shrink-0 rounded border border-line bg-raised px-1.5 py-0.5 font-mono text-[10px] text-muted">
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
          {rows.length === 0 && (
            <li className="px-3 py-6 text-center text-sm text-faint">
              No matches for “{query}”.
            </li>
          )}
          {query.trim().length >= 2 && globalLoading && globalItems.length === 0 && (
            <li className="flex items-center gap-2 px-3 py-3 text-sm text-faint" role="status">
              <Loader2 size={14} className="animate-spin" aria-hidden />
              Searching people, organizations, businesses and projects…
            </li>
          )}
          {query.trim().length >= 2 && globalError && (
            <li className="px-3 py-2 text-xs text-faint" role="status">
              Global search is unavailable right now — dashboard pages still work.
            </li>
          )}
          {rows.map((row, index) => {
            const showGroup = row.group !== lastGroup;
            lastGroup = row.group;
            const key =
              row.kind === "local"
                ? `local-${row.item.group}-${row.item.label}`
                : row.kind === "global"
                  ? `global-${row.item.type}-${row.item.id || row.item.url}-${row.item.title}`
                  : "see-all";
            return (
              <li key={key} role="presentation">
                {showGroup && (
                  <p className="px-3 pb-1 pt-3 font-mono text-[10px] font-semibold uppercase tracking-wider text-faint first:pt-1">
                    {row.group}
                  </p>
                )}
                <button
                  type="button"
                  id={`command-palette-item-${index}`}
                  data-index={index}
                  role="option"
                  aria-selected={index === active}
                  onMouseEnter={() => setActive(index)}
                  onClick={() => choose(row)}
                  className={`flex w-full items-center gap-3 rounded-md px-3 py-2 text-left text-sm ${
                    index === active
                      ? "bg-accent/10 text-accent"
                      : "text-muted"
                  }`}
                >
                  {row.kind === "local" ? (
                    <>
                      <row.item.icon size={17} aria-hidden className="shrink-0" />
                      <span className="flex-1 truncate">{row.item.label}</span>
                    </>
                  ) : row.kind === "global" ? (
                    <>
                      <SearchTypeIcon type={row.item.type} />
                      <span className="min-w-0 flex-1">
                        <span className="block truncate text-ink">{row.item.title}</span>
                        {row.item.subtitle && (
                          <span className="block truncate text-xs text-faint">
                            {row.item.subtitle}
                          </span>
                        )}
                      </span>
                      <SearchTypeBadge type={row.item.type} />
                    </>
                  ) : (
                    <>
                      <Search size={17} aria-hidden className="shrink-0" />
                      <span className="flex-1 truncate">
                        See all results for “{query.trim()}”
                      </span>
                    </>
                  )}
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
