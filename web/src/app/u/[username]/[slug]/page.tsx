import type { Metadata } from "next";
import {
  PublicPortfolioPage,
  generatePublicMetadata,
} from "@/components/showcase/public-portfolio-page";

interface PageProps {
  params: Promise<{ username: string; slug: string }>;
}

// Additional portfolio (Phase 11, premium). Same 60s ISR as the default
// portfolio route; the parent segment's not-found/error boundaries apply.
export const revalidate = 60;

export async function generateMetadata({ params }: PageProps): Promise<Metadata> {
  const { username, slug } = await params;
  return generatePublicMetadata(username, slug);
}

export default async function PublicPortfolioSlugPage({ params }: PageProps) {
  const { username, slug } = await params;
  return <PublicPortfolioPage username={username} slug={slug} />;
}
