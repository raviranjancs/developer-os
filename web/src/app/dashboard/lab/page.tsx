import { PageHeading } from "@/components/ui";
import { LabPanel } from "@/components/module-panels";

/** Legacy admin-panel tab: Engineering Lab (per-user, owner-scoped /me APIs). */
export default function Page() {
  return (
    <div className="space-y-8">
      <PageHeading eyebrow="Admin Panel" title="Engineering Lab" description="Experimental builds & prototypes for your public page." />
      <LabPanel />
    </div>
  );
}
