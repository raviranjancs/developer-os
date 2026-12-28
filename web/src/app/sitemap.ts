import type { MetadataRoute } from "next";
import { SITE_URL, fetchSitemapUsernames } from "@/lib/public-portfolio";
import { API_BASE } from "@/lib/api";
import { isNoindexUsername } from "@/lib/test-accounts";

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

  // Phase 12: one public page per user; dedupe any slug entries the
  // backend still reports for dormant additional portfolios.
  // Phase 20: drop malformed usernames (whitespace/slashes would mint
  // broken URLs) and invalid dates; dedupe case-insensitively.
  // fetchSitemapUsernames already degrades to [] on backend failure,
  // so this route never 500s because the API is down.
  const byUsername = new Map<string, (typeof usernames)[number]>();
  for (const entry of usernames) {
    const username = entry.username.trim();
    if (!username || /[\s/?#]/.test(username)) continue;
    if (isNoindexUsername(username)) continue; // test accounts: noindex
    const updatedAt =
      entry.updatedAt && !Number.isNaN(Date.parse(entry.updatedAt))
        ? entry.updatedAt
        : null;
    const key = username.toLowerCase();
    if (!byUsername.has(key)) byUsername.set(key, { ...entry, username, updatedAt });
  }
  const showcaseRoutes: MetadataRoute.Sitemap = [...byUsername.values()].flatMap(
    (entry) => [
      {
        url: `${SITE_URL}/u/${encodeURIComponent(entry.username)}`,
        ...(entry.updatedAt ? { lastModified: entry.updatedAt } : {}),
        changeFrequency: "weekly" as const,
        priority: 0.8,
      },
      // Phase 17: auto-generated public resume for the same snapshot.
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
