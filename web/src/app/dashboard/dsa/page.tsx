import { PageHeading } from "@/components/ui";
import { DsaPanel } from "@/components/module-panels";

/** Legacy admin-panel tab: DSA Notes Repo (per-user, owner-scoped /me APIs). */
export default function Page() {
  return (
    <div className="space-y-8">
      <PageHeading eyebrow="Admin Panel" title="DSA Notes Repo" description="Coding journey, problem notes & progress." />
      <DsaPanel />
    </div>
  );
}
