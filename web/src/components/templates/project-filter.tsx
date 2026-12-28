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
      <div className="rounded-[10px] border border-[#232938] bg-[#141421] p-8 text-center">
        <p className="font-heading text-base font-semibold text-slate-200">No Projects Published Yet</p>
        <p className="mt-1 text-sm text-slate-400">Check back soon — new work will appear here.</p>
      </div>
    );
  } else if (visible.length === 0) {
    body = (
      <div className="rounded-[10px] border border-[#232938] bg-[#141421] p-8 text-center text-sm text-slate-400">
        No projects in this category yet.
      </div>
    );
  } else {
    body = (
      <div className="grid gap-4 sm:grid-cols-2">
        {visible.map((project) => (
          <div
            key={`${project.title}-${project.displayOrder}`}
            className="flex flex-col rounded-[10px] border border-[#232938] bg-[#141421] p-5"
          >
            <div className="flex items-center gap-2">
              {project.category && (
                <span className="font-mono text-[10px] uppercase tracking-[0.18em] text-indigo-400">
                  {project.category}
                </span>
              )}
              {project.featured && (
                <span className="font-mono text-[10px] uppercase tracking-wider text-amber-400">Featured</span>
              )}
            </div>
            <h3 className="mt-2 font-heading text-lg font-semibold text-slate-50">{project.title}</h3>
            {(project.shortSummary || project.fullDescription) && (
              <p className="mt-2 flex-1 whitespace-pre-line text-sm leading-relaxed text-slate-400">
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
                ? "border-indigo-500/50 bg-indigo-500/15 text-indigo-300"
                : "border-[#232938] bg-[#141421] text-slate-400 hover:text-slate-100"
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
