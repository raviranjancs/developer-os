import type { PublicPortfolio } from "@/lib/api";
import type { PublicActivity } from "@/lib/activity";
import { OneaiosDeveloperTemplate } from "./oneaios-developer";

/**
 * Phase 12: ONE public design — the clone of the legacy raviranjan-os
 * public panel. There is no template selection in the product anymore;
 * a snapshot's stored templateKey/themeOptions (from the removed
 * template marketplace) are ignored so every user's page renders the
 * same clone design. The old template components remain in the repo
 * dormant (backend template/billing code likewise) for data safety.
 */
export function TemplateRenderer({
  data,
  preview = false,
  activity = null,
}: {
  data: PublicPortfolio;
  preview?: boolean;
  activity?: PublicActivity | null;
}) {
  return (
    <div className="rounded-2xl border border-line bg-bg px-5 py-8 text-ink shadow-card sm:px-8 sm:py-10">
      <OneaiosDeveloperTemplate data={data} preview={preview} activity={activity} />
    </div>
  );
}
