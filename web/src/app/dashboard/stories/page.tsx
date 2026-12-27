import { PageHeading } from "@/components/ui";
import { StoriesPanel } from "@/components/module-panels";

/** Legacy admin-panel tab: Contribution Stories (per-user, owner-scoped /me APIs). */
export default function Page() {
  return (
    <div className="space-y-8">
      <PageHeading eyebrow="Admin Panel" title="Contribution Stories" description="Why you contributed — open-source stories." />
      <StoriesPanel />
    </div>
  );
}
