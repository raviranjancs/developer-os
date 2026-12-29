import { Suspense } from "react";
import { PageHeading } from "@/components/ui";
import { IntegrationsPanel } from "@/components/module-panels";
import { GitHubStudio } from "@/components/github-studio";
import type { IntegrationProvider } from "@/lib/api";

/**
 * Legacy admin-panel Integration Hub. The GeeksforGeeks / LeetCode /
 * GitHub menubar items deep-link here with ?provider=.
 */
export default async function Page({
  searchParams,
}: {
  searchParams: Promise<{ provider?: string }>;
}) {
  const { provider } = await searchParams;
  const initial: IntegrationProvider =
    provider === "LEETCODE" || provider === "GFG" ? provider : "GITHUB";
  return (
    <div className="space-y-8">
      <PageHeading
        eyebrow="Admin Panel"
        title="GitHub Studio"
        description="Connect your GitHub, LeetCode and GeeksforGeeks usernames, sync real stats, and browse your repositories and activity."
      />
      <Suspense fallback={null}>
        <IntegrationsPanel initialProvider={initial} />
      </Suspense>
      <GitHubStudio />
    </div>
  );
}
