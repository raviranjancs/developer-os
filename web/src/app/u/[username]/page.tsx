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

interface PageProps {
  params: Promise<{ username: string }>;
}

// Published snapshots are cached by the backend for 60s; match it with ISR
// so re-publishing shows up within a minute without hammering the API.
export const revalidate = 60;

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

export async function generateMetadata({ params }: PageProps): Promise<Metadata> {
  const { username } = await params;
  let data: PublicPortfolio | null = null;
  try {
    data = await fetchPublicPortfolio(username);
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
  const title = headline ? `${name} — ${headline} | Shilp` : `${name} | Shilp`;
  const desc = description(data);
  const canonical = `/u/${data.username}`;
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

function personJsonLd(data: PublicPortfolio) {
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
    url: `${SITE_URL}/u/${data.username}`,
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

export default async function PublicShowcasePage({ params }: PageProps) {
  const { username } = await params;
  const data = await fetchPublicPortfolio(username);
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
            __html: JSON.stringify(personJsonLd(data)).replace(/</g, "\\u003c"),
          }}
        />
        {/* Phase 5: render the snapshot's template (unknown -> Showcase Default). */}
        <TemplateRenderer data={data} />
      </main>
      <SiteFooter />
    </>
  );
}
