"use client";

import { useEffect, useState } from "react";
import { SubTabs } from "@/components/sub-tabs";
import {
  DsaSection,
  IntegrationsSection,
  LabSection,
  ResearchSection,
  StoriesSection,
  WritingSection,
  type DsaView,
  type LabView,
  type ResearchView,
  type StoriesView,
  type WritingView,
} from "@/components/module-crud";
import type { IntegrationProvider } from "@/lib/api";

/**
 * Phase 12: the legacy admin-panel module views as standalone dashboard
 * tabs (Technical Writing, Engineering Lab, Research Papers, DSA Notes
 * Repo, Contribution Stories, Integration Hub). Each panel keeps the
 * sub-tab views the module already had; data comes from the existing
 * owner-scoped /me module APIs via module-crud.
 */

export function WritingPanel() {
  const [view, setView] = useState<WritingView>("articles");
  return (
    <div className="space-y-6">
      <SubTabs
        label="Writing views"
        active={view}
        onChange={setView}
        tabs={[
          { id: "articles", label: "Articles" },
          { id: "drafts", label: "Drafts" },
          { id: "published", label: "Published" },
        ]}
      />
      <WritingSection view={view} />
    </div>
  );
}

export function LabPanel() {
  const [view, setView] = useState<LabView>("experiments");
  return (
    <div className="space-y-6">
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
