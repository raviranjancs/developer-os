import { PageHeading } from "@/components/ui";
import { LabPanel } from "@/components/module-panels";

/** Legacy admin-panel tab: Engineering Lab (per-user, owner-scoped /me APIs). */
export default function Page() {
  return (
    <div className="space-y-8">
      <PageHeading eyebrow="Developer" title="Technical Lab" description="Experiments and prototypes: objective, progress, results and lessons — published experiments appear on your public page." />
      <LabPanel />
    </div>
  );
}
