import type { Metadata } from "next";
import {
  PublicPortfolioPage,
  generatePublicMetadata,
} from "@/components/showcase/public-portfolio-page";

interface PageProps {
  params: Promise<{ username: string }>;
}

// Published snapshots are cached by the backend for 60s; match it with ISR
// so re-publishing shows up within a minute without hammering the API.
export const revalidate = 60;

export async function generateMetadata({ params }: PageProps): Promise<Metadata> {
  const { username } = await params;
  return generatePublicMetadata(username);
}

export default async function PublicShowcasePage({ params }: PageProps) {
  const { username } = await params;
  return <PublicPortfolioPage username={username} />;
}
