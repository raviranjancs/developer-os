"use client";

import { useEffect, useState } from "react";
import { Moon, Sun } from "lucide-react";

export function ThemeToggle({
  className = "",
  withLabel = false,
  menuItem = false,
}: {
  className?: string;
  /** Row style with visible text, for use inside menus. */
  withLabel?: boolean;
  menuItem?: boolean;
}) {
  const [dark, setDark] = useState(false);

  useEffect(() => {
    const sync = () =>
      setDark(document.documentElement.classList.contains("dark"));
    sync();
    const observer = new MutationObserver(sync);
    observer.observe(document.documentElement, {
      attributes: true,
      attributeFilter: ["class"],
    });
    const media = window.matchMedia("(prefers-color-scheme: dark)");
    const onSystem = (event: MediaQueryListEvent) => {
      try {
        if (window.localStorage.getItem("shilp_theme")) return;
      } catch {
        /* ignore */
      }
      document.documentElement.classList.toggle("dark", event.matches);
    };
    media.addEventListener("change", onSystem);
    return () => {
      observer.disconnect();
      media.removeEventListener("change", onSystem);
    };
  }, []);

  function toggle() {
    const next = !dark;
    setDark(next);
    document.documentElement.classList.add("theme-animating");
    document.documentElement.classList.toggle("dark", next);
    window.setTimeout(
      () => document.documentElement.classList.remove("theme-animating"),
      400,
    );
    try {
      window.localStorage.setItem("shilp_theme", next ? "dark" : "light");
    } catch {
      /* ignore */
    }
  }

  return (
    <button
      type="button"
      onClick={toggle}
      role={menuItem ? "menuitem" : undefined}
      aria-label={dark ? "Switch to light theme" : "Switch to dark theme"}
      className={
        withLabel
          ? `flex w-full items-center gap-2.5 rounded-lg px-3 py-2.5 text-left text-sm font-medium text-ink transition hover:bg-raised focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent ${className}`
          : `inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-full border border-line bg-surface text-muted shadow-sm transition hover:-translate-y-px hover:border-accent/50 hover:text-accent ${className}`
      }
    >
      {dark ? <Sun size={16} aria-hidden /> : <Moon size={16} aria-hidden />}
      {withLabel && <span>{dark ? "Light theme" : "Dark theme"}</span>}
    </button>
  );
}

/** Inline script run before paint to apply the saved/system theme. */
export const themeInitScript = `(function(){try{var t=localStorage.getItem("shilp_theme");if(t==="dark"||(!t&&window.matchMedia("(prefers-color-scheme: dark)").matches)){document.documentElement.classList.add("dark")}}catch(e){}})();`;
