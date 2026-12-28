import type { MetadataRoute } from "next";
import { SITE_URL, fetchSitemapUsernames } from "@/lib/public-portfolio";
import { API_BASE } from "@/lib/api";
import { isNoindexUsername } from "@/lib/test-accounts";
import { isReservedPortfolioSlug } from "@/lib/active-portfolio";

// Regenerate at most hourly; fetchSitemapUsernames degrades to [] when the
// backend is down, so the build and the sitemap never fail because of it.
export const revalidate = 3600;

export default async function sitemap(): Promise<MetadataRoute.Sitemap> {
  const usernames = await fetchSitemapUsernames();

  const staticRoutes: MetadataRoute.Sitemap = [
    {
      url: SITE_URL,
      changeFrequency: "weekly",
      priority: 1,
    },
    {
      url: `${SITE_URL}/signup`,
      changeFrequency: "monthly",
      priority: 0.6,
    },
    {
      url: `${SITE_URL}/login`,
      changeFrequency: "monthly",
      priority: 0.4,
    },
  ];

  // Multi-portfolio: entries without a slug are default portfolios
  // (/u/{username} + its /resume); entries with a slug are additional
  // published portfolios (/u/{username}/{slug}).
  // Phase 20: drop malformed usernames/slugs (whitespace/slashes would
  // mint broken URLs), reserved slugs (resume/posts are built-in
  // routes, never portfolios), and invalid dates; dedupe
  // case-insensitively per username+slug.
  // fetchSitemapUsernames already degrades to [] on backend failure,
  // so this route never 500s because the API is down.
  const byPortfolio = new Map<string, (typeof usernames)[number]>();
  for (const entry of usernames) {
    const username = entry.username.trim();
    if (!username || /[\s/?#]/.test(username)) continue;
    if (isNoindexUsername(username)) continue; // test accounts: noindex
    const slug = entry.slug?.trim() || null;
    if (slug && (/[\s/?#]/.test(slug) || isReservedPortfolioSlug(slug))) continue;
    const updatedAt =
      entry.updatedAt && !Number.isNaN(Date.parse(entry.updatedAt))
        ? entry.updatedAt
        : null;
    const key = `${username.toLowerCase()}/${(slug ?? "").toLowerCase()}`;
    if (!byPortfolio.has(key)) {
      byPortfolio.set(key, { ...entry, username, slug, updatedAt });
    }
  }
  const showcaseRoutes: MetadataRoute.Sitemap = [...byPortfolio.values()].flatMap(
    (entry) =>
      entry.slug
        ? [
            {
              url: `${SITE_URL}/u/${encodeURIComponent(entry.username)}/${encodeURIComponent(entry.slug)}`,
              ...(entry.updatedAt ? { lastModified: entry.updatedAt } : {}),
              changeFrequency: "weekly" as const,
              priority: 0.7,
            },
          ]
        : [
            {
              url: `${SITE_URL}/u/${encodeURIComponent(entry.username)}`,
              ...(entry.updatedAt ? { lastModified: entry.updatedAt } : {}),
              changeFrequency: "weekly" as const,
              priority: 0.8,
            },
            // Phase 17: auto-generated public resume for the default
            // portfolio's snapshot.
            {
              url: `${SITE_URL}/u/${encodeURIComponent(entry.username)}/resume`,
              ...(entry.updatedAt ? { lastModified: entry.updatedAt } : {}),
              changeFrequency: "weekly" as const,
              priority: 0.6,
            },
          ],
  );

  let businessRoutes: MetadataRoute.Sitemap = [];
  try {
    const res = await fetch(`${API_BASE}/api/v1/public/sitemap-businesses`, {
      headers: { Accept: "application/json" }, next: { revalidate: 3600 },
      signal: AbortSignal.timeout(5000) });
    if (res.ok) {
      const body = await res.json().catch(() => null);
      const data = Array.isArray(body?.data) ? body.data : [];
      businessRoutes = data
        .filter((e: { slug?: string }) => e.slug && !/[\s/?#]/.test(e.slug))
        .map((e: { slug: string; updatedAt?: string }) => ({
          url: `${SITE_URL}/b/${encodeURIComponent(e.slug)}`,
          ...(e.updatedAt && !Number.isNaN(Date.parse(e.updatedAt))
            ? { lastModified: e.updatedAt } : {}),
          changeFrequency: "weekly" as const, priority: 0.8 }));
    }
  } catch { /* backend down: sitemap still serves */ }
  return [...staticRoutes, ...showcaseRoutes, ...businessRoutes];
}
