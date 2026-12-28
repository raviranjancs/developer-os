"use client";
import { useEffect, useMemo, useRef, useState } from "react";
import { Search } from "lucide-react";

export interface SearchItem { label: string; hint: string; href: string }

/** Phase 23 Cmd/Ctrl+K search across sections + projects + skills. */
export function PublicSearch({
  items,
  open: controlledOpen,
  onOpenChange,
  hideTrigger = false,
}: {
  items: SearchItem[];
  /** Controlled mode (public navbar): dialog mounted once, triggers live in the menus. */
  open?: boolean;
  onOpenChange?: (open: boolean) => void;
  hideTrigger?: boolean;
}) {
  const [uncontrolledOpen, setUncontrolledOpen] = useState(false);
  const open = controlledOpen ?? uncontrolledOpen;
  // The Cmd+K listener is registered once, so it must read the latest
  // open value through a ref rather than a stale closure.
  const openRef = useRef(open);
  openRef.current = open;
  const setOpen = (next: boolean | ((prev: boolean) => boolean)) => {
    const value = typeof next === "function" ? next(openRef.current) : next;
    setUncontrolledOpen(value);
    onOpenChange?.(value);
  };
  const [query, setQuery] = useState("");
  const [active, setActive] = useState(0);
  const inputRef = useRef<HTMLInputElement>(null);
  const results = useMemo(() => {
    const q = query.trim().toLowerCase();
    const list = q ? items.filter((i) => `${i.label} ${i.hint}`.toLowerCase().includes(q)) : items;
    return list.slice(0, 12);
  }, [items, query]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") { e.preventDefault(); setOpen((o) => !o); }
      if (e.key === "Escape") setOpen(false);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, []);
  useEffect(() => { if (open) { setQuery(""); setActive(0); inputRef.current?.focus(); } }, [open ]);
  useEffect(() => setActive(0), [query]);

  const go = (item?: SearchItem) => {
    if (!item) return;
    setOpen(false);
    document.querySelector(item.href)?.scrollIntoView({ behavior: "smooth", block: "start" });
    history.replaceState(null, "", item.href);
  };

  return (
    <>
      {!hideTrigger && (
      <button type="button" onClick={() => setOpen(true)} aria-label="Search this page (Ctrl+K)"
        className="inline-flex shrink-0 items-center gap-1.5 rounded-full border border-line px-3 py-2 text-sm font-semibold text-ink transition hover:border-accent/50 hover:text-accent">
        <Search size={15} aria-hidden />
        <span className="hidden min-[900px]:inline">Search</span>
        <kbd className="hidden rounded border border-line bg-raised px-1 font-mono text-[10px] text-faint min-[900px]:inline">⌘K</kbd>
      </button>
      )}
      {open && (
        <div className="fixed inset-0 z-50 flex items-start justify-center bg-black/60 p-4 pt-[12vh] backdrop-blur-sm" role="dialog" aria-modal="true" aria-label="Search this page"
          onClick={() => setOpen(false)}>
          <div className="w-full max-w-lg overflow-hidden rounded-2xl border border-line bg-surface shadow-2xl" onClick={(e) => e.stopPropagation()}>
            <input ref={inputRef} value={query} onChange={(e) => setQuery(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "ArrowDown") { e.preventDefault(); setActive((a) => Math.min(a + 1, results.length - 1)); }
                if (e.key === "ArrowUp") { e.preventDefault(); setActive((a) => Math.max(a - 1, 0)); }
                if (e.key === "Enter") go(results[active]);
              }}
              placeholder="Search sections, projects, skills…" aria-label="Search"
              className="w-full border-b border-line bg-transparent px-5 py-4 text-sm text-ink placeholder:text-faint focus:outline-none" />
            <ul className="max-h-80 overflow-y-auto p-2" role="listbox">
              {results.length === 0 && <li className="px-3 py-6 text-center text-sm text-muted">No matches on this page.</li>}
              {results.map((item, i) => (
                <li key={`${item.href}-${item.label}`}>
                  <button type="button" role="option" aria-selected={i === active} onMouseEnter={() => setActive(i)} onClick={() => go(item)}
                    className={`flex w-full min-w-0 items-center justify-between gap-3 rounded-lg px-3 py-2.5 text-left text-sm ${i === active ? "bg-accent/10 text-accent" : "text-ink"}`}>
                    <span className="min-w-0 truncate font-medium">{item.label}</span>
                    <span className="shrink-0 font-mono text-[10px] uppercase tracking-wider text-faint">{item.hint}</span>
                  </button>
                </li>
              ))}
            </ul>
            <p className="border-t border-line px-5 py-2.5 text-[11px] text-faint">↑↓ navigate · Enter open · Esc close</p>
          </div>
        </div>
      )}
    </>
  );
}
