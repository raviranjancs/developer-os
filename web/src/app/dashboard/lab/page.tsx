"use client";
import Link from "next/link";
import { FlaskConical } from "lucide-react";
import { DraftGate, EmptyModule, ModuleShell, StatGrid, useDraft } from "@/components/module-page";

export default function LabPage() {
  const { data, error } = useDraft();
  return (
    <ModuleShell
      icon={FlaskConical}
      eyebrow="Module · Lab"
      title="Lab"
      description="Experiments and prototypes — the builds that are not finished products yet. Lab entries get their own editor later; for now your Showcase projects are listed here as the seed of your lab."
      status="Coming soon — seeded from your projects"
    >
      <DraftGate data={data} error={error}>
        {(d) => (
          <>
            <StatGrid stats={[
              ["Projects", d.projects.length],
              ["Featured", d.projects.filter((p) => p.featured).length],
              ["Skills", d.skills.length],
              ["With live demo", d.projects.filter((p) => p.liveDemoUrl).length],
            ]} />
            {d.projects.length === 0 ? (
              <EmptyModule title="Your lab is empty" text="Add a project in Showcase and it will appear here as your first experiment." href="/dashboard/showcase" cta="Add a project" />
            ) : (
              <div className="card p-5">
                <h2 className="font-heading text-lg font-semibold">Current builds</h2>
                <ul className="mt-3 divide-y divide-line">
                  {d.projects.map((p) => (
                    <li key={`${p.title}-${p.displayOrder}`} className="flex flex-wrap items-baseline justify-between gap-2 py-3">
                      <span className="font-sans text-sm font-medium">{p.title}</span>
                      <span className="font-mono text-[11px] uppercase tracking-wider text-faint">{p.category ?? "Project"}{p.featured ? " · Featured" : ""}</span>
                    </li>
                  ))}
                </ul>
                <Link href="/dashboard/showcase" className="btn-ghost mt-4">Manage projects</Link>
              </div>
            )}
          </>
        )}
      </DraftGate>
    </ModuleShell>
  );
}
