import type { MetadataRoute } from "next";
import { SITE_URL, fetchSitemapUsernames } from "@/lib/public-portfolio";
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

  return [...staticRoutes, ...showcaseRoutes];
}
