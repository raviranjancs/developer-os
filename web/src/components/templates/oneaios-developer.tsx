import type { ReactNode } from "react";
import { Award, BadgeCheck, Briefcase, GraduationCap, MapPin } from "lucide-react";
import type { PublicPortfolio } from "@/lib/api";
import {
  Avatar,
  ContactSection,
  ExperienceDetails,
  ProjectLinks,
  ResumeLink,
  SocialLinks,
  byDisplayOrder,
  dateRange,
  displayName,
  featuredFirst,
  formatMonthYear,
  groupSkills,
  safeUrl,
} from "./shared";
import {
  ModuleSections,
  hasModuleSection,
  type ModuleSectionKey,
} from "./module-sections";

/**
 * Phase 12: THE public panel — clone of the legacy raviranjan-os public
 * page (frontend/public/index.html): status/terminal strip, hero,
 * 01 Identity / 02 Core Tech Matrix / 03 Availability bento, Featured
 * Projects, Developer Activity, Internships/Experience & Credentials,
 * then Contribution Stories, DSA, Research, Lab, Writing, contact.
 * One design for every user; the snapshot's old templateKey/theme are
 * ignored. Phase 13: when the snapshot carries homepageSections
 * (Homepage Builder order/visibility), blocks render in that order
 * and hidden blocks are omitted; snapshots without it use the
 * default legacy order below. Every number is counted from the
 * published snapshot itself
 * — no external GitHub/LeetCode figures are invented, and sections
 * with no data are omitted.
 */

function Section({
  index,
  label,
  title,
  children,
}: {
  index: string;
  label: string;
  title: string;
  children: ReactNode;
}) {
  return (
    <section aria-label={title} className="scroll-mt-24">
      <p className="font-mono text-[11px] uppercase tracking-[0.22em] text-indigo-400">
        {index} · {label}
      </p>
      <h2 className="mt-2 font-heading text-2xl font-semibold tracking-tight text-slate-50 sm:text-3xl">
        {title}
      </h2>
      <div className="mt-6">{children}</div>
    </section>
  );
}

function Panel({ children, className = "" }: { children: ReactNode; className?: string }) {
  return (
    <div className={`rounded-[10px] border border-[#232938] bg-[#141421] p-5 ${className}`}>
      {children}
    </div>
  );
}


/* ------------------------------------------- Phase 13 section ordering */

type BlockKey =
  | "hero"
  | "identity"
  | "projects"
  | "activity"
  | "skills"
  | "experience"
  | ModuleSectionKey
  | "contact";

const DEFAULT_ORDER: BlockKey[] = [
  "hero",
  "identity",
  "projects",
  "activity",
  "skills",
  "experience",
  "contributions",
  "coding",
  "research",
  "lab",
  "writing",
  "profiles",
  "contact",
];

/** Backend sectionKeys vary; map the plausible spellings to blocks. */
const SECTION_ALIASES: Record<string, BlockKey> = {
  hero: "hero", overview: "hero", header: "hero", intro: "hero",
  identity: "identity", profile: "identity", about: "identity", bento: "identity", availability: "identity",
  projects: "projects", project: "projects", featuredprojects: "projects",
  productionbuilds: "projects", work: "projects",
  activity: "activity", stats: "activity", developeractivity: "activity", metrics: "activity",
  skills: "skills", skill: "skills", coretech: "skills", coretechmatrix: "skills",
  techstack: "skills", skillsmatrix: "skills",
  experience: "experience", credentials: "experience",
  internships: "experience", education: "experience",
  achievements: "experience", certifications: "experience",
  career: "experience",
  stories: "contributions", contributions: "contributions",
  contributionstories: "contributions",
  dsa: "coding", coding: "coding", codingjourney: "coding", dsanotes: "coding",
  research: "research", researchpapers: "research", researchhub: "research",
  lab: "lab", engineeringlab: "lab", experiments: "lab",
  writing: "writing", articles: "writing", technicalwriting: "writing",
  engineeringnotes: "writing", blog: "writing",
  profiles: "profiles", integrations: "profiles", connectedprofiles: "profiles",
  social: "profiles", sociallinks: "profiles",
  contact: "contact", getintouch: "contact",
};

/**
 * Visible blocks in render order. With no homepageSections in the
 * snapshot: default legacy order. Otherwise mentioned blocks take
 * the saved order/visibility (first mention of a block wins) while
 * unmentioned blocks keep their default slots — so a partial section
 * list can never push the hero to the bottom or hide content the
 * owner never touched.
 */
function resolveOrder(data: PublicPortfolio): BlockKey[] {
  const saved = data.homepageSections;
  if (!saved || saved.length === 0) return DEFAULT_ORDER;
  const mentioned = new Map<BlockKey, boolean>();
  const savedOrder: BlockKey[] = [];
  for (const section of [...saved].sort((a, b) => a.displayOrder - b.displayOrder)) {
    const key = SECTION_ALIASES[section.sectionKey.toLowerCase().replace(/[^a-z0-9]/g, "")];
    if (!key || mentioned.has(key)) continue;
    mentioned.set(key, section.visible);
    if (section.visible) savedOrder.push(key);
  }
  if (mentioned.size === 0) return DEFAULT_ORDER;
  const queue = [...savedOrder];
  const result: BlockKey[] = [];
  for (const key of DEFAULT_ORDER) {
    if (!mentioned.has(key)) {
      result.push(key);
    } else if (mentioned.get(key)) {
      const nextKey = queue.shift();
      if (nextKey) result.push(nextKey);
    }
    // Hidden mentioned block: its slot renders nothing.
  }
  return result;
}

export function OneaiosDeveloperTemplate({
  data,
  preview = false,
}: {
  data: PublicPortfolio;
  preview?: boolean;
}) {
  const { profile } = data;
  const name = displayName(data);
  const projects = featuredFirst(data.projects);
  const experiences = byDisplayOrder(data.experiences);
  const education = byDisplayOrder(data.education);
  const achievements = featuredFirst(data.achievements);
  const certifications = featuredFirst(data.certifications);
  const skillGroups = groupSkills(data);
  const topSkills = byDisplayOrder(data.skills).slice(0, 8);

  let n = 0;
  const next = () => String(++n).padStart(2, "0");

  // Real snapshot counts only.
  const allStats: [string, number][] = [
    ["Projects", data.projects.length],
    ["Skills", data.skills.length],
    ["Roles", data.experiences.length],
    ["Achievements", data.achievements.length],
    ["Certifications", data.certifications.length],
    ["Articles", (data.articles ?? []).length],
    ["Lab experiments", (data.labExperiments ?? []).length],
    ["Research", (data.research ?? []).length],
    ["DSA problems", (data.dsaProblems ?? []).length],
    ["Stories", (data.stories ?? []).length],
  ];
  const stats = allStats.filter(([, v]) => v > 0);

  const hasCredentials =
    experiences.length + education.length + achievements.length + certifications.length > 0;

  const moduleBlock = (key: ModuleSectionKey) => () => {
    if (!hasModuleSection(data, key)) return null;
    const startIndex = n;
    n += 1;
    return (
      <div key={key} className="mt-14">
        <ModuleSections data={data} variant="oneaios" startIndex={startIndex} only={key} />
      </div>
    );
  };

  const blocks: Record<BlockKey, () => ReactNode> = {
    hero: () => (
      <>
      {/* Hero / identity */}
      <header className="mt-10 flex flex-wrap items-start gap-6">
        <Avatar data={data} className="h-24 w-24 rounded-[10px] text-3xl" />
        <div className="min-w-0 flex-1">
          <p className="inline-flex items-center gap-2 rounded-full border border-emerald-500/25 bg-emerald-500/10 px-3 py-1 text-xs text-emerald-400">
            <span className="h-2 w-2 rounded-full bg-emerald-400" aria-hidden />
            {name} · @{data.username}
          </p>
          <h1 className="mt-4 font-heading text-4xl font-bold tracking-tight text-slate-50 sm:text-5xl">
            {profile.headline?.trim() || name}
            <span aria-hidden className="ml-0.5 text-indigo-400">|</span>
          </h1>
          {profile.bio && (
            <p className="mt-3 max-w-2xl whitespace-pre-line text-sm leading-relaxed text-slate-300">
              {profile.bio}
            </p>
          )}
          <div className="mt-5 flex flex-wrap items-center gap-3">
            <a
              href="#projects"
              className="inline-flex items-center gap-2 rounded-md bg-indigo-600 px-5 py-2.5 font-sans text-sm font-semibold text-white transition hover:bg-indigo-500"
            >
              View Projects
            </a>
            <a
              href="#contact"
              className="inline-flex items-center gap-2 rounded-md border border-[#232938] bg-[#1f2430] px-5 py-2.5 font-sans text-sm font-semibold text-slate-100 transition hover:border-indigo-500/40"
            >
              Contact
            </a>
            <ResumeLink data={data} />
            <SocialLinks data={data} />
          </div>
        </div>
      </header>
      </>
    ),
    identity: () => (
      <>
      {/* 01 Identity / 02 Core tech / 03 Availability */}
      <div className="mt-12 grid gap-4 md:grid-cols-3">
        <Panel>
          <p className="font-mono text-[11px] uppercase tracking-[0.22em] text-indigo-400">
            {next()} · Identity
          </p>
          {profile.bio ? (
            <p className="mt-3 whitespace-pre-line text-sm leading-relaxed text-slate-300">
              {profile.bio}
            </p>
          ) : (
            <p className="mt-3 text-sm text-slate-400">{profile.headline ?? name}</p>
          )}
          {profile.location && (
            <p className="mt-3 inline-flex items-center gap-1.5 text-sm text-slate-400">
              <MapPin size={20} aria-hidden className="text-slate-500" /> {profile.location}
            </p>
          )}
        </Panel>
        <Panel>
          <p className="font-mono text-[11px] uppercase tracking-[0.22em] text-indigo-400">
            {next()} · Core Tech Matrix
          </p>
          {topSkills.length > 0 ? (
            <ul className="mt-3 flex flex-wrap gap-1.5">
              {topSkills.map((s) => (
                <li
                  key={s.name}
                  className="rounded border border-[#232938] bg-[#1f2430] px-2 py-1 font-mono text-[11px] text-slate-200"
                >
                  {s.name}
                </li>
              ))}
            </ul>
          ) : (
            <p className="mt-3 text-sm text-slate-400">No skills published yet.</p>
          )}
        </Panel>
        <Panel>
          <p className="font-mono text-[11px] uppercase tracking-[0.22em] text-indigo-400">
            {next()} · Availability
          </p>
          <p className="mt-3 text-sm leading-relaxed text-slate-300">
            {profile.availableForHire
              ? "Available for hire — open to roles and projects."
              : "Not currently marked available for hire."}
          </p>
          {profile.email && (
            <a
              href={`mailto:${profile.email}`}
              className="mt-2 block break-all font-mono text-xs text-indigo-400 hover:text-indigo-300"
            >
              {profile.email}
            </a>
          )}
        </Panel>
      </div>
      </>
    ),
    projects: () =>
      projects.length === 0 ? null : (
        <div className="mt-14">
          <div id="projects" className="scroll-mt-24"><Section index={next()} label="Production Builds" title="Featured Projects">
            <div className="grid gap-4 sm:grid-cols-2">
              {projects.map((project) => (
                <Panel key={`${project.title}-${project.displayOrder}`} className="flex flex-col">
                  <div className="flex items-center gap-2">
                    {project.category && (
                      <span className="font-mono text-[10px] uppercase tracking-[0.18em] text-indigo-400">
                        {project.category}
                      </span>
                    )}
                    {project.featured && (
                      <span className="font-mono text-[10px] uppercase tracking-wider text-amber-400">
                        Featured
                      </span>
                    )}
                  </div>
                  <h3 className="mt-2 font-heading text-lg font-semibold text-slate-50">
                    {project.title}
                  </h3>
                  {(project.shortSummary || project.fullDescription) && (
                    <p className="mt-2 flex-1 whitespace-pre-line text-sm leading-relaxed text-slate-400">
                      {project.shortSummary ?? project.fullDescription}
                    </p>
                  )}
                  <div className="mt-4 flex gap-4">
                    <ProjectLinks project={project} />
                  </div>
                </Panel>
              ))}
            </div>
          </Section></div>
        </div>
      ),
    activity: () =>
      stats.length === 0 ? null : (
        <div className="mt-14">
        <div id="activity" className="scroll-mt-24">
          <Section index={next()} label="Live Coding & Repository Metrics" title="Developer Activity">
            <dl className="grid grid-cols-2 gap-px overflow-hidden rounded-[10px] border border-[#232938] bg-[#232938] sm:grid-cols-3 lg:grid-cols-5">
              {stats.map(([label, value]) => (
                <div key={label} className="bg-[#141421] px-5 py-4">
                  <dd className="font-mono text-3xl font-semibold text-slate-50">{value}</dd>
                  <dt className="mt-1 font-mono text-[10px] uppercase tracking-[0.18em] text-slate-400">
                    {label}
                  </dt>
                </div>
              ))}
            </dl>
          </Section>
        </div>
        </div>
      ),
    skills: () =>
      skillGroups.length === 0 ? null : (
        <div className="mt-14">
          <Section index={next()} label="Core Tech" title="Skills">
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {skillGroups.map(([category, skills]) => (
                <Panel key={category}>
                  <h3 className="font-mono text-[11px] uppercase tracking-[0.2em] text-slate-400">
                    {category}
                  </h3>
                  <ul className="mt-3 space-y-2">
                    {skills.map((skill) => (
                      <li key={skill.name} className="flex items-baseline justify-between gap-3">
                        <span className="text-sm font-medium text-slate-100">{skill.name}</span>
                        {skill.proficiency > 0 && (
                          <span className="font-mono text-xs text-indigo-400">
                            {Math.min(100, Math.round(skill.proficiency))}%
                          </span>
                        )}
                      </li>
                    ))}
                  </ul>
                </Panel>
              ))}
            </div>
          </Section>
        </div>
      ),
    experience: () =>
      !hasCredentials ? null : (
        <div className="mt-14">
          <div id="experience" className="scroll-mt-24">
          <Section
            index={next()}
            label="Neon DB Verified"
            title="Internships, Experience & Credentials"
          >
            <div className="space-y-4">
              {experiences.map((job) => (
                <Panel key={`${job.company}-${job.role}-${job.displayOrder}`}>
                  <div className="flex flex-wrap items-baseline justify-between gap-2">
                    <h3 className="inline-flex items-center gap-2 font-heading text-base font-semibold text-slate-50">
                      <Briefcase size={20} aria-hidden className="text-indigo-400" />
                      {job.role} · {job.company}
                    </h3>
                    <span className="font-mono text-xs text-slate-400">
                      {dateRange(job.startDate, job.endDate, job.current)}
                    </span>
                  </div>
                  {job.description && (
                    <p className="mt-2 whitespace-pre-line text-sm leading-relaxed text-slate-400">
                      {job.description}
                    </p>
                  )}
                  <ExperienceDetails job={job} className="mt-2 text-sm leading-relaxed text-slate-400" />
                </Panel>
              ))}
              {education.map((edu) => (
                <Panel key={`${edu.institution}-${edu.displayOrder}`}>
                  <h3 className="inline-flex items-center gap-2 font-heading text-base font-semibold text-slate-50">
                    <GraduationCap size={20} aria-hidden className="text-indigo-400" />
                    {edu.institution}
                  </h3>
                  <p className="mt-1 text-sm text-slate-400">
                    {[edu.degree, edu.field].filter(Boolean).join(" · ")}
                    {dateRange(edu.startDate, edu.endDate) &&
                      ` — ${dateRange(edu.startDate, edu.endDate)}`}
                  </p>
                </Panel>
              ))}
              {(achievements.length > 0 || certifications.length > 0) && (
                <div className="grid gap-4 sm:grid-cols-2">
                  {achievements.map((a) => (
                    <Panel key={`${a.title}-${a.displayOrder}`}>
                      <h3 className="inline-flex items-center gap-2 font-heading text-base font-semibold text-slate-50">
                        <Award size={20} aria-hidden className="text-amber-400" /> {a.title}
                      </h3>
                      <p className="mt-1 font-mono text-xs text-slate-400">
                        {[a.organization, formatMonthYear(a.date)].filter(Boolean).join(" · ")}
                      </p>
                      {a.description && (
                        <p className="mt-2 text-sm leading-relaxed text-slate-400">{a.description}</p>
                      )}
                      {safeUrl(a.proofUrl) && (
                        <a
                          href={safeUrl(a.proofUrl) ?? undefined}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="mt-2 inline-block font-mono text-xs text-indigo-400 hover:text-indigo-300"
                        >
                          Proof ↗
                        </a>
                      )}
                    </Panel>
                  ))}
                  {certifications.map((c) => (
                    <Panel key={`${c.title}-${c.displayOrder}`}>
                      <h3 className="inline-flex items-center gap-2 font-heading text-base font-semibold text-slate-50">
                        <BadgeCheck size={20} aria-hidden className="text-emerald-400" /> {c.title}
                      </h3>
                      <p className="mt-1 font-mono text-xs text-slate-400">
                        {[c.issuer, formatMonthYear(c.issueDate)].filter(Boolean).join(" · ")}
                      </p>
                      {safeUrl(c.credentialUrl) && (
                        <a
                          href={safeUrl(c.credentialUrl) ?? undefined}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="mt-2 inline-block font-mono text-xs text-indigo-400 hover:text-indigo-300"
                        >
                          Credential ↗
                        </a>
                      )}
                    </Panel>
                  ))}
                </div>
              )}
            </div>
          </Section>
          </div>
        </div>
      ),
    contributions: moduleBlock("contributions"),
    coding: moduleBlock("coding"),
    research: moduleBlock("research"),
    lab: moduleBlock("lab"),
    writing: moduleBlock("writing"),
    profiles: moduleBlock("profiles"),
    contact: () => (
      <div className="mt-14">
        <ContactSection
          heading="Let's Connect"
          data={data}
          preview={preview}
          eyebrow={`${next()} · Contact`}
          eyebrowClassName="font-mono text-[11px] uppercase tracking-[0.22em] text-indigo-400"
          headingClassName="mt-2 font-heading text-3xl font-semibold tracking-tight text-slate-50"
        />
      </div>
    ),
  };

  return (
    <div className="dark -mx-5 -my-8 bg-[#0a0a12] px-5 py-8 font-body text-slate-200 sm:-mx-8 sm:-my-10 sm:px-8 sm:py-10">
      {/* Terminal strip */}
      <div className="flex flex-wrap items-center gap-x-4 gap-y-1 rounded-[10px] border border-[#232938] bg-[#0f0f1a] px-4 py-2.5 font-mono text-xs text-slate-400">
        <span className="text-indigo-400">$</span>
        <span>whoami</span>
        <span aria-hidden className="text-slate-600">|</span>
        <span className="text-slate-200">@{data.username}</span>
        {profile.availableForHire && (
          <span className="ml-auto inline-flex items-center gap-1.5 text-emerald-400">
            <span className="h-1.5 w-1.5 rounded-full bg-emerald-400" aria-hidden />
            AVAILABLE
          </span>
        )}
      </div>
      {resolveOrder(data).map((key) => (
        <div key={key} className="contents">
          {blocks[key]()}
        </div>
      ))}
    </div>
  );
}
