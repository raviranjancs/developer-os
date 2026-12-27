import { PageHeading } from "@/components/ui";
import { ResearchPanel } from "@/components/module-panels";

/** Legacy admin-panel tab: Research Papers (per-user, owner-scoped /me APIs). */
export default function Page() {
  return (
    <div className="space-y-8">
      <PageHeading eyebrow="Admin Panel" title="Research Papers" description="Investigations & papers for your public page." />
      <ResearchPanel />
    </div>
  );
}
