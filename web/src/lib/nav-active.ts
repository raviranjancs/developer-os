/**
 * Phase 16 — exactly-one-active navigation matching.
 *
 * Bug fixed: the old matcher stripped "?query" and "#hash" from nav
 * hrefs and prefix-matched the pathname, so every item sharing a
 * route lit up together (GitHub Sync also highlighted GFG, LeetCode
 * and Integration Hub — 4 items; Profile & Bio also highlighted
 * Projects and Project Editor — 3 items).
 *
 * Rules:
 * - An href with a query (e.g. ?provider=GITHUB) is active only when
 *   the pathname matches AND every query param in the href equals the
 *   current URL's param.
 * - An href with a hash (e.g. #projects) is active only when the
 *   pathname matches AND the current hash equals it.
 * - A plain href is active only on an exact pathname match, or a
 *   nested route under it (pathname + "/…") — never when a sibling
 *   query/hash item is the real match: plain "/dashboard/integrations"
 *   must not light up for "?provider=GITHUB", and plain
 *   "/dashboard/showcase" must not light up for "#projects".
 *   Callers pass `siblings` (all nav hrefs) so a plain item yields to
 *   a more specific sibling; without siblings it still requires the
 *   current URL to carry no query/hash that a specific item would own
 *   only when `specific` is false — see activeNavHref, which is the
 *   entry point the sidebar uses and guarantees a single winner.
 */

export interface NavLocation {
  pathname: string;
  /** e.g. "?provider=GITHUB" or "" */
  search: string;
  /** e.g. "#projects" or "" */
  hash: string;
}

interface ParsedHref {
  path: string;
  params: URLSearchParams;
  hash: string;
}

function parseHref(href: string): ParsedHref {
  const [beforeHash, hashPart = ""] = href.split("#", 2);
  const [path, queryPart = ""] = beforeHash.split("?", 2);
  return {
    path,
    params: new URLSearchParams(queryPart),
    hash: hashPart ? `#${hashPart}` : "",
  };
}

function pathMatches(hrefPath: string, pathname: string): boolean {
  if (hrefPath === "/dashboard") return pathname === hrefPath;
  return pathname === hrefPath || pathname.startsWith(`${hrefPath}/`);
}

/** Specificity score: -1 = no match, higher = more specific match. */
export function navMatchScore(href: string, location: NavLocation): number {
  const { path, params, hash } = parseHref(href);
  if (!pathMatches(path, location.pathname)) return -1;

  let score = path.length;
  const current = new URLSearchParams(location.search);
  for (const [key, value] of params) {
    if (current.get(key) !== value) return -1;
    score += 100;
  }
  if (hash) {
    if (location.hash !== hash) return -1;
    score += 100;
  }
  // Exact path beats a nested-route prefix match.
  if (pathname_isExact(path, location.pathname)) score += 10;
  return score;
}

function pathname_isExact(path: string, pathname: string): boolean {
  return path === pathname;
}

/**
 * The single active href for a location, or null. The most specific
 * match wins; ties resolve to the first href in nav order, so the
 * result is always exactly one item (or none).
 */
export function activeNavHref(
  hrefs: readonly string[],
  location: NavLocation,
): string | null {
  let best: string | null = null;
  let bestScore = -1;
  for (const href of hrefs) {
    const score = navMatchScore(href, location);
    if (score > bestScore) {
      bestScore = score;
      best = href;
    }
  }
  return best;
}

export function isNavItemActive(
  href: string,
  hrefs: readonly string[],
  location: NavLocation,
): boolean {
  return activeNavHref(hrefs, location) === href;
}
