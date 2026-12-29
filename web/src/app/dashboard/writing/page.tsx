import { PageHeading } from "@/components/ui";
import { WritingPanel } from "@/components/module-panels";

/** Phase 8A Writing Studio (per-user, owner-scoped /me/articles). */
export default function Page() {
  return (
    <div className="space-y-8">
      <PageHeading eyebrow="Admin Panel" title="Writing Studio" description="Write in markdown, save drafts, publish to your public article page." />
      <WritingPanel />
    </div>
  );
}
