import { redirect } from "next/navigation";

/**
 * Phase 12: single portfolio per user. Additional-portfolio slug URLs
 * (Phase 11 premium feature, removed from the product surface)
 * redirect to the user's one public page.
 */
export default async function PublicPortfolioSlugPage({
  params,
}: {
  params: Promise<{ username: string; slug: string }>;
}) {
  const { username } = await params;
  redirect(`/u/${encodeURIComponent(username)}`);
}
