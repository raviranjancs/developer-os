import type { MetadataRoute } from "next";
import { SITE_URL, fetchSitemapUsernames } from "@/lib/public-portfolio";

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

  const showcaseRoutes: MetadataRoute.Sitemap = usernames.map((entry) => ({
    // Phase 11: entries with a slug are additional portfolios.
    url: entry.slug
      ? `${SITE_URL}/u/${encodeURIComponent(entry.username)}/${encodeURIComponent(entry.slug)}`
      : `${SITE_URL}/u/${encodeURIComponent(entry.username)}`,
    ...(entry.updatedAt ? { lastModified: entry.updatedAt } : {}),
    changeFrequency: "weekly" as const,
    priority: entry.slug ? 0.7 : 0.8,
  }));

  return [...staticRoutes, ...showcaseRoutes];
}
