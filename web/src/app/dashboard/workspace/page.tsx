"use client";

import { Suspense, useEffect, useState } from "react";
import { useSearchParams } from "next/navigation";
import {
  BookOpen,
  Code2,
  FlaskConical,
  GitPullRequest,
  LayoutDashboard,
  PenLine,
  Plug,
  RefreshCw,
  ScrollText,
  Server,
  type LucideIcon,
} from "lucide-react";
import { PageHeading } from "@/components/ui";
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
import {
  OverviewPanel,
  PlatformPanel,
  useWorkspaceServices,
  type PlatformTab,
} from "@/components/workspace-panels";
import { ResumeBuilder } from "@/components/resume-builder";
import type { IntegrationProvider } from "@/lib/api";

/**
 * Workspace — the single Phase 10 sidebar tab. Render-style panel:
 * service overview on top-level, every module inside as a section
 * (client state, deep-linkable via ?section=). Old module routes
 * (writing/lab/research/dsa/stories/integrations/platform/
 * resume-studio/activity) redirect here.
 */

type SectionId =
  | "overview"
  | "writing"
  | "lab"
  | "research"
  | "dsa"
  | "stories"
  | "integrations"
  | "resume"
  | "platform";

const SECTIONS: { id: SectionId; label: string; icon: LucideIcon }[] = [
  { id: "overview", label: "Overview", icon: LayoutDashboard },
  { id: "writing", label: "Writing", icon: PenLine },
  { id: "lab", label: "Engineering Lab", icon: FlaskConical },
  { id: "research", label: "Research", icon: BookOpen },
  { id: "dsa", label: "DSA", icon: Code2 },
  { id: "stories", label: "Contribution Stories", icon: GitPullRequest },
  { id: "integrations", label: "Integrations", icon: Plug },
  { id: "resume", label: "Resume Builder", icon: ScrollText },
  { id: "platform", label: "Platform / Deploy", icon: Server },
];

function sectionFromUrl(): SectionId {
  const params = new URLSearchParams(window.location.search);
  const candidate = params.get("section") ?? window.location.hash.replace(/^#/, "");
  return SECTIONS.some((s) => s.id === candidate) ? (candidate as SectionId) : "overview";
}

export default function WorkspacePage() {
  return (
    <Suspense fallback={null}>
      <WorkspaceInner />
    </Suspense>
  );
}

function WorkspaceInner() {
  const searchParams = useSearchParams();
  const [section, setSection] = useState<SectionId>("overview");
  const [platformTab, setPlatformTab] = useState<PlatformTab>("analytics");
  const services = useWorkspaceServices();

  // Sync with ?section= so Admin Panel / Extra Tools menubar links
  // switch sections even when already on the Workspace page.
  useEffect(() => {
    setSection(sectionFromUrl());
  }, [searchParams]);

  function selectSection(next: SectionId) {
    setSection(next);
    const url = new URL(window.location.href);
    if (next === "overview") url.searchParams.delete("section");
    else url.searchParams.set("section", next);
    url.hash = "";
    window.history.replaceState(null, "", url.toString());
  }

  function openPlatform(tab: PlatformTab) {
    setPlatformTab(tab);
    selectSection("platform");
  }

  return (
    <div className="space-y-8">
      <PageHeading
        eyebrow="Workspace"
        title="Workspace"
        description="Every module in one panel — services, Writing, Lab, Research, DSA, Stories, Integrations, Resume Builder, and Platform. All data is real and fetched live."
        action={
          <button
            type="button"
            className="btn-ghost px-4 py-2"
            onClick={() => void services.onRefresh()}
            disabled={services.refreshing || !services.data}
          >
            <RefreshCw size={16} aria-hidden className={services.refreshing ? "animate-spin" : ""} />
            {services.refreshing ? "Checking…" : "Re-check services"}
          </button>
        }
      />

      <div className="grid items-start gap-6 lg:grid-cols-[216px_minmax(0,1fr)]">
        <nav aria-label="Workspace sections" className="lg:sticky lg:top-24">
          <p className="mb-2 hidden px-3 font-mono text-[10px] font-semibold uppercase tracking-wider text-slate-500 lg:block">
            Workspace
          </p>
          <ul className="flex gap-1 overflow-x-auto pb-1 lg:flex-col lg:overflow-visible lg:pb-0">
            {SECTIONS.map((item) => (
              <li key={item.id} className="shrink-0 lg:shrink">
                <button
                  type="button"
                  onClick={() => selectSection(item.id)}
                  aria-current={section === item.id ? "page" : undefined}
                  className={`flex w-full items-center gap-2.5 whitespace-nowrap rounded-md border px-3 py-2 text-[13px] font-medium transition-colors ${
                    section === item.id
                      ? "border-sky-500/30 bg-sky-500/10 text-sky-400"
                      : "border-transparent text-slate-400 hover:bg-[#141822] hover:text-slate-200"
                  }`}
                >
                  <item.icon size={18} aria-hidden />
                  {item.label}
                </button>
              </li>
            ))}
          </ul>
        </nav>

        <div className="min-w-0">
          {section === "overview" && (
            <OverviewPanel services={services} onOpenPlatform={openPlatform} />
          )}
          {section === "writing" && <WritingPanel />}
          {section === "lab" && <LabPanel />}
          {section === "research" && <ResearchPanel />}
          {section === "dsa" && <DsaPanel />}
          {section === "stories" && <StoriesPanel />}
          {section === "integrations" && <IntegrationsPanel />}
          {section === "resume" && <ResumeBuilder />}
          {section === "platform" && (
            <PlatformPanel services={services} tab={platformTab} onTabChange={setPlatformTab} />
          )}
        </div>
      </div>
    </div>
  );
}

/* ------------------------------------------- module panels (sub-tabs) */

function WritingPanel() {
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

function LabPanel() {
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

function ResearchPanel() {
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

function DsaPanel() {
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

function StoriesPanel() {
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

function IntegrationsPanel() {
  const [provider, setProvider] = useState<IntegrationProvider>("GITHUB");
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
