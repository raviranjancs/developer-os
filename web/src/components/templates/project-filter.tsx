"use client";

import { useState, type ReactNode } from "react";
import type { PublicProject } from "@/lib/api";
import { ProjectLinks } from "./shared";

/**
 * Phase 18: Featured Projects category filter tabs (legacy oneaios:
 * All / AI / ML / Backend / Full-Stack). Filters by the project's real
 * category text; empty states are visitor-appropriate.
 */
const TABS = ["All", "AI / ML", "Backend", "Full-Stack"] as const;
type Tab = (typeof TABS)[number];

export function formatCategory(category: string): string {
  const key = category.trim().toLowerCase().replace(/[_\s]+/g, "-");
  if (key === "full-stack" || key === "fullstack") return "Full-Stack";
  if (key === "ai-ml" || key === "ai/ml" || key === "ml" || key === "ai") return "AI / ML";
  return category.trim().replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase());
}

function matches(project: PublicProject, tab: Tab): boolean {
  if (tab === "All") return true;
  const category = (project.category ?? "").toLowerCase().replace(/[_-]+/g, " ");
  if (tab === "AI / ML") return /\b(ai|ml|machine learning|llm)\b/.test(category);
  if (tab === "Backend") return category.includes("backend") || category.includes("back end") || category.includes("api");
  return category.includes("full stack") || category.includes("fullstack");
}

export function ProjectFilter({ projects }: { projects: PublicProject[] }) {
  const [tab, setTab] = useState<Tab>("All");
  const visible = projects.filter((project) => matches(project, tab));

  let body: ReactNode;
  if (projects.length === 0) {
    body = (
      <div className="rounded-[10px] border border-line bg-surface p-8 text-center">
        <p className="font-heading text-base font-semibold text-ink">No Projects Published Yet</p>
        <p className="mt-1 text-sm text-muted">Check back soon — new work will appear here.</p>
      </div>
    );
  } else if (visible.length === 0) {
    body = (
      <div className="rounded-[10px] border border-line bg-surface p-8 text-center text-sm text-muted">
        No projects in this category yet.
      </div>
    );
  } else {
    body = (
      <div key={tab} className="grid animate-fade-up gap-4 sm:grid-cols-2">
        {visible.map((project) => (
          <div
            key={`${project.title}-${project.displayOrder}`}
            className="group flex flex-col rounded-2xl border border-line bg-surface p-5 shadow-card transition duration-200 hover:-translate-y-1 hover:border-accent/40 hover:shadow-raised"
          >
            <div className="flex items-center gap-2">
              {project.category && (
                <span className="font-mono text-[11px] font-semibold tracking-wide text-accent">
                  {formatCategory(project.category)}
                </span>
              )}
              {project.featured && (
                <span className="font-mono text-[10px] uppercase tracking-wider text-amber-500 dark:text-amber-400">Featured</span>
              )}
            </div>
            <h3 className="mt-2 font-heading text-lg font-semibold text-ink">{project.title}</h3>
            {(project.shortSummary || project.fullDescription) && (
              <p className="mt-2 flex-1 whitespace-pre-line text-sm leading-relaxed text-muted">
                {project.shortSummary ?? project.fullDescription}
              </p>
            )}
            <div className="mt-4 flex gap-4">
              <ProjectLinks project={project} />
            </div>
          </div>
        ))}
      </div>
    );
  }

  return (
    <div>
      <div className="mb-5 flex flex-wrap gap-1.5" role="tablist" aria-label="Filter projects by category">
        {TABS.map((item) => (
          <button
            key={item}
            type="button"
            role="tab"
            aria-selected={tab === item}
            onClick={() => setTab(item)}
            className={`rounded-full border px-3.5 py-1.5 text-xs font-semibold transition ${
              tab === item
                ? "border-accent/50 bg-accent/15 text-accent"
                : "border-line bg-surface text-muted hover:text-ink"
            }`}
          >
            {item}
          </button>
        ))}
      </div>
      {body}
    </div>
  );
}
