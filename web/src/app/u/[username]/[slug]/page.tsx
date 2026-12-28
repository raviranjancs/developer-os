import type { Metadata } from "next";
import { redirect } from "next/navigation";
import {
  PublicPortfolioPage,
  generatePublicMetadata,
} from "@/components/showcase/public-portfolio-page";
import { isReservedPortfolioSlug } from "@/lib/active-portfolio";

interface PageProps {
  params: Promise<{ username: string; slug: string }>;
}

// Additional portfolio (Premium, up to 5): renders that portfolio's own
// published snapshot at /u/{username}/{slug}. Same 60s ISR as the
// default portfolio route; the parent segment's not-found/error
// boundaries apply.
//
// Reserved slugs: `resume` and `posts` are built-in child routes
// (/u/{username}/resume, /u/{username}/posts) and can never be
// portfolio slugs — the static segments already win for the exact
// lowercase spelling; other casings land here and canonicalise to the
// built-in page instead of looking up a portfolio that cannot exist.
export const revalidate = 60;

export async function generateMetadata({ params }: PageProps): Promise<Metadata> {
  const { username, slug } = await params;
  if (isReservedPortfolioSlug(slug)) {
    return {
      title: "Page not found",
      robots: { index: false, follow: false },
    };
  }
  return generatePublicMetadata(username, slug);
}

export default async function PublicPortfolioSlugPage({ params }: PageProps) {
  const { username, slug } = await params;
  if (isReservedPortfolioSlug(slug)) {
    redirect(`/u/${encodeURIComponent(username)}/${slug.trim().toLowerCase()}`);
  }
  return <PublicPortfolioPage username={username} slug={slug} />;
}
