import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { SiteFooter, SiteHeader } from "@/components/ui";
import { TemplateRenderer } from "@/components/templates";
import {
  SITE_URL,
  fetchPublicPortfolio,
  truncate,
} from "@/lib/public-portfolio";
import type { PublicPortfolio } from "@/lib/api";

/**
 * Shared rendering + metadata for the public Showcase routes:
 *   /u/{username}         — the owner's default portfolio
 *   /u/{username}/{slug}  — an additional portfolio (Phase 11, premium)
 * Both serve a published snapshot; only the fetch path, canonical URL,
 * and (when named) the title differ.
 */

function displayName(data: PublicPortfolio): string {
  return data.profile.fullName?.trim() || data.username;
}

function description(data: PublicPortfolio): string {
  const { profile } = data;
  const source =
    profile.bio?.trim() ||
    profile.headline?.trim() ||
    `${displayName(data)}'s Showcase on Shilp — projects, experience, and proof of work.`;
  return truncate(source, 160);
}

function canonicalPath(data: PublicPortfolio, slug?: string): string {
  return slug
    ? `/u/${data.username}/${encodeURIComponent(slug)}`
    : `/u/${data.username}`;
}

export async function generatePublicMetadata(
  username: string,
  slug?: string,
): Promise<Metadata> {
  let data: PublicPortfolio | null = null;
  try {
    data = await fetchPublicPortfolio(username, slug);
  } catch {
    // Metadata must never take the page down; the page render itself will
    // surface backend failures through the error boundary.
    data = null;
  }
  if (!data) {
    return {
      title: "Showcase not found",
      description: "This Shilp Showcase does not exist or is not published.",
      robots: { index: false, follow: false },
    };
  }

  const name = displayName(data);
  const headline = data.profile.headline?.trim();
  const portfolioName = slug ? data.portfolioName?.trim() : undefined;
  const title = portfolioName
    ? `${name} — ${portfolioName} | Shilp`
    : headline
      ? `${name} — ${headline} | Shilp`
      : `${name} | Shilp`;
  const desc = description(data);
  const canonical = canonicalPath(data, slug);
  const avatar =
    data.profile.avatarUrl && /^https?:\/\//i.test(data.profile.avatarUrl)
      ? data.profile.avatarUrl
      : undefined;

  return {
    // Absolute: the root layout's "%s · Shilp" template must not append a
    // second "| Shilp" to the title format above.
    title: { absolute: title },
    description: desc,
    alternates: { canonical },
    openGraph: {
      type: "profile",
      title,
      description: desc,
      url: canonical,
      siteName: "Shilp",
      ...(avatar ? { images: [{ url: avatar, alt: `Portrait of ${name}` }] } : {}),
    },
    twitter: {
      card: avatar ? "summary_large_image" : "summary",
      title,
      description: desc,
      ...(avatar ? { images: [avatar] } : {}),
    },
  };
}

function personJsonLd(data: PublicPortfolio, slug?: string) {
  const { profile } = data;
  const sameAs = data.socialLinks
    .map((link) => link.url)
    .filter((url) => /^https?:\/\//i.test(url));
  return {
    "@context": "https://schema.org",
    "@type": "Person",
    name: displayName(data),
    ...(profile.headline ? { jobTitle: profile.headline } : {}),
    description: description(data),
    url: `${SITE_URL}${canonicalPath(data, slug)}`,
    ...(profile.avatarUrl && /^https?:\/\//i.test(profile.avatarUrl)
      ? { image: profile.avatarUrl }
      : {}),
    // Email is present in the payload only when the owner opted in.
    ...(profile.email ? { email: profile.email } : {}),
    ...(profile.location
      ? { address: { "@type": "PostalAddress", addressLocality: profile.location } }
      : {}),
    ...(sameAs.length > 0 ? { sameAs } : {}),
  };
}

export async function PublicPortfolioPage({
  username,
  slug,
}: {
  username: string;
  slug?: string;
}) {
  const data = await fetchPublicPortfolio(username, slug);
  if (!data) notFound();

  return (
    <>
      <SiteHeader />
      <main id="main-content" tabIndex={-1} className="mx-auto w-full max-w-5xl px-5 pb-20 pt-10 sm:pt-14">
        <script
          type="application/ld+json"
          // JSON.stringify output is escaped for "</script>" sequences that
          // could appear in user-entered text.
          dangerouslySetInnerHTML={{
            __html: JSON.stringify(personJsonLd(data, slug)).replace(/</g, "\\u003c"),
          }}
        />
        {/* Render the snapshot's template (unknown -> Showcase Default). */}
        <TemplateRenderer data={data} />
      </main>
      <SiteFooter />
    </>
  );
}
