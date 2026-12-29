/**
 * Server-side fetching for the public Showcase pages (Phase 4).
 *
 * Only import this from Server Components / route metadata / sitemap —
 * it relies on Next.js fetch caching (ISR revalidate) and must never ship
 * to the browser bundle. Client components use the types and owner APIs
 * from "@/lib/api" instead.
 */
import {
  API_BASE,
  type PublicArticleDetail,
  type PublicPortfolio,
} from "@/lib/api";

/** Canonical site origin for metadata, sitemap, and robots. */
export const SITE_URL = (
  process.env.NEXT_PUBLIC_SITE_URL ?? "http://localhost:3000"
).replace(/\/$/, "");

interface Envelope<T> {
  success: boolean;
  message?: string;
  data: T;
}

/**
 * Fetch a published portfolio snapshot.
 *
 * Returns null for 404 (unknown / unpublished / suspended username) so the
 * page can call notFound(). Any other failure (backend down, 5xx) throws,
 * which renders the segment error boundary instead of caching a broken
 * page as if the user did not exist.
 */
export async function fetchPublicPortfolio(
  username: string,
  /** Phase 11: additional-portfolio slug; omit for the default portfolio. */
  slug?: string,
): Promise<PublicPortfolio | null> {
  const res = await fetch(
    slug
      ? `${API_BASE}/api/v1/public/u/${encodeURIComponent(username)}/${encodeURIComponent(slug)}`
      : `${API_BASE}/api/v1/public/u/${encodeURIComponent(username)}`,
    {
      headers: { Accept: "application/json" },
      // Published snapshots change only on re-publish; 60s ISR matches the
      // backend's own per-username cache TTL.
      next: { revalidate: 60 },
    },
  );
  if (res.status === 404) return null;
  if (!res.ok) {
    throw new Error(`Public portfolio request failed (${res.status}).`);
  }
  const body = (await res.json().catch(() => null)) as Envelope<PublicPortfolio> | null;
  const data = body && "data" in body ? body.data : null;
  if (!data || typeof data !== "object" || !data.profile) {
    throw new Error("Public portfolio response was malformed.");
  }
  // Tolerate missing collections rather than crashing the page render.
  return {
    ...data,
    projects: data.projects ?? [],
    experiences: data.experiences ?? [],
    education: data.education ?? [],
    skills: data.skills ?? [],
    achievements: data.achievements ?? [],
    certifications: data.certifications ?? [],
    socialLinks: data.socialLinks ?? [],
    // Connected profiles render from the snapshot even before any
    // stats sync; default them like every other collection.
    integrations: data.integrations ?? [],
    articles: data.articles ?? [],
    labExperiments: data.labExperiments ?? [],
    research: data.research ?? [],
    dsaProblems: data.dsaProblems ?? [],
    stories: data.stories ?? [],
  };
}

/**
 * Phase 8A — fetch one published article live from
 * GET /api/v1/public/u/{username}/articles/{slug}. Draft/archived,
 * private-profile and unknown articles are all 404 -> null (the page
 * calls notFound()). Short revalidate: publish/unpublish is live
 * server-side, so this must not lag like the snapshot does.
 */
export async function fetchPublicArticle(
  username: string,
  slug: string,
): Promise<PublicArticleDetail | null> {
  const res = await fetch(
    `${API_BASE}/api/v1/public/u/${encodeURIComponent(username)}/articles/${encodeURIComponent(slug)}`,
    {
      headers: { Accept: "application/json" },
      next: { revalidate: 30 },
    },
  );
  if (res.status === 404) return null;
  if (!res.ok) {
    throw new Error(`Public article request failed (${res.status}).`);
  }
  const body = (await res.json().catch(() => null)) as
    | Envelope<PublicArticleDetail>
    | null;
  const data = body && "data" in body ? body.data : null;
  if (!data || typeof data !== "object" || !data.title) {
    throw new Error("Public article response was malformed.");
  }
  return { ...data, tags: data.tags ?? [] };
}

export interface SitemapUsername {
  username: string;
  /** Phase 11: additional-portfolio slug; null/absent = default portfolio. */
  slug?: string | null;
  updatedAt: string | null;
}

/**
 * Published usernames for the sitemap. Degrades to an empty list when the
 * backend is unreachable so `next build` never fails because the API is
 * down; the sitemap then contains just the static routes.
 */
export async function fetchSitemapUsernames(): Promise<SitemapUsername[]> {
  try {
    const res = await fetch(`${API_BASE}/api/v1/public/sitemap-usernames`, {
      headers: { Accept: "application/json" },
      next: { revalidate: 3600 },
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) return [];
    const body = (await res.json().catch(() => null)) as
      | Envelope<SitemapUsername[]>
      | null;
    const data = body && "data" in body ? body.data : null;
    if (!Array.isArray(data)) return [];
    return data.filter(
      (entry): entry is SitemapUsername =>
        Boolean(entry) && typeof entry.username === "string" && entry.username.length > 0,
    );
  } catch {
    return [];
  }
}

/** Trim text to a meta-description-friendly length on a word boundary. */
export function truncate(text: string, max = 160): string {
  const clean = text.replace(/\s+/g, " ").trim();
  if (clean.length <= max) return clean;
  const cut = clean.slice(0, max - 1);
  const lastSpace = cut.lastIndexOf(" ");
  return `${(lastSpace > max * 0.6 ? cut.slice(0, lastSpace) : cut).trimEnd()}…`;
}
