"use client";

import { useEffect, useState } from "react";
import { SubTabs } from "@/components/sub-tabs";
import {
  DsaSection,
  IntegrationsSection,
  LabSection,
  ResearchSection,
  StoriesSection,
  type DsaView,
  type LabView,
  type ResearchView,
  type StoriesView,
} from "@/components/module-crud";
import { WritingStudio } from "@/components/writing-studio";
import { labApi, type IntegrationProvider, type LabExperiment } from "@/lib/api";

/**
 * Phase 12: the legacy admin-panel module views as standalone dashboard
 * tabs (Technical Writing, Engineering Lab, Research Papers, DSA Notes
 * Repo, Contribution Stories, Integration Hub). Each panel keeps the
 * sub-tab views the module already had; data comes from the existing
 * owner-scoped /me module APIs via module-crud.
 */

export function WritingPanel() {
  // Phase 8A: the Writing Studio editor (list, markdown preview,
  // tags, draft/publish) replaces the generic CRUD form.
  return <WritingStudio />;
}

export function LabPanel() {
  const [view, setView] = useState<LabView>("experiments");
  const [items, setItems] = useState<LabExperiment[] | null>(null);
  useEffect(() => { labApi.list().then(setItems).catch(() => setItems([])); }, [view]);
  const counts = { ACTIVE: 0, COMPLETED: 0, SHELVED: 0 } as Record<string, number>;
  (items ?? []).forEach((i) => { const k = String(i.status ?? "ACTIVE"); counts[k] = (counts[k] ?? 0) + 1; });
  const avg = items && items.length ? Math.round(items.reduce((a, i) => a + (i.progress ?? 0), 0) / items.length) : null;
  return (
    <div className="space-y-6">
      {items !== null && (
        <dl className="grid grid-cols-2 gap-3 sm:grid-cols-4" aria-label="Lab summary">
          {[["Experiments", String(items.length)], ["Active", String(counts.ACTIVE ?? 0)], ["Completed", String(counts.COMPLETED ?? 0)], ["Average progress", avg === null ? "—" : `${avg}%`]].map(([k, v]) => (
            <div key={k} className="card p-4"><dt className="text-[11px] uppercase tracking-wider text-faint">{k}</dt><dd className="mt-1 font-heading text-xl font-semibold">{v}</dd></div>
          ))}
        </dl>
      )}
      <SubTabs
        label="Lab views"
        active={view}
        onChange={setView}
        tabs={[
          { id: "experiments", label: "Experiments" },
          { id: "backlog", label: "Ideas / Backlog" },
        ]}
      />
      <LabSection view={view} />
    </div>
  );
}

export function ResearchPanel() {
  const [view, setView] = useState<ResearchView>("papers");
  return (
    <div className="space-y-6">
      <SubTabs
        label="Research views"
        active={view}
        onChange={setView}
        tabs={[
          { id: "papers", label: "Papers" },
          { id: "in-progress", label: "In Progress" },
          { id: "published", label: "Published" },
        ]}
      />
      <ResearchSection view={view} />
    </div>
  );
}

export function DsaPanel() {
  const [view, setView] = useState<DsaView>("notes");
  return (
    <div className="space-y-6">
      <SubTabs
        label="DSA views"
        active={view}
        onChange={setView}
        tabs={[
          { id: "notes", label: "Notes" },
          { id: "problems", label: "Problems" },
          { id: "progress", label: "Progress" },
        ]}
      />
      <DsaSection view={view} />
    </div>
  );
}

export function StoriesPanel() {
  const [view, setView] = useState<StoriesView>("all");
  return (
    <div className="space-y-6">
      <SubTabs
        label="Stories views"
        active={view}
        onChange={setView}
        tabs={[
          { id: "all", label: "All stories" },
          { id: "by-repository", label: "By repository" },
        ]}
      />
      <StoriesSection view={view} />
    </div>
  );
}

export function IntegrationsPanel({
  initialProvider = "GITHUB",
}: {
  initialProvider?: IntegrationProvider;
}) {
  const [provider, setProvider] = useState<IntegrationProvider>(initialProvider);
  useEffect(() => setProvider(initialProvider), [initialProvider]);
  return (
    <div className="space-y-6">
      <SubTabs
        label="Integration providers"
        active={provider}
        onChange={setProvider}
        tabs={[
          { id: "GITHUB", label: "GitHub" },
          { id: "LEETCODE", label: "LeetCode" },
          { id: "GFG", label: "GeeksforGeeks" },
        ]}
      />
      <IntegrationsSection key={provider} provider={provider} />
    </div>
  );
}
