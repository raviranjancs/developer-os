import { Suspense } from "react";
import { PageHeading } from "@/components/ui";
import { IntegrationsPanel } from "@/components/module-panels";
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
        title="Integration Hub"
        description="Connect your GitHub, LeetCode and GeeksforGeeks usernames. They appear as connected profiles on your public page."
      />
      <Suspense fallback={null}>
        <IntegrationsPanel initialProvider={initial} />
      </Suspense>
    </div>
  );
}
