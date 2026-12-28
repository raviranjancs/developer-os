"use client";

import { useEffect, useState } from "react";
import { formatCategory } from "@/lib/category";
import Link from "next/link";
import { Printer } from "lucide-react";
import { Alert, Spinner } from "@/components/ui";
import { SubTabs } from "@/components/sub-tabs";
import {
  educationApi,
  experiencesApi,
  meApi,
  projectsApi,
  skillsApi,
  type Entity,
  type Profile,
} from "@/lib/api";

/**
 * Resume Builder (inside Workspace) — builds a printable resume from the owner's real
 * Showcase data (profile, experience, education, skills, projects via
 * the existing /me APIs). Section toggles are client state; nothing is
 * saved or invented. Print uses the browser print dialog (Save as PDF)
 * with a print stylesheet that isolates the resume sheet.
 */

type ResumeTab = "builder" | "print";

interface ResumeData {
  profile: Profile | null;
  experiences: Entity[];
  education: Entity[];
  skills: Entity[];
  projects: Entity[];
}

interface SectionToggles {
  summary: boolean;
  experience: boolean;
  education: boolean;
  skills: boolean;
  projects: boolean;
}

function str(item: Entity, key: string): string {
  const value = item[key];
  return typeof value === "string" ? value.trim() : typeof value === "number" ? String(value) : "";
}

function monthYear(value: string): string {
  const match = /^(\d{4})-(\d{2})/.exec(value);
  if (!match) return value;
  const months = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
  return `${months[Number(match[2]) - 1] ?? ""} ${match[1]}`.trim();
}

function dateRange(item: Entity): string {
  const start = monthYear(str(item, "startDate"));
  const end = item.current === true ? "Present" : monthYear(str(item, "endDate"));
  return [start, end].filter(Boolean).join(" — ");
}

export function ResumeBuilder() {
  const [tab, setTab] = useState<ResumeTab>("builder");
  const [data, setData] = useState<ResumeData | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [sections, setSections] = useState<SectionToggles>({
    summary: true,
    experience: true,
    education: true,
    skills: true,
    projects: true,
  });

  useEffect(() => {
    let live = true;
    Promise.allSettled([
      meApi.getProfile(),
      experiencesApi.list(),
      educationApi.list(),
      skillsApi.list(),
      projectsApi.list(),
    ]).then(([profile, experiences, education, skills, projects]) => {
      if (!live) return;
      const list = (r: PromiseSettledResult<Entity[]>) =>
        r.status === "fulfilled" && Array.isArray(r.value) ? r.value : [];
      setData({
        profile: profile.status === "fulfilled" ? profile.value : null,
        experiences: list(experiences),
        education: list(education),
        skills: list(skills),
        projects: list(projects as PromiseSettledResult<Entity[]>),
      });
      if (profile.status === "rejected") {
        setError("Could not load your profile. Is the backend running?");
      }
    });
    return () => {
      live = false;
    };
  }, []);

  const toggle = (key: keyof SectionToggles) =>
    setSections((s) => ({ ...s, [key]: !s[key] }));

  const counts: Record<keyof SectionToggles, number> = {
    summary: data?.profile?.bio ? 1 : 0,
    experience: data?.experiences.length ?? 0,
    education: data?.education.length ?? 0,
    skills: data?.skills.length ?? 0,
    projects: data?.projects.length ?? 0,
  };

  return (
    <div className="space-y-8">
      <SubTabs
        label="Resume Studio views"
        active={tab}
        onChange={setTab}
        tabs={[
          { id: "builder", label: "Builder" },
          { id: "print", label: "Print / Download" },
        ]}
      />

      {error && <Alert kind="error">{error}</Alert>}
      {!data ? (
        <Spinner label="Loading your Showcase data…" />
      ) : tab === "builder" ? (
        <div className="grid items-start gap-6 xl:grid-cols-[280px_minmax(0,1fr)]">
          <section aria-label="Resume sections" className="card p-5">
            <h2 className="font-heading text-base font-semibold">Sections</h2>
            <p className="mt-1 text-sm text-muted">
              Counts come from your saved Showcase entries. Empty sections are
              omitted from the sheet.
            </p>
            <ul className="mt-4 space-y-2.5">
              {(
                [
                  ["summary", "Summary"],
                  ["experience", "Experience"],
                  ["education", "Education"],
                  ["skills", "Skills"],
                  ["projects", "Projects"],
                ] as [keyof SectionToggles, string][]
              ).map(([key, label]) => (
                <li key={key}>
                  <label
                    htmlFor={`resume-section-${key}`}
                    className="flex cursor-pointer items-center gap-2.5 text-sm font-medium"
                  >
                    <input
                      id={`resume-section-${key}`}
                      type="checkbox"
                      checked={sections[key]}
                      onChange={() => toggle(key)}
                      className="h-4 w-4 accent-[rgb(var(--accent))]"
                    />
                    <span className="flex-1">{label}</span>
                    <span className="font-mono text-xs text-faint">{counts[key]}</span>
                  </label>
                </li>
              ))}
            </ul>
            <div className="mt-5 space-y-2 border-t border-line pt-4 text-sm">
              <Link href="/dashboard/showcase" className="block font-medium text-accent hover:underline">
                Edit profile & projects
              </Link>
              <Link href="/dashboard/experience" className="block font-medium text-accent hover:underline">
                Edit experience
              </Link>
              <Link href="/dashboard/skills" className="block font-medium text-accent hover:underline">
                Edit skills
              </Link>
            </div>
          </section>
          <ResumeSheet data={data} sections={sections} />
        </div>
      ) : (
        <div className="space-y-6">
          <div className="card flex flex-wrap items-center gap-4 p-5">
            <div className="min-w-0 flex-1">
              <h2 className="font-heading text-base font-semibold">Print / Download</h2>
              <p className="mt-1 text-sm leading-relaxed text-muted">
                Opens your browser print dialog with only the resume sheet on the
                page — choose “Save as PDF” there to download. Section choices from
                the Builder tab apply here.
              </p>
            </div>
            <button type="button" className="btn-primary px-4 py-2" onClick={() => window.print()}>
              <Printer size={16} aria-hidden /> Print resume
            </button>
          </div>
          <ResumeSheet data={data} sections={sections} />
        </div>
      )}
    </div>
  );
}

function ResumeSheet({ data, sections }: { data: ResumeData; sections: SectionToggles }) {
  const { profile } = data;
  const name = profile?.fullName?.trim() || profile?.username || "Your name";
  const contact = [
    profile?.location,
    profile?.emailPublic ? profile?.email : null,
    profile?.username ? `/u/${profile.username}` : null,
  ].filter(Boolean);

  const skillGroups = new Map<string, string[]>();
  for (const skill of data.skills) {
    const category = str(skill, "category") || "Skills";
    const skillName = str(skill, "name");
    if (skillName) skillGroups.set(category, [...(skillGroups.get(category) ?? []), skillName]);
  }

  const heading = "mt-7 border-b border-neutral-300 pb-1 font-sans text-[11px] font-bold uppercase tracking-[0.18em] text-neutral-500";

  return (
    <article
      aria-label="Resume preview"
      className="resume-sheet rounded-xl border border-line bg-white p-8 text-neutral-900 shadow-card sm:p-10"
    >
      <header>
        <h2 className="font-serif text-4xl leading-tight tracking-tight">{name}</h2>
        {profile?.headline && (
          <p className="mt-1.5 text-base font-medium text-neutral-600">{profile.headline}</p>
        )}
        {contact.length > 0 && (
          <p className="mt-2 font-mono text-xs text-neutral-500">{contact.join(" · ")}</p>
        )}
      </header>

      {sections.summary && profile?.bio && (
        <section aria-label="Summary">
          <h3 className={heading}>Summary</h3>
          <p className="mt-3 whitespace-pre-line text-sm leading-relaxed text-neutral-700">
            {profile.bio}
          </p>
        </section>
      )}

      {sections.experience && data.experiences.length > 0 && (
        <section aria-label="Experience">
          <h3 className={heading}>Experience</h3>
          <div className="mt-3 space-y-4">
            {data.experiences.map((job, i) => (
              <div key={String(job.id ?? i)}>
                <div className="flex flex-wrap items-baseline justify-between gap-2">
                  <p className="text-sm font-bold">
                    {[str(job, "role"), str(job, "company")].filter(Boolean).join(" · ")}
                  </p>
                  <p className="font-mono text-xs text-neutral-500">{dateRange(job)}</p>
                </div>
                {str(job, "description") && (
                  <p className="mt-1 whitespace-pre-line text-sm leading-relaxed text-neutral-700">
                    {str(job, "description")}
                  </p>
                )}
                {str(job, "technologies") && (
                  <p className="mt-1 text-sm text-neutral-600">
                    <span className="font-semibold">Technologies:</span> {str(job, "technologies")}
                  </p>
                )}
              </div>
            ))}
          </div>
        </section>
      )}

      {sections.education && data.education.length > 0 && (
        <section aria-label="Education">
          <h3 className={heading}>Education</h3>
          <div className="mt-3 space-y-3">
            {data.education.map((edu, i) => (
              <div key={String(edu.id ?? i)} className="flex flex-wrap items-baseline justify-between gap-2">
                <p className="text-sm">
                  <span className="font-bold">{str(edu, "institution")}</span>
                  {[str(edu, "degree"), str(edu, "field")].filter(Boolean).length > 0 &&
                    ` — ${[str(edu, "degree"), str(edu, "field")].filter(Boolean).join(", ")}`}
                </p>
                <p className="font-mono text-xs text-neutral-500">{dateRange(edu)}</p>
              </div>
            ))}
          </div>
        </section>
      )}

      {sections.skills && skillGroups.size > 0 && (
        <section aria-label="Skills">
          <h3 className={heading}>Skills</h3>
          <div className="mt-3 space-y-1.5">
            {[...skillGroups.entries()].map(([category, names]) => (
              <p key={category} className="text-sm text-neutral-700">
                <span className="font-semibold">{category}:</span> {names.join(", ")}
              </p>
            ))}
          </div>
        </section>
      )}

      {sections.projects && data.projects.length > 0 && (
        <section aria-label="Projects">
          <h3 className={heading}>Projects</h3>
          <div className="mt-3 space-y-4">
            {data.projects.map((project, i) => (
              <div key={String(project.id ?? i)}>
                <p className="text-sm font-bold">
                  {str(project, "title")}
                  {str(project, "category") && (
                    <span className="ml-2 font-mono text-[11px] font-normal uppercase tracking-wider text-neutral-500">
                      {formatCategory(str(project, "category"))}
                    </span>
                  )}
                </p>
                {(str(project, "shortSummary") || str(project, "fullDescription")) && (
                  <p className="mt-1 whitespace-pre-line text-sm leading-relaxed text-neutral-700">
                    {str(project, "shortSummary") || str(project, "fullDescription")}
                  </p>
                )}
                {(str(project, "liveDemoUrl") || str(project, "githubRepoUrl")) && (
                  <p className="mt-1 break-all font-mono text-xs text-neutral-500">
                    {[str(project, "liveDemoUrl"), str(project, "githubRepoUrl")]
                      .filter(Boolean)
                      .join(" · ")}
                  </p>
                )}
              </div>
            ))}
          </div>
        </section>
      )}

      {!profile?.bio &&
        data.experiences.length + data.education.length + data.skills.length + data.projects.length === 0 && (
          <p className="mt-8 rounded-lg border border-dashed border-neutral-300 px-5 py-6 text-center text-sm text-neutral-500">
            Your resume is empty because your Showcase is. Add your profile,
            experience, skills, and projects first — they will appear here
            automatically.
          </p>
        )}
    </article>
  );
}
