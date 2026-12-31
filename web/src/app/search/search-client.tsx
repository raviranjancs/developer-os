"use client";

/**
 * VEYRA Phase 5 — public global search (/search).
 * Query/type/page/size live in the URL (page is 1-based there, 0-based
 * on the API) so results are shareable and Back works. Typing fetches
 * suggestions (debounced, abortable); submitting, filtering or paging
 * fetches GET /api/v1/public/search. Errors show the server message
 * with a retry — never fake results.
 */
import { useEffect, useRef, useState, type FormEvent } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { ArrowRight, ChevronLeft, ChevronRight, Search } from "lucide-react";
import {
  SEARCH_FILTERS,
  searchApi,
  type SearchPage,
} from "@/lib/api";
import { Alert, Spinner } from "@/components/ui";
import { SearchTypeBadge, SearchTypeIcon } from "@/components/search-shared";
import { safeHttpUrl, safeImageUrl, safeInternalPath } from "@/lib/safe-url";

const PAGE_SIZES = [10, 20, 50];

function parsePositive(value: string | null, fallback: number): number {
  const n = Number(value);
  return Number.isInteger(n) && n > 0 ? n : fallback;
}

/** Compact page-number window: 1 … 4 5 6 … 12 */
function pageWindow(current: number, totalPages: number): (number | "…")[] {
  if (totalPages <= 7) {
    return Array.from({ length: totalPages }, (_, i) => i + 1);
  }
  const pages = new Set([1, 2, current - 1, current, current + 1, totalPages - 1, totalPages]);
  const sorted = [...pages].filter((p) => p >= 1 && p <= totalPages).sort((a, b) => a - b);
  const out: (number | "…")[] = [];
  for (const p of sorted) {
    if (out.length > 0 && typeof out[out.length - 1] === "number" &&
        p - (out[out.length - 1] as number) > 1) {
      out.push("…");
    }
    out.push(p);
  }
  return out;
}

export function SearchClient() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const q = (searchParams.get("q") ?? "").trim();
  const type = SEARCH_FILTERS.some((f) => f.value === searchParams.get("type"))
    ? (searchParams.get("type") as string)
    : "";
  const page = parsePositive(searchParams.get("page"), 1); // 1-based in URL
  const sizeParam = parsePositive(searchParams.get("size"), 20);
  const size = PAGE_SIZES.includes(sizeParam) ? sizeParam : 20;

  const [input, setInput] = useState(q);
  const [result, setResult] = useState<SearchPage | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [retryNonce, setRetryNonce] = useState(0);

  const [suggestions, setSuggestions] = useState<string[]>([]);
  const [suggestionsOpen, setSuggestionsOpen] = useState(false);
  const [activeSuggestion, setActiveSuggestion] = useState(-1);
  const inputRef = useRef<HTMLInputElement>(null);

  // Keep the box in sync when navigating Back/Forward or via a shared link.
  useEffect(() => setInput(q), [q]);

  useEffect(() => {
    if (!q) {
      setResult(null);
      setError(null);
      setLoading(false);
      return;
    }
    const controller = new AbortController();
    setLoading(true);
    setError(null);
    searchApi
      .search({ q, type, page: page - 1, size, signal: controller.signal })
      .then((data) => {
        if (!controller.signal.aborted) setResult(data);
      })
      .catch((e: unknown) => {
        if (controller.signal.aborted) return;
        setResult(null);
        setError(e instanceof Error ? e.message : "Search failed. Please try again.");
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [q, type, page, size, retryNonce]);

  // Suggestions while typing (not for the already-submitted query).
  useEffect(() => {
    const term = input.trim();
    if (term.length < 2 || term === q) {
      setSuggestions([]);
      setSuggestionsOpen(false);
      return;
    }
    const controller = new AbortController();
    const timer = window.setTimeout(() => {
      searchApi
        .suggestions(term, controller.signal)
        .then((items) => {
          if (controller.signal.aborted) return;
          setSuggestions(items.filter((s) => s.toLowerCase() !== term.toLowerCase()));
          setActiveSuggestion(-1);
          setSuggestionsOpen(document.activeElement === inputRef.current);
        })
        .catch(() => {
          // Suggestions are an enhancement — the search itself still works.
          if (!controller.signal.aborted) setSuggestions([]);
        });
    }, 250);
    return () => {
      window.clearTimeout(timer);
      controller.abort();
    };
  }, [input, q]);

  function navigate(next: { q?: string; type?: string; page?: number; size?: number }) {
    const params = new URLSearchParams();
    const nextQ = (next.q ?? q).trim();
    const nextType = next.type ?? type;
    const nextPage = next.page ?? 1;
    const nextSize = next.size ?? size;
    if (nextQ) params.set("q", nextQ);
    if (nextType) params.set("type", nextType);
    if (nextPage > 1) params.set("page", String(nextPage));
    if (nextSize !== 20) params.set("size", String(nextSize));
    setSuggestionsOpen(false);
    router.push(params.toString() ? `/search?${params.toString()}` : "/search", {
      scroll: false,
    });
  }

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    const term =
      suggestionsOpen && activeSuggestion >= 0
        ? suggestions[activeSuggestion]
        : input;
    if (term.trim()) navigate({ q: term });
  }

  function onInputKeyDown(e: React.KeyboardEvent) {
    if (!suggestionsOpen || suggestions.length === 0) return;
    if (e.key === "ArrowDown") {
      e.preventDefault();
      setActiveSuggestion((a) => Math.min(a + 1, suggestions.length - 1));
    } else if (e.key === "ArrowUp") {
      e.preventDefault();
      setActiveSuggestion((a) => Math.max(a - 1, -1));
    } else if (e.key === "Escape") {
      setSuggestionsOpen(false);
      setActiveSuggestion(-1);
    }
  }

  const totalPages = result?.totalPages ?? 1;
  const showPagination = !!result && result.total > 0 && totalPages > 1;

  return (
    <div className="mx-auto w-full max-w-3xl px-5 py-10 sm:py-14">
      <p className="eyebrow">Discover</p>
      <h1 className="mt-2 font-serif text-3xl font-semibold tracking-tight text-ink sm:text-4xl">
        Search
      </h1>
      <p className="mt-2 text-sm leading-relaxed text-muted">
        Find people, organizations, businesses, projects, posts and articles across
        the platform.
      </p>

      <form onSubmit={onSubmit} role="search" className="relative mt-6">
        <label htmlFor="global-search-input" className="sr-only">
          Search
        </label>
        <div className="flex gap-2">
          <div className="relative min-w-0 flex-1">
            <Search
              size={17}
              aria-hidden
              className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-faint"
            />
            <input
              id="global-search-input"
              ref={inputRef}
              value={input}
              onChange={(e) => setInput(e.target.value)}
              onKeyDown={onInputKeyDown}
              onFocus={() => suggestions.length > 0 && setSuggestionsOpen(true)}
              onBlur={() => window.setTimeout(() => setSuggestionsOpen(false), 120)}
              placeholder="Search people, organizations, businesses, projects…"
              autoComplete="off"
              role="combobox"
              aria-expanded={suggestionsOpen && suggestions.length > 0}
              aria-controls="search-suggestions"
              aria-activedescendant={
                activeSuggestion >= 0
                  ? `search-suggestion-${activeSuggestion}`
                  : undefined
              }
              className="input h-12 w-full pl-10 pr-3 text-base"
            />
          </div>
          <button type="submit" className="btn-primary h-12 shrink-0 px-5">
            Search
          </button>
        </div>

        {suggestionsOpen && suggestions.length > 0 && (
          <ul
            id="search-suggestions"
            role="listbox"
            aria-label="Search suggestions"
            className="absolute inset-x-0 top-full z-30 mt-2 overflow-hidden rounded-xl border border-line bg-surface py-1 shadow-raised"
          >
            {suggestions.map((suggestion, index) => (
              <li key={suggestion} role="presentation">
                <button
                  type="button"
                  id={`search-suggestion-${index}`}
                  role="option"
                  aria-selected={index === activeSuggestion}
                  onMouseEnter={() => setActiveSuggestion(index)}
                  onMouseDown={(e) => {
                    e.preventDefault();
                    setInput(suggestion);
                    navigate({ q: suggestion });
                  }}
                  className={`flex w-full items-center gap-2.5 px-4 py-2.5 text-left text-sm ${
                    index === activeSuggestion
                      ? "bg-accent/10 text-accent"
                      : "text-ink"
                  }`}
                >
                  <Search size={14} aria-hidden className="shrink-0 text-faint" />
                  <span className="min-w-0 truncate">{suggestion}</span>
                </button>
              </li>
            ))}
          </ul>
        )}
      </form>

      <div className="mt-5 flex flex-wrap items-center gap-2" role="group" aria-label="Filter by type">
        {SEARCH_FILTERS.map((filter) => {
          const selected = type === filter.value;
          return (
            <button
              key={filter.value || "all"}
              type="button"
              aria-pressed={selected}
              onClick={() => navigate({ type: filter.value })}
              className={`rounded-full border px-3.5 py-1.5 text-sm font-medium transition-colors ${
                selected
                  ? "border-accent bg-accent text-white"
                  : "border-line bg-surface text-muted hover:border-accent/50 hover:text-ink"
              }`}
            >
              {filter.label}
            </button>
          );
        })}
        <label className="ml-auto flex items-center gap-2 text-sm text-muted">
          Per page
          <select
            value={size}
            onChange={(e) => navigate({ size: Number(e.target.value) })}
            className="input px-2 py-1.5 text-sm"
            aria-label="Results per page"
          >
            {PAGE_SIZES.map((s) => (
              <option key={s} value={s}>
                {s}
              </option>
            ))}
          </select>
        </label>
      </div>

      <div className="mt-6" aria-live="polite">
        {!q ? (
          <p className="rounded-xl border border-dashed border-line px-5 py-10 text-center text-sm text-muted">
            Type a name, skill, business or topic above to search the platform.
          </p>
        ) : error ? (
          <div className="space-y-3">
            <Alert kind="error">{error}</Alert>
            <button
              type="button"
              onClick={() => setRetryNonce((n) => n + 1)}
              className="btn-ghost px-4 py-2 text-sm"
            >
              Retry search
            </button>
          </div>
        ) : loading && !result ? (
          <Spinner label={`Searching for “${q}”…`} />
        ) : result ? (
          <>
            <p className="text-sm text-muted">
              {result.total === 0
                ? `No results for “${q}”`
                : `${result.total.toLocaleString()} result${result.total === 1 ? "" : "s"} for “${q}”`}
              {loading && <span className="ml-2 text-faint">Updating…</span>}
            </p>

            {result.items.length === 0 ? (
              <p className="mt-4 rounded-xl border border-dashed border-line px-5 py-10 text-center text-sm text-muted">
                {result.total > 0
                  ? "This page is past the end of the results."
                  : "Try a different spelling, or clear the type filter."}
                {result.total > 0 && (
                  <>
                    {" "}
                    <button
                      type="button"
                      onClick={() => navigate({ page: 1 })}
                      className="font-medium text-accent hover:underline"
                    >
                      Go to the first page
                    </button>
                  </>
                )}
              </p>
            ) : (
              <ul className={`mt-4 space-y-3 ${loading ? "opacity-60" : ""}`}>
                {result.items.map((item) => {
                  const body = (
                    <>
                      {safeImageUrl(item.imageUrl) ? (
                        // eslint-disable-next-line @next/next/no-img-element
                        <img
                          src={safeImageUrl(item.imageUrl) ?? undefined}
                          alt=""
                          loading="lazy" decoding="async" width={40} height={40}
                          className="h-10 w-10 shrink-0 rounded-lg object-cover"
                        />
                      ) : (
                        <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-accent-soft text-accent">
                          <SearchTypeIcon type={item.type} size={18} />
                        </span>
                      )}
                      <span className="min-w-0 flex-1">
                        <span className="flex min-w-0 items-center gap-2">
                          <span className="min-w-0 truncate font-medium text-ink">
                            {item.title}
                          </span>
                          <SearchTypeBadge type={item.type} />
                        </span>
                        {item.subtitle && (
                          <span className="mt-0.5 block truncate text-sm text-muted">
                            {item.subtitle}
                          </span>
                        )}
                        {item.description && item.description !== item.subtitle && (
                          <span className="mt-0.5 line-clamp-2 block text-sm text-faint">
                            {item.description}
                          </span>
                        )}
                      </span>
                      {item.url && (
                        <ArrowRight size={16} aria-hidden className="shrink-0 text-faint" />
                      )}
                    </>
                  );
                  const className =
                    "flex items-center gap-3.5 rounded-xl border border-line bg-surface p-4 shadow-card transition hover:border-accent/40";
                  return (
                    <li key={`${item.type}-${item.id || item.url}-${item.title}`}>
                      {safeInternalPath(item.url) ? (
                        <Link href={safeInternalPath(item.url) as string} className={className}>
                          {body}
                        </Link>
                      ) : safeHttpUrl(item.url) ? (
                        <a
                          href={safeHttpUrl(item.url) as string}
                          target="_blank"
                          rel="noopener noreferrer"
                          className={className}
                        >
                          {body}
                        </a>
                      ) : (
                        <div className={className}>{body}</div>
                      )}
                    </li>
                  );
                })}
              </ul>
            )}

            {showPagination && (
              <nav
                aria-label="Search result pages"
                className="mt-6 flex flex-wrap items-center justify-center gap-1.5"
              >
                <button
                  type="button"
                  disabled={page <= 1 || loading}
                  onClick={() => navigate({ page: page - 1 })}
                  className="flex items-center gap-1 rounded-lg border border-line bg-surface px-3 py-2 text-sm font-medium text-muted transition hover:text-ink disabled:opacity-40"
                >
                  <ChevronLeft size={15} aria-hidden /> Previous
                </button>
                {pageWindow(page, totalPages).map((p, i) =>
                  p === "…" ? (
                    <span key={`gap-${i}`} className="px-1 text-faint" aria-hidden>
                      …
                    </span>
                  ) : (
                    <button
                      key={p}
                      type="button"
                      aria-current={p === page ? "page" : undefined}
                      aria-label={`Page ${p}`}
                      disabled={loading}
                      onClick={() => navigate({ page: p })}
                      className={`min-w-9 rounded-lg border px-2.5 py-2 text-sm font-medium transition disabled:opacity-40 ${
                        p === page
                          ? "border-accent bg-accent text-white"
                          : "border-line bg-surface text-muted hover:text-ink"
                      }`}
                    >
                      {p}
                    </button>
                  ),
                )}
                <button
                  type="button"
                  disabled={page >= totalPages || loading}
                  onClick={() => navigate({ page: page + 1 })}
                  className="flex items-center gap-1 rounded-lg border border-line bg-surface px-3 py-2 text-sm font-medium text-muted transition hover:text-ink disabled:opacity-40"
                >
                  Next <ChevronRight size={15} aria-hidden />
                </button>
              </nav>
            )}
          </>
        ) : null}
      </div>
    </div>
  );
}
