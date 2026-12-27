"use client";
import Link from "next/link";
import { BookOpen } from "lucide-react";
import { DraftGate, EmptyModule, ModuleShell, StatGrid, useDraft } from "@/components/module-page";

export default function ResearchPage() {
  const { data, error } = useDraft();
  return (
    <ModuleShell
      icon={BookOpen}
      eyebrow="Module · Research"
      title="Research"
      description="Papers, investigations and deep-dives under your name. The research editor arrives in a later phase; your verified achievements and certifications — the evidence base — are shown here now."
      status="Coming soon — evidence shown from your Showcase"
    >
      <DraftGate data={data} error={error}>
        {(d) => (
          <>
            <StatGrid stats={[
              ["Achievements", d.achievements.length],
              ["Certifications", d.certifications.length],
              ["Education entries", d.education.length],
              ["Roles", d.experiences.length],
            ]} />
            {d.achievements.length + d.certifications.length === 0 ? (
              <EmptyModule title="No research evidence yet" text="Add achievements or certifications in your dashboard and they will anchor this tab until the research editor ships." href="/dashboard/achievements" cta="Add achievements" />
            ) : (
              <div className="card p-5">
                <h2 className="font-heading text-lg font-semibold">Verified record</h2>
                <ul className="mt-3 divide-y divide-line">
                  {d.achievements.map((a) => (
                    <li key={`a-${a.title}`} className="flex flex-wrap justify-between gap-2 py-3 text-sm">
                      <span className="font-sans font-medium">{a.title}</span>
                      <span className="font-mono text-[11px] uppercase tracking-wider text-faint">{a.organization ?? "Achievement"}</span>
                    </li>
                  ))}
                  {d.certifications.map((c) => (
                    <li key={`c-${c.title}`} className="flex flex-wrap justify-between gap-2 py-3 text-sm">
                      <span className="font-sans font-medium">{c.title}</span>
                      <span className="font-mono text-[11px] uppercase tracking-wider text-faint">{c.issuer ?? "Certification"}</span>
                    </li>
                  ))}
                </ul>
                <Link href="/dashboard/achievements" className="btn-ghost mt-4">Manage achievements</Link>
              </div>
            )}
          </>
        )}
      </DraftGate>
    </ModuleShell>
  );
}
