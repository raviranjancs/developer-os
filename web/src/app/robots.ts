import type { MetadataRoute } from "next";
import { SITE_URL } from "@/lib/public-portfolio";

export default function robots(): MetadataRoute.Robots {
  return {
    rules: {
      userAgent: "*",
      allow: ["/", "/u/"],
      disallow: [
        "/dashboard",
        "/dashboard/",
        "/super-admin",
        "/api/",
        "/forgot-password",
        "/reset-password",
        "/verify-email",
      ],
    },
    sitemap: `${SITE_URL}/sitemap.xml`,
    host: SITE_URL,
  };
}
