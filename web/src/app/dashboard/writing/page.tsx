import { PageHeading } from "@/components/ui";
import { WritingPanel } from "@/components/module-panels";

/** Legacy admin-panel tab: Technical Writing (per-user, owner-scoped /me APIs). */
export default function Page() {
  return (
    <div className="space-y-8">
      <PageHeading eyebrow="Admin Panel" title="Technical Writing" description="Engineering notes & writing for your public page." />
      <WritingPanel />
    </div>
  );
}
