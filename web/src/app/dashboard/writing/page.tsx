"use client";
import { PenLine } from "lucide-react";
import { DraftGate, EmptyModule, ModuleShell, StatGrid, useDraft } from "@/components/module-page";

export default function WritingPage() {
  const { data, error } = useDraft();
  return (
    <ModuleShell
      icon={PenLine}
      eyebrow="Module · Writing"
      title="Writing"
      description="Articles and engineering notes published under your username, next to your Showcase. The editor is not built yet — this tab is its home, and your current profile copy is counted below."
      status="Coming soon — editor in a later phase"
    >
      <DraftGate data={data} error={error}>
        {(d) => (
          <>
            <StatGrid stats={[
              ["Articles", 0],
              ["Profile bio words", d.profile.bio ? d.profile.bio.trim().split(/\s+/).length : 0],
              ["Projects to write about", d.projects.length],
              ["Achievements", d.achievements.length],
            ]} />
            <EmptyModule
              title="No articles yet"
              text="When Writing ships, drafts you write here will publish at /u/your-username alongside your Showcase. Meanwhile, your bio and project descriptions already tell your story on the public page."
              href="/dashboard/showcase"
              cta="Edit Showcase copy"
            />
          </>
        )}
      </DraftGate>
    </ModuleShell>
  );
}
