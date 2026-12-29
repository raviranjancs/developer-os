import { safeHttpUrl } from "@/lib/safe-url";
import type { PublicPortfolio, ResumeSectionKey, ResumeTemplate } from "@/lib/api";
import { DEFAULT_RESUME_ORDER } from "@/lib/resume-preferences";
import { formatCategory } from "@/lib/category";
import { SITE_URL } from "@/lib/public-portfolio";

/**
 * Phase 17 — auto-generated resume sheet, like legacy raviranjan-os
 * (frontend/public/main_app.js renderInteractiveResumeSheet): header,
 * executive summary, technical skills, experience, featured projects,
 * education, achievements & certifications — all pulled live from the
 * owner's own modules. Shared by the dashboard Resume tab (draft
 * preview payload) and the public /u/{username}/resume page (published
 * snapshot only) so the two can never drift.
 *
 * Legacy fallbacks that invented data (hardcoded "Core Stack", generic
 * experience line) are NOT reproduced: empty sections are omitted and a
 * fully empty resume says so honestly.
 */

export type { ResumeSectionKey, ResumeTemplate };
export { DEFAULT_RESUME_ORDER };

export const RESUME_SECTIONS: { key: ResumeSectionKey; label: string }[] = [
  { key: "summary", label: "Executive Summary" },
  { key: "skills", label: "Technical Skills" },
  { key: "experience", label: "Work Experience & Engineering Roles" },
  { key: "projects", label: "Featured Production Projects" },
  { key: "education", label: "Education" },
  { key: "credentials", label: "Achievements & Certifications" },
];

/** Phase 8A template picker metadata (dashboard Resume tab). */
export const RESUME_TEMPLATES: {
  key: ResumeTemplate;
  label: string;
  description: string;
}[] = [
  { key: "classic", label: "Classic", description: "Clean teal headings, the original look" },
  { key: "modern", label: "Modern", description: "Tinted headings and skill chips" },
  { key: "minimal", label: "Minimal", description: "Black-and-white, ATS-safe" },
];

/** Per-section item counts from real data (dashboard toggles / empty state). */
export function resumeSectionCounts(
  data: PublicPortfolio,
): Record<ResumeSectionKey, number> {
  const summary =
    data.resume?.summary?.trim() || data.profile.bio?.trim() ? 1 : 0;
  return {
    summary,
    skills: data.skills.length,
    experience: data.experiences.length,
    projects: data.projects.length,
    education: data.education.length,
    credentials: data.achievements.length + data.certifications.length,
  };
}

const MONTHS = [
  "Jan", "Feb", "Mar", "Apr", "May", "Jun",
  "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
];

function monthYear(date: string | null | undefined): string | null {
  if (!date) return null;
  const match = /^(\d{4})-(\d{2})/.exec(date);
  if (!match) return date;
  return `${MONTHS[Number(match[2]) - 1] ?? ""} ${match[1]}`.trim();
}

function dateRange(
  start: string | null | undefined,
  end: string | null | undefined,
  current?: boolean,
): string | null {
  const from = monthYear(start);
  const to = current ? "Present" : monthYear(end);
  if (from && to) return `${from} — ${to}`;
  return from ?? to;
}

const safeUrl = safeHttpUrl;

function byDisplayOrder<T extends { displayOrder: number }>(items: T[]): T[] {
  return [...items].sort((a, b) => a.displayOrder - b.displayOrder);
}

/**
 * Phase 8A templates. Classic is the original Phase 17 look (default,
 * back-compatible); Modern tints headings and chips skills; Minimal is
 * black-and-white ATS-safe. All single-column so section order/hide
 * semantics and print pagination stay identical across templates.
 */
interface TemplateStyles {
  heading: string;
  accent: string;
  link: string;
  badge: string;
  header: string;
  name: string;
  headline: string;
  contact: string;
  socials: string;
  sectionsGap: string;
  body: string;
}

const TEMPLATE_STYLES: Record<ResumeTemplate, TemplateStyles> = {
  classic: {
    heading:
      "border-b border-neutral-300 pb-1 text-[11px] font-bold uppercase tracking-[0.18em] text-[#007A74]",
    accent: "text-[#007A74]",
    link: "text-[#007A74] hover:underline",
    badge:
      "ml-2 rounded bg-blue-50 px-1.5 py-0.5 text-[11px] font-semibold text-[#007A74]",
    header:
      "flex flex-col gap-3 border-b border-neutral-300 pb-4 sm:flex-row sm:items-start sm:justify-between",
    name: "text-3xl font-bold tracking-tight",
    headline: "mt-1 text-sm font-semibold text-[#007A74]",
    contact: "shrink-0 space-y-0.5 text-sm text-neutral-600 sm:text-right",
    socials: "flex flex-wrap gap-x-2 pt-0.5 font-semibold text-[#007A74] sm:justify-end",
    sectionsGap: "mt-6 space-y-6",
    body: "text-sm",
  },
  modern: {
    heading:
      "border-l-4 border-[#007A74] bg-[#E6F4F2] px-2 py-1 text-[11px] font-bold uppercase tracking-[0.18em] text-[#007A74]",
    accent: "text-[#007A74]",
    link: "text-[#007A74] hover:underline",
    badge:
      "ml-2 rounded-full bg-[#E6F4F2] px-2 py-0.5 text-[11px] font-semibold text-[#007A74]",
    header: "border-b-2 border-[#007A74] pb-4",
    name: "text-4xl font-bold tracking-tight",
    headline:
      "mt-2 inline-block rounded-full bg-[#E6F4F2] px-2.5 py-0.5 text-sm font-semibold text-[#007A74]",
    contact:
      "mt-3 flex flex-wrap gap-x-4 gap-y-0.5 text-sm text-neutral-600",
    socials: "flex flex-wrap gap-x-2 font-semibold text-[#007A74]",
    sectionsGap: "mt-7 space-y-7",
    body: "text-sm",
  },
  minimal: {
    heading:
      "border-b-2 border-neutral-900 pb-1 text-[11px] font-bold uppercase tracking-[0.18em] text-neutral-900",
    accent: "text-neutral-900",
    link: "text-neutral-900 underline",
    badge: "ml-2 text-[11px] font-semibold text-neutral-900",
    header: "border-b border-neutral-900 pb-4 text-center",
    name: "text-2xl font-bold uppercase tracking-wide",
    headline: "mt-1 text-sm font-medium text-neutral-700",
    contact:
      "mt-2 flex flex-wrap justify-center gap-x-3 gap-y-0.5 text-sm text-neutral-700",
    socials: "flex flex-wrap justify-center gap-x-2 font-semibold text-neutral-900",
    sectionsGap: "mt-5 space-y-5",
    body: "text-[13px]",
  },
};

export function ResumeSheet({
  data,
  order = DEFAULT_RESUME_ORDER,
  hidden,
  template = "classic",
}: {
  data: PublicPortfolio;
  order?: ResumeSectionKey[];
  hidden?: ReadonlySet<ResumeSectionKey>;
  template?: ResumeTemplate;
}) {
  const styles = TEMPLATE_STYLES[template] ?? TEMPLATE_STYLES.classic;
  const headingClass = styles.heading;
  const { profile } = data;
  // Legacy override chain: resume-builder settings win over profile fields.
  const name =
    data.resume?.fullName?.trim() || profile.fullName?.trim() || data.username;
  const headline = data.resume?.headline?.trim() || profile.headline?.trim();
  const summary = data.resume?.summary?.trim() || profile.bio?.trim();
  const socials = byDisplayOrder(data.socialLinks).filter((s) => safeUrl(s.url));
  const counts = resumeSectionCounts(data);
  const isEmpty = RESUME_SECTIONS.every((s) => counts[s.key] === 0);
  const allHidden =
    !isEmpty &&
    RESUME_SECTIONS.every((s) => counts[s.key] === 0 || hidden?.has(s.key));

  const skillGroups = new Map<string, string[]>();
  for (const skill of byDisplayOrder(data.skills)) {
    const category = skill.category?.trim() || "Skills";
    skillGroups.set(category, [...(skillGroups.get(category) ?? []), skill.name]);
  }

  const sections: Record<ResumeSectionKey, React.ReactNode> = {
    summary: summary ? (
      <section aria-label="Executive Summary">
        <h3 className={headingClass}>Executive Summary</h3>
        <p className={`mt-2.5 whitespace-pre-line ${styles.body} leading-relaxed text-neutral-700`}>
          {summary}
        </p>
      </section>
    ) : null,

    skills:
      skillGroups.size > 0 ? (
        <section aria-label="Technical Skills">
          <h3 className={headingClass}>Technical Skills</h3>
          {template === "modern" ? (
            <div className="mt-2.5 space-y-2">
              {[...skillGroups.entries()].map(([category, names]) => (
                <div key={category} className="flex flex-wrap items-center gap-1.5">
                  <strong className="mr-1 text-sm font-semibold text-neutral-900">
                    {category}:
                  </strong>
                  {names.map((name) => (
                    <span
                      key={name}
                      className="rounded-md bg-neutral-100 px-2 py-0.5 text-[13px] text-neutral-700"
                    >
                      {name}
                    </span>
                  ))}
                </div>
              ))}
            </div>
          ) : (
            <div className="mt-2.5 space-y-1.5">
              {[...skillGroups.entries()].map(([category, names]) => (
                <p key={category} className={`${styles.body} text-neutral-700`}>
                  <strong className="font-semibold text-neutral-900">{category}:</strong>{" "}
                  {names.join(", ")}
                </p>
              ))}
            </div>
          )}
        </section>
      ) : null,

    experience:
      data.experiences.length > 0 ? (
        <section aria-label="Work Experience">
          <h3 className={headingClass}>Work Experience &amp; Engineering Roles</h3>
          <div className="mt-3 space-y-4">
            {byDisplayOrder(data.experiences).map((job, i) => {
              const range = dateRange(job.startDate, job.endDate, job.current);
              return (
                <div key={`${job.company}-${job.role}-${i}`} className="break-inside-avoid">
                  <div className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-0.5">
                    <p className="text-sm font-bold text-neutral-900">
                      {job.role}{" "}
                      <span className={`font-semibold ${styles.accent}`}>@ {job.company}</span>
                      {job.current && (
                        <span className={styles.badge}>
                          {template === "minimal" ? "(Current)" : "Current"}
                        </span>
                      )}
                    </p>
                    {range && (
                      <p className="font-mono text-xs text-neutral-500">{range}</p>
                    )}
                  </div>
                  {(job.employmentType || job.location) && (
                    <p className="mt-0.5 text-xs text-neutral-500">
                      {[job.employmentType, job.location].filter(Boolean).join(" · ")}
                    </p>
                  )}
                  {job.description && (
                    <p className="mt-1 whitespace-pre-line text-sm leading-relaxed text-neutral-700">
                      {job.description}
                    </p>
                  )}
                  {job.responsibilities && (
                    <p className="mt-1 whitespace-pre-line text-sm leading-relaxed text-neutral-700">
                      {job.responsibilities}
                    </p>
                  )}
                  {job.technologies && (
                    <p className="mt-1 text-sm text-neutral-600">
                      <span className="font-semibold text-neutral-800">Technologies:</span>{" "}
                      {job.technologies}
                    </p>
                  )}
                </div>
              );
            })}
          </div>
        </section>
      ) : null,

    projects:
      data.projects.length > 0 ? (
        <section aria-label="Featured Projects">
          <h3 className={headingClass}>Featured Production Projects</h3>
          <div className="mt-3 space-y-4">
            {byDisplayOrder(data.projects).map((project) => {
              const live = safeUrl(project.liveDemoUrl);
              const repo = safeUrl(project.githubRepoUrl);
              return (
                <div key={project.slug ?? project.title} className="break-inside-avoid">
                  <div className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-0.5">
                    <p className="text-sm font-bold text-neutral-900">
                      {project.title}
                      {project.category && (
                        <span className={`ml-2 text-xs font-semibold ${styles.accent}`}>
                          [{formatCategory(project.category)}]
                        </span>
                      )}
                    </p>
                    <span className="flex gap-3 text-xs font-semibold">
                      {live && (
                        <a href={live} target="_blank" rel="noopener noreferrer" className={styles.link}>
                          Live ↗
                        </a>
                      )}
                      {repo && (
                        <a href={repo} target="_blank" rel="noopener noreferrer" className={styles.link}>
                          GitHub ↗
                        </a>
                      )}
                    </span>
                  </div>
                  {(project.shortSummary || project.fullDescription) && (
                    <p className="mt-1 whitespace-pre-line text-sm leading-relaxed text-neutral-700">
                      {project.shortSummary || project.fullDescription}
                    </p>
                  )}
                </div>
              );
            })}
          </div>
        </section>
      ) : null,

    education:
      data.education.length > 0 ? (
        <section aria-label="Education">
          <h3 className={headingClass}>Education</h3>
          <div className="mt-3 space-y-3">
            {byDisplayOrder(data.education).map((edu, i) => {
              const range = dateRange(edu.startDate, edu.endDate);
              return (
                <div
                  key={`${edu.institution}-${i}`}
                  className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-0.5 break-inside-avoid"
                >
                  <div>
                    <p className="text-sm font-bold text-neutral-900">
                      {[edu.degree, edu.field].filter(Boolean).join(", ") || edu.institution}
                    </p>
                    {(edu.degree || edu.field) && (
                      <p className={`text-sm font-medium ${styles.accent}`}>{edu.institution}</p>
                    )}
                    {edu.description && (
                      <p className="mt-0.5 text-sm text-neutral-600">{edu.description}</p>
                    )}
                  </div>
                  <p className="font-mono text-xs text-neutral-500">
                    {[range, edu.grade].filter(Boolean).join(" · ")}
                  </p>
                </div>
              );
            })}
          </div>
        </section>
      ) : null,

    credentials:
      counts.credentials > 0 ? (
        <section aria-label="Achievements and Certifications">
          <h3 className={headingClass}>Achievements &amp; Certifications</h3>
          <ul className="mt-2.5 list-disc space-y-1.5 pl-5">
            {byDisplayOrder(data.achievements).map((a, i) => (
              <li key={`ach-${i}`} className="text-sm text-neutral-700">
                <strong className="font-semibold text-neutral-900">{a.title}</strong>
                {a.organization ? ` — ${a.organization}` : ""}
                {a.date ? ` (${monthYear(a.date)})` : ""}
                {a.description ? ` — ${a.description}` : ""}
              </li>
            ))}
            {byDisplayOrder(data.certifications).map((c, i) => (
              <li key={`cert-${i}`} className="text-sm text-neutral-700">
                <strong className="font-semibold text-neutral-900">{c.title}</strong>
                {c.issuer ? ` — Certified by ${c.issuer}` : ""}
                {c.issueDate ? ` (${monthYear(c.issueDate)})` : ""}
              </li>
            ))}
          </ul>
        </section>
      ) : null,
  };

  return (
    <article
      aria-label={`Resume of ${name}`}
      data-resume-template={template}
      className="resume-sheet mx-auto w-full max-w-3xl rounded-xl border border-neutral-200 bg-white p-6 font-sans text-neutral-900 shadow-card sm:p-10"
    >
      <header className={styles.header}>
        <div className="min-w-0">
          <h2 className={styles.name}>{name}</h2>
          {headline && <p className={styles.headline}>{headline}</p>}
        </div>
        <div className={styles.contact}>
          {data.resume?.email && (
            <p>
              <a href={`mailto:${data.resume.email}`} className="hover:underline">
                {data.resume.email}
              </a>
            </p>
          )}
          {profile.location && <p>{profile.location}</p>}
          <p className="break-all font-mono text-xs text-neutral-500">{SITE_URL}/u/{data.username}</p>
          {socials.length > 0 && (
            <p className={styles.socials}>
              {socials.map((link) => (
                <a
                  key={`${link.platform}-${link.url}`}
                  href={safeUrl(link.url) ?? undefined}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="hover:underline"
                >
                  {link.platform}
                </a>
              ))}
            </p>
          )}
        </div>
      </header>

      <div className={styles.sectionsGap}>
        {order
          .filter((key) => !hidden?.has(key))
          .map((key) => (
            <div key={key} className="empty:hidden">
              {sections[key]}
            </div>
          ))}
      </div>

      {allHidden && (
        <p className="mt-8 rounded-lg border border-dashed border-neutral-300 px-5 py-6 text-center text-sm text-neutral-500">
          Every section with content is currently hidden. Turn a section back
          on to show it here.
        </p>
      )}
      {isEmpty && (
        <p className="mt-8 rounded-lg border border-dashed border-neutral-300 px-5 py-6 text-center text-sm text-neutral-500">
          This resume is empty because no profile, skills, experience, projects,
          education, or achievements have been added yet. Add them in the admin
          panel and they will appear here automatically.
        </p>
      )}
    </article>
  );
}
