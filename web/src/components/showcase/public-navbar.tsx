"use client";

import { useEffect, useRef, useState, type ReactNode } from "react";
import { Briefcase, ChevronDown, FileText, Menu, Search, Sparkles, X } from "lucide-react";
import { ThemeToggle } from "@/components/theme";
import { LazyAskAi } from "./lazy-public-widgets";
import { PublicSearch, type SearchItem } from "./public-search";

/**
 * Public page navbar (Navbar Phase 1).
 *
 * Desktop (lg+): brand, section links, Resume, Ask AI and Contact stay
 * visible; Recruiter / Search / theme live in a "More" dropdown so the
 * bar fits 1024px without overlap.
 * Below lg: brand + hamburger; every link and action is in the panel.
 *
 * The Ask-AI drawer and Cmd+K search dialog are mounted exactly once
 * here in controlled mode — menu items are plain triggers, so closing
 * a menu never unmounts the drawer/dialog or loses chat state.
 * Exactly one Contact is visible at any width.
 */

type NavItem = readonly [href: string, label: string];

const focusRing =
  "focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent focus-visible:ring-offset-2 focus-visible:ring-offset-bg";

export function PublicNavbar({
  name,
  username,
  nav,
  searchItems,
  statusStrip,
}: {
  name: string;
  username: string;
  nav: readonly NavItem[];
  searchItems: SearchItem[];
  statusStrip: ReactNode;
}) {
  const [mobileOpen, setMobileOpen] = useState(false);
  const [moreOpen, setMoreOpen] = useState(false);
  const [askOpen, setAskOpen] = useState(false);
  const [askMounted, setAskMounted] = useState(false);
  const [searchOpen, setSearchOpen] = useState(false);

  const mobileButtonRef = useRef<HTMLButtonElement>(null);
  const mobilePanelRef = useRef<HTMLDivElement>(null);
  const moreButtonRef = useRef<HTMLButtonElement>(null);
  const morePanelRef = useRef<HTMLDivElement>(null);

  const initial = name.trim().charAt(0).toUpperCase() || "?";
  const resumeHref = `/u/${encodeURIComponent(username)}/resume`;

  const openAsk = () => {
    setMobileOpen(false);
    setMoreOpen(false);
    setAskMounted(true);
    setAskOpen(true);
  };
  const openSearch = () => {
    setMobileOpen(false);
    setMoreOpen(false);
    setSearchOpen(true);
  };

  // Opening search (e.g. via Cmd+K) or Ask AI closes any open menu.
  useEffect(() => {
    if (searchOpen || askOpen) {
      setMobileOpen(false);
      setMoreOpen(false);
    }
  }, [searchOpen, askOpen]);

  // Close the menu that no longer applies when crossing the lg breakpoint.
  useEffect(() => {
    const media = window.matchMedia("(min-width: 1024px)");
    const onChange = (event: MediaQueryListEvent) => {
      if (event.matches) setMobileOpen(false);
      else setMoreOpen(false);
    };
    media.addEventListener("change", onChange);
    return () => media.removeEventListener("change", onChange);
  }, []);

  // Outside click closes either menu (focus is left where the user put it).
  useEffect(() => {
    if (!mobileOpen && !moreOpen) return;
    const onPointerDown = (event: PointerEvent) => {
      const target = event.target as Node;
      if (
        mobileOpen &&
        !mobilePanelRef.current?.contains(target) &&
        !mobileButtonRef.current?.contains(target)
      ) {
        setMobileOpen(false);
      }
      if (
        moreOpen &&
        !morePanelRef.current?.contains(target) &&
        !moreButtonRef.current?.contains(target)
      ) {
        setMoreOpen(false);
      }
    };
    document.addEventListener("pointerdown", onPointerDown);
    return () => document.removeEventListener("pointerdown", onPointerDown);
  }, [mobileOpen, moreOpen]);

  // Escape closes the open menu and returns focus to its toggle.
  useEffect(() => {
    if (!mobileOpen && !moreOpen) return;
    const onKey = (event: KeyboardEvent) => {
      if (event.key !== "Escape") return;
      if (moreOpen) {
        setMoreOpen(false);
        moreButtonRef.current?.focus();
      } else if (mobileOpen) {
        setMobileOpen(false);
        mobileButtonRef.current?.focus();
      }
    };
    document.addEventListener("keydown", onKey);
    return () => document.removeEventListener("keydown", onKey);
  }, [mobileOpen, moreOpen]);

  // Move focus into a menu when it opens.
  useEffect(() => {
    if (moreOpen) {
      morePanelRef.current
        ?.querySelector<HTMLElement>('[role="menuitem"]')
        ?.focus();
    }
  }, [moreOpen]);
  useEffect(() => {
    if (mobileOpen) {
      mobilePanelRef.current
        ?.querySelector<HTMLElement>("a, button")
        ?.focus();
    }
  }, [mobileOpen]);

  // Arrow-key navigation inside the More menu.
  const onMoreKeyDown = (event: React.KeyboardEvent) => {
    if (event.key !== "ArrowDown" && event.key !== "ArrowUp") return;
    event.preventDefault();
    const items = Array.from(
      morePanelRef.current?.querySelectorAll<HTMLElement>(
        '[role="menuitem"]',
      ) ?? [],
    );
    if (items.length === 0) return;
    const index = items.indexOf(document.activeElement as HTMLElement);
    const next =
      event.key === "ArrowDown"
        ? items[(index + 1) % items.length]
        : items[(index - 1 + items.length) % items.length];
    next.focus();
  };

  const menuItemClass = `flex w-full items-center gap-2.5 rounded-lg px-3 py-2.5 text-left text-sm font-medium text-ink transition hover:bg-raised ${focusRing}`;

  return (
    <header className="sticky top-0 z-40 border-b border-line bg-bg/85 shadow-card backdrop-blur-xl">
      <div className="relative flex h-16 w-full items-center justify-between gap-3 px-6 lg:px-12">
        <a
          href="#overview"
          className={`flex min-w-0 items-center gap-2.5 rounded-lg ${focusRing}`}
          aria-label={`${name} home`}
        >
          <span
            aria-hidden
            className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-accent text-xs font-bold text-white"
          >
            {initial}
          </span>
          <span className="max-w-40 truncate text-sm font-semibold tracking-tight text-ink min-[420px]:max-w-56 lg:max-w-32 xl:max-w-56">
            {name}
          </span>
        </a>

        {/* Desktop section links */}
        <nav
          className="hidden shrink-0 items-center gap-4 text-sm text-muted lg:flex xl:gap-6"
          aria-label="Primary"
        >
          {nav.map(([href, label]) => (
            <a
              key={href}
              href={href}
              className={`whitespace-nowrap rounded-md transition hover:text-ink ${focusRing}`}
            >
              {label}
            </a>
          ))}
        </nav>

        {/* Desktop actions */}
        <div className="hidden shrink-0 items-center gap-2 lg:flex">
          <a
            href={resumeHref}
            className={`rounded-full border border-line px-3 py-2 text-sm font-semibold text-ink transition hover:border-accent/50 hover:text-accent xl:px-4 ${focusRing}`}
          >
            Resume
          </a>
          <button
            type="button"
            onClick={openAsk}
            aria-expanded={askOpen}
            aria-haspopup="dialog"
            className={`inline-flex shrink-0 items-center gap-1.5 rounded-full border border-accent/40 bg-accent/10 px-3 py-2 text-sm font-semibold text-accent transition hover:bg-accent/20 xl:px-4 ${focusRing}`}
          >
            <Sparkles size={15} aria-hidden /> Ask AI
          </button>
          <a
            href="#contact"
            className={`rounded-full bg-ink px-3 py-2 text-sm font-semibold text-bg shadow-sm transition hover:-translate-y-px hover:opacity-90 xl:px-4 ${focusRing}`}
          >
            Contact
          </a>
          <div className="relative">
            <button
              ref={moreButtonRef}
              type="button"
              onClick={() => setMoreOpen((open) => !open)}
              aria-expanded={moreOpen}
              aria-haspopup="menu"
              aria-controls="public-nav-more"
              className={`inline-flex items-center gap-1 rounded-full border border-line px-3 py-2 text-sm font-semibold text-ink transition hover:border-accent/50 hover:text-accent ${focusRing}`}
            >
              More
              <ChevronDown
                size={15}
                aria-hidden
                className={`transition-transform ${moreOpen ? "rotate-180" : ""}`}
              />
            </button>
            {moreOpen && (
              <div
                ref={morePanelRef}
                id="public-nav-more"
                role="menu"
                aria-label="More actions"
                onKeyDown={onMoreKeyDown}
                className="absolute right-0 top-[calc(100%+0.5rem)] z-50 w-56 rounded-2xl border border-line bg-surface p-2 shadow-2xl"
              >
                <a
                  href="#recruiter"
                  role="menuitem"
                  onClick={() => setMoreOpen(false)}
                  className={menuItemClass}
                >
                  <Briefcase size={16} aria-hidden /> Recruiter mode
                </a>
                <button
                  type="button"
                  role="menuitem"
                  onClick={openSearch}
                  aria-haspopup="dialog"
                  className={menuItemClass}
                >
                  <Search size={16} aria-hidden /> Search
                  <kbd className="ml-auto rounded border border-line bg-raised px-1 font-mono text-[10px] text-faint">
                    ⌘K
                  </kbd>
                </button>
                <ThemeToggle withLabel menuItem />
              </div>
            )}
          </div>
        </div>

        {/* Hamburger below lg */}
        <button
          ref={mobileButtonRef}
          type="button"
          onClick={() => setMobileOpen((open) => !open)}
          aria-expanded={mobileOpen}
          aria-controls="public-nav-mobile"
          aria-label={mobileOpen ? "Close menu" : "Open menu"}
          className={`inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-full border border-line text-ink transition hover:border-accent/50 hover:text-accent lg:hidden ${focusRing}`}
        >
          {mobileOpen ? (
            <X size={19} aria-hidden />
          ) : (
            <Menu size={19} aria-hidden />
          )}
        </button>
      </div>

      {/* Mobile / tablet panel */}
      {mobileOpen && (
        <div
          ref={mobilePanelRef}
          id="public-nav-mobile"
          className="max-h-[calc(100dvh-4rem)] overflow-y-auto border-t border-line bg-surface px-6 py-4 lg:hidden"
        >
          <nav aria-label="Mobile" className="flex flex-col">
            {nav.map(([href, label]) => (
              <a
                key={href}
                href={href}
                onClick={() => setMobileOpen(false)}
                className={`rounded-lg px-3 py-2.5 text-base font-medium text-ink transition hover:bg-raised ${focusRing}`}
              >
                {label}
              </a>
            ))}
          </nav>
          <div className="mt-3 flex flex-col gap-1 border-t border-line pt-3">
            <a
              href={resumeHref}
              onClick={() => setMobileOpen(false)}
              className={menuItemClass}
            >
              <FileText size={16} aria-hidden /> Resume
            </a>
            <a
              href="#recruiter"
              onClick={() => setMobileOpen(false)}
              className={menuItemClass}
            >
              <Briefcase size={16} aria-hidden /> Recruiter mode
            </a>
            <button
              type="button"
              onClick={openSearch}
              aria-haspopup="dialog"
              className={menuItemClass}
            >
              <Search size={16} aria-hidden /> Search
            </button>
            <button
              type="button"
              onClick={openAsk}
              aria-expanded={askOpen}
              aria-haspopup="dialog"
              className={menuItemClass}
            >
              <Sparkles size={16} aria-hidden /> Ask AI
            </button>
            <ThemeToggle withLabel />
            <a
              href="#contact"
              onClick={() => setMobileOpen(false)}
              className={`mt-2 rounded-full bg-ink px-4 py-2.5 text-center text-sm font-semibold text-bg shadow-sm transition hover:opacity-90 ${focusRing}`}
            >
              Contact
            </a>
          </div>
        </div>
      )}

      {statusStrip}

      {/* Mounted once, controlled: closing a menu never unmounts these. */}
      <PublicSearch
        items={searchItems}
        open={searchOpen}
        onOpenChange={setSearchOpen}
        hideTrigger
      />
      <div className={askMounted ? undefined : "hidden"}>
        <LazyAskAi
          username={username}
          ownerName={name}
          open={askOpen}
          onOpenChange={setAskOpen}
          hideTrigger
        />
      </div>
    </header>
  );
}
