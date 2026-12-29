/**
 * Active-portfolio editing context (multi-portfolio content).
 *
 * The dashboard edits one portfolio at a time. The selected portfolio id
 * is remembered in localStorage; the API client sends it as the
 * `X-Portfolio-Id` header on /me *content* requests. When nothing is
 * stored the header is absent and the backend edits the default
 * portfolio — so a fresh browser, or a cleared selection, always lands
 * on the default.
 *
 * The header is deliberately NOT sent to portfolio management itself,
 * billing, auth/account, business, social, or organization endpoints:
 * those are account-level, not per-portfolio content.
 */

export const ACTIVE_PORTFOLIO_KEY = "veyra_active_portfolio_id";
export const ACTIVE_PORTFOLIO_EVENT = "veyra:active-portfolio-changed";
export const PORTFOLIO_ID_HEADER = "X-Portfolio-Id";

/**
 * First /me segments that are account-level rather than portfolio
 * content. Note `social-links` is content (public profile links) and is
 * NOT excluded — only the social graph (`posts`, `follows`, …) is.
 */
const NON_CONTENT_SEGMENTS = new Set([
  "portfolios", // portfolio management itself
  "billing",
  "account", // username / email verification (auth-adjacent)
  "business",
  "organizations",
  "organization-invites",
  "posts",
  "saved-posts",
  "follows",
  "comments",
  "social",
  "latex-documents", // account-level documents, not portfolio content
  "snippets", // account-level code snippets
  "playgrounds", // account-level code playgrounds
  "github-studio",
]);

/**
 * True when `path` is a /me content request that should carry the
 * active-portfolio header: /api/v1/me itself (counts for the active
 * portfolio) and every /api/v1/me/* segment except the account-level
 * ones above. Auth, public, template-catalogue, and super-admin paths
 * never carry it.
 */
export function isPortfolioContentPath(path: string): boolean {
  const pathname = path.split(/[?#]/, 1)[0];
  const match = /^\/api\/v1\/me(?:\/([^/]+))?(?:\/.*)?$/.exec(pathname);
  if (!match) return false;
  const segment = match[1];
  if (!segment) return true; // bare /api/v1/me
  return !NON_CONTENT_SEGMENTS.has(segment);
}

/** Stored active portfolio id, or null (= backend default portfolio). */
export function getActivePortfolioId(): string | null {
  if (typeof window === "undefined") return null;
  try {
    const value = window.localStorage.getItem(ACTIVE_PORTFOLIO_KEY);
    return value && value.trim() ? value : null;
  } catch {
    return null;
  }
}

/**
 * Persist the active portfolio (null clears back to the default) and
 * notify listeners in this tab (sidebar switcher, avatar, …).
 */
export function setActivePortfolioId(id: string | null): void {
  if (typeof window === "undefined") return;
  try {
    if (id) window.localStorage.setItem(ACTIVE_PORTFOLIO_KEY, id);
    else window.localStorage.removeItem(ACTIVE_PORTFOLIO_KEY);
  } catch {
    /* storage unavailable — selection lasts until reload */
  }
  window.dispatchEvent(
    new CustomEvent<string | null>(ACTIVE_PORTFOLIO_EVENT, { detail: id }),
  );
}

export function clearActivePortfolioId(): void {
  setActivePortfolioId(null);
}

/** A portfolio is locked when the DTO says so, in either spelling. */
export function isLockedPortfolio(portfolio: {
  locked?: boolean | null;
  status?: string | null;
}): boolean {
  return portfolio.locked === true || portfolio.status === "LOCKED";
}

/**
 * Slugs that collide with real child routes under /u/{username}/ and can
 * never be portfolio slugs: `resume` (public resume), `posts`
 * (social profile) and `articles` (Phase 8A public article pages).
 * The static routes win over /u/{username}/[slug], so a portfolio
 * with one of these slugs would be unreachable.
 */
export const RESERVED_PORTFOLIO_SLUGS = ["resume", "posts", "articles"] as const;

export function isReservedPortfolioSlug(slug: string): boolean {
  return (RESERVED_PORTFOLIO_SLUGS as readonly string[]).includes(
    slug.trim().toLowerCase(),
  );
}
