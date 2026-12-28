import type { ReactNode } from "react";
import { Award, BadgeCheck, Briefcase, GraduationCap, MapPin, Trophy } from "lucide-react";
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
import { ProjectFilter } from "./project-filter";
import { AnimatedCounter, Reveal } from "@/components/showcase/motion";
import { ActivityCards } from "@/components/showcase/activity-cards";
import type { PublicActivity } from "@/lib/activity";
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
  subtitle,
  children,
}: {
  index: string;
  label: string;
  title: string;
  subtitle?: string;
  children: ReactNode;
}) {
  return (
    <section aria-label={title} className="scroll-mt-24">
      <p className="font-mono text-[11px] uppercase tracking-[0.22em] text-accent">
        {index} · {label}
      </p>
      <h2 className="mt-2 font-heading text-2xl font-semibold tracking-tight text-ink sm:text-3xl">
        {title}
      </h2>
      {subtitle && <p className="mt-1 text-sm text-muted">{subtitle}</p>}
      <div className="mt-6">{children}</div>
    </section>
  );
}

function EmptyPanel({ text }: { text: string }) {
  return (
    <Panel className="p-8 text-center">
      <p className="text-sm text-muted">{text}</p>
    </Panel>
  );
}

/** Internship / industrial-training entries (legacy dedicated panel). */
function isInternship(job: PublicPortfolio["experiences"][number]): boolean {
  return /intern|training/i.test(job.employmentType ?? "") || /intern/i.test(job.role);
}

function VerificationLinks({ job }: { job: PublicPortfolio["experiences"][number] }) {
  const offer = safeUrl(job.offerLetterUrl);
  const certificate = safeUrl(job.certificateUrl);
  if (!offer && !certificate) return null;
  return (
    <div className="mt-3 flex flex-wrap gap-x-5 gap-y-2">
      {offer && (
        <a href={offer} target="_blank" rel="noopener noreferrer" className="inline-flex items-center gap-1 font-mono text-xs text-success hover:text-success">
          Offer Letter ↗
        </a>
      )}
      {certificate && (
        <a href={certificate} target="_blank" rel="noopener noreferrer" className="inline-flex items-center gap-1 font-mono text-xs text-success hover:text-success">
          Completion Certificate ↗
        </a>
      )}
    </div>
  );
}

function ExperienceEntry({ job }: { job: PublicPortfolio["experiences"][number] }) {
  return (
    <div className="relative border-b border-line pb-4 pl-5 last:border-b-0 last:pb-0">
      <span aria-hidden className="absolute left-0 top-1.5 h-2.5 w-2.5 rounded-full border-2 border-surface bg-accent shadow-glow" />
      <span aria-hidden className="absolute bottom-0 left-[4px] top-5 w-px bg-line" />
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h4 className="font-heading text-base font-semibold text-ink">
          {job.role} · <span className="text-accent">{job.company}</span>
        </h4>
        <span className="font-mono text-xs text-muted">
          {dateRange(job.startDate, job.endDate, job.current)}
        </span>
      </div>
      {[job.employmentType, job.location].filter(Boolean).length > 0 && (
        <p className="mt-0.5 font-mono text-[11px] uppercase tracking-wider text-faint">
          {[job.employmentType, job.location].filter(Boolean).join(" · ")}
        </p>
      )}
      {job.description && (
        <p className="mt-2 whitespace-pre-line text-sm leading-relaxed text-muted">{job.description}</p>
      )}
      <ExperienceDetails job={job} className="mt-2 text-sm leading-relaxed text-muted" />
      <VerificationLinks job={job} />
    </div>
  );
}

function SubPanel({
  title,
  eyebrow,
  icon,
  children,
}: {
  title: string;
  eyebrow: string;
  icon: ReactNode;
  children: ReactNode;
}) {
  return (
    <Panel>
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-line pb-2.5">
        <h3 className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-accent">
          {icon} {title}
        </h3>
        <span className="text-xs text-muted">{eyebrow}</span>
      </div>
      <div className="mt-4 space-y-4">{children}</div>
    </Panel>
  );
}

function Panel({ children, className = "" }: { children: ReactNode; className?: string }) {
  return (
    <div className={`rounded-2xl border border-line bg-surface p-5 shadow-card transition duration-200 hover:-translate-y-0.5 hover:border-accent/35 hover:shadow-raised ${className}`}>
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
  activity = null,
}: {
  data: PublicPortfolio;
  preview?: boolean;
  activity?: PublicActivity | null;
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
  const stats = allStats; // Phase 18: activity always renders real counts, incl. 0

  const internships = experiences.filter(isInternship);
  const workExperience = experiences.filter((job) => !isInternship(job));

  const moduleBlock = (key: ModuleSectionKey) => () => {
    // Phase 18: legacy sections always render (honest empty states);
    // connected profiles only when the owner connected a platform.
    if (key === "profiles" && !hasModuleSection(data, key)) return null;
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
      <header className="mt-6 flex animate-fade-up flex-wrap items-start gap-6">
        <Avatar data={data} className="h-24 w-24 rounded-[10px] text-3xl" />
        <div className="min-w-0 flex-1">
          <p className="inline-flex max-w-full flex-wrap items-center gap-2 break-words rounded-full border border-success/25 bg-success/10 px-3 py-1 text-xs text-success">
            <span className="h-2 w-2 rounded-full bg-success" aria-hidden />
            {name} · @{data.username}
          </p>
          <h1 className="mt-4 break-words font-heading text-4xl font-bold tracking-tight text-ink [overflow-wrap:anywhere] sm:text-5xl">
            {profile.headline?.trim() || name}
            <span aria-hidden className="ml-0.5 text-accent">|</span>
          </h1>
          {profile.bio && (
            <p className="mt-3 max-w-2xl whitespace-pre-line text-sm leading-relaxed text-muted">
              {profile.bio}
            </p>
          )}
          <div className="mt-5 flex flex-wrap items-center gap-3">
            <a
              href="#projects"
              className="inline-flex items-center gap-2 rounded-md bg-accent px-5 py-2.5 font-sans text-sm font-semibold text-white transition hover:brightness-110"
            >
              View Projects
            </a>
            <a
              href="#contact"
              className="inline-flex items-center gap-2 rounded-md border border-line bg-raised px-5 py-2.5 font-sans text-sm font-semibold text-ink transition hover:border-accent/40"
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
      <div className="mt-12 grid gap-4 md:grid-cols-3 [&>*]:animate-fade-up">
        <Panel>
          <p className="font-mono text-[11px] uppercase tracking-[0.22em] text-accent">
            {next()} · Identity
          </p>
          <p className="mt-3 text-sm font-medium text-ink">{name}</p>
          <p className="mt-0.5 font-mono text-xs text-muted">@{data.username}</p>
          {profile.location && (
            <p className="mt-3 inline-flex items-center gap-1.5 text-sm text-muted">
              <MapPin size={20} aria-hidden className="text-faint" /> {profile.location}
            </p>
          )}
        </Panel>
        <Panel>
          <p className="font-mono text-[11px] uppercase tracking-[0.22em] text-accent">
            {next()} · Core Skills
          </p>
          {topSkills.length > 0 ? (
            <ul className="mt-3 flex flex-wrap gap-1.5">
              {topSkills.map((s) => (
                <li
                  key={s.name}
                  className="max-w-full break-all rounded border border-line bg-raised px-2 py-1 font-mono text-[11px] text-ink"
                >
                  {s.name}
                </li>
              ))}
            </ul>
          ) : (
            <p className="mt-3 text-sm text-muted">No skills published yet.</p>
          )}
        </Panel>
        <Panel>
          <p className="font-mono text-[11px] uppercase tracking-[0.22em] text-accent">
            {next()} · Availability
          </p>
          <p className="mt-3 text-sm leading-relaxed text-muted">
            {profile.availableForHire
              ? "Available for hire — open to roles and projects."
              : "Not currently marked available for hire."}
          </p>
          {profile.email && (
            <a
              href={`mailto:${profile.email}`}
              className="mt-2 block break-all font-mono text-xs text-accent hover:text-accent"
            >
              {profile.email}
            </a>
          )}
        </Panel>
      </div>
      </>
    ),
    projects: () => projects.length === 0 ? null : (
        <div className="mt-14">
          <div id="projects" className="scroll-mt-24">
            <Section
              index={next()}
              label="Projects"
              title="Featured Projects"
              subtitle="Selected work and production systems."
            >
              <ProjectFilter projects={projects} />
            </Section>
          </div>
        </div>
      ),
    activity: () => stats.every(([, v]) => v === 0) && !activity?.providers?.github && !activity?.providers?.leetcode && !activity?.providers?.gfg ? null : (
        <div className="mt-14">
          <div id="activity" className="scroll-mt-24">
            <Section
              index={next()}
              label="Activity"
              title="Activity"
              subtitle="Counts from this published page."
            >
              <dl className="grid grid-cols-2 gap-px overflow-hidden rounded-2xl border border-line bg-line shadow-card sm:grid-cols-3 lg:grid-cols-5">
                {stats.map(([label, value]) => (
                  <div key={label} className="bg-surface px-5 py-4 transition hover:bg-raised">
                    <dd className="font-mono text-3xl font-semibold text-ink"><AnimatedCounter value={value} /></dd>
                    <dt className="mt-1 font-mono text-[10px] uppercase tracking-[0.18em] text-muted">
                      {label}
                    </dt>
                  </div>
                ))}
              </dl>
              <ActivityCards activity={activity} />
              {(data.integrations ?? []).length > 0 ? (
                <ul className="mt-4 flex flex-wrap gap-2" aria-label="Connected platforms">
                  {(data.integrations ?? []).map((integration) => {
                    const url = safeUrl(integration.profileUrl);
                    const providerName = { GITHUB: "GitHub", LEETCODE: "LeetCode", GFG: "GeeksforGeeks" }[integration.provider.toUpperCase()] ?? integration.provider;
                    const label = `${providerName} · ${integration.accountIdentifier}`;
                    return (
                      <li key={`${integration.provider}-${integration.accountIdentifier}`}>
                        {url ? (
                          <a href={url} target="_blank" rel="noopener noreferrer" className="inline-flex max-w-full break-all rounded border border-line bg-raised px-3 py-2 font-mono text-[11px] text-ink transition hover:border-accent/40">
                            {label} ↗
                          </a>
                        ) : (
                          <span className="inline-flex max-w-full break-all rounded border border-line bg-raised px-3 py-2 font-mono text-[11px] text-ink">{label}</span>
                        )}
                      </li>
                    );
                  })}
                </ul>
              ) : (
                <p className="mt-4 text-sm text-muted">
                  No connected platforms yet — the counts above come from this published page.
                </p>
              )}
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
                  <h3 className="font-mono text-[11px] uppercase tracking-[0.2em] text-muted">
                    {category}
                  </h3>
                  <ul className="mt-3 space-y-2">
                    {skills.map((skill) => (
                      <li key={skill.name} className="flex items-baseline justify-between gap-3">
                        <span className="min-w-0 break-words text-sm font-medium text-ink">{skill.name}</span>
                      </li>
                    ))}
                  </ul>
                </Panel>
              ))}
            </div>
          </Section>
        </div>
      ),
    experience: () => experiences.length + education.length + achievements.length + certifications.length === 0 ? null : (
        <div className="mt-14">
          <div id="experience" className="scroll-mt-24">
            <Section
              index={next()}
              label="Experience & Credentials"
              title="Internships, Experience & Credentials"
              subtitle="Internships, offer letters, completion certificates, academic background, and achievements."
            >
              <div className="space-y-4">
                {internships.length > 0 && (
                <SubPanel
                  title="Internships & Industrial Training"
                  eyebrow="Offer Letters & Completion Certificates"
                  icon={<BadgeCheck size={16} aria-hidden />}
                >
                  {internships.length > 0 ? (
                    <div className="grid gap-4 md:grid-cols-2">
                      {internships.map((job) => (
                        <ExperienceEntry key={`${job.company}-${job.role}-${job.displayOrder}`} job={job} />
                      ))}
                    </div>
                  ) : (
                    <p className="text-center text-sm text-muted">No internships recorded yet.</p>
                  )}
                </SubPanel>
                )}
                <div className="grid gap-4 md:grid-cols-2">
                  {workExperience.length > 0 && (
                  <SubPanel title="Work Experience & Roles" eyebrow="Career Timeline" icon={<Briefcase size={16} aria-hidden />}>
                    {workExperience.length > 0 ? (
                      workExperience.map((job) => (
                        <ExperienceEntry key={`${job.company}-${job.role}-${job.displayOrder}`} job={job} />
                      ))
                    ) : (
                      <p className="text-center text-sm text-muted">No work experience entries yet.</p>
                    )}
                  </SubPanel>
                  )}
                  {education.length > 0 && (
                  <SubPanel title="Education & Academic Degrees" eyebrow="Academic Record" icon={<GraduationCap size={16} aria-hidden />}>
                    {education.length > 0 ? (
                      education.map((edu) => (
                        <div key={`${edu.institution}-${edu.displayOrder}`} className="border-b border-line pb-4 last:border-b-0 last:pb-0">
                          <h4 className="font-heading text-base font-semibold text-ink">{edu.institution}</h4>
                          <p className="mt-1 text-sm text-muted">
                            {[edu.degree, edu.field].filter(Boolean).join(" · ")}
                          </p>
                          <p className="mt-0.5 font-mono text-[11px] uppercase tracking-wider text-faint">
                            {[dateRange(edu.startDate, edu.endDate), edu.grade].filter(Boolean).join(" · ")}
                          </p>
                          {edu.description && (
                            <p className="mt-2 whitespace-pre-line text-sm leading-relaxed text-muted">{edu.description}</p>
                          )}
                        </div>
                      ))
                    ) : (
                      <p className="text-center text-sm text-muted">No education entries yet.</p>
                    )}
                  </SubPanel>
                  )}
                  {achievements.length > 0 && (
                  <SubPanel title="Achievements & Honors" eyebrow="Milestones" icon={<Trophy size={16} aria-hidden className="text-amber-500 dark:text-amber-400" />}>
                    {achievements.length > 0 ? (
                      achievements.map((a) => (
                        <div key={`${a.title}-${a.displayOrder}`} className="border-b border-line pb-4 last:border-b-0 last:pb-0">
                          <h4 className="inline-flex items-center gap-2 font-heading text-base font-semibold text-ink">
                            <Award size={16} aria-hidden className="text-amber-500 dark:text-amber-400" /> {a.title}
                          </h4>
                          <p className="mt-1 font-mono text-xs text-muted">
                            {[a.organization, a.category, formatMonthYear(a.date)].filter(Boolean).join(" · ")}
                          </p>
                          {a.description && (
                            <p className="mt-2 text-sm leading-relaxed text-muted">{a.description}</p>
                          )}
                          <div className="mt-2 flex flex-wrap gap-x-5 gap-y-2">
                            {safeUrl(a.proofUrl) && (
                              <a href={safeUrl(a.proofUrl) ?? undefined} target="_blank" rel="noopener noreferrer" className="font-mono text-xs text-accent hover:text-accent">Proof ↗</a>
                            )}
                            {safeUrl(a.certificate) && (
                              <a href={safeUrl(a.certificate) ?? undefined} target="_blank" rel="noopener noreferrer" className="font-mono text-xs text-accent hover:text-accent">Certificate ↗</a>
                            )}
                          </div>
                        </div>
                      ))
                    ) : (
                      <p className="text-center text-sm text-muted">No achievements yet.</p>
                    )}
                  </SubPanel>
                  )}
                  {certifications.length > 0 && (
                  <SubPanel title="Certifications & Credentials" eyebrow="Accreditations" icon={<BadgeCheck size={16} aria-hidden className="text-success" />}>
                    {certifications.length > 0 ? (
                      certifications.map((c) => (
                        <div key={`${c.title}-${c.displayOrder}`} className="border-b border-line pb-4 last:border-b-0 last:pb-0">
                          <h4 className="inline-flex items-center gap-2 font-heading text-base font-semibold text-ink">
                            <BadgeCheck size={16} aria-hidden className="text-success" /> {c.title}
                          </h4>
                          <p className="mt-1 font-mono text-xs text-muted">
                            {[c.issuer, formatMonthYear(c.issueDate), c.expiryDate ? `Expires ${formatMonthYear(c.expiryDate)}` : null].filter(Boolean).join(" · ")}
                          </p>
                          {safeUrl(c.credentialUrl) && (
                            <a href={safeUrl(c.credentialUrl) ?? undefined} target="_blank" rel="noopener noreferrer" className="mt-2 inline-block font-mono text-xs text-accent hover:text-accent">Verify credential ↗</a>
                          )}
                        </div>
                      ))
                    ) : (
                      <p className="text-center text-sm text-muted">No certifications yet.</p>
                    )}
                  </SubPanel>
                  )}
                </div>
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
          description="Send a message and I will get back to you."
          data={data}
          preview={preview}
          eyebrow={`${next()} · Contact`}
          eyebrowClassName="font-mono text-[11px] uppercase tracking-[0.22em] text-accent"
          headingClassName="mt-2 font-heading text-3xl font-semibold tracking-tight text-ink"
        />
      </div>
    ),
  };

  return (
    <div className="-mx-5 -my-8 bg-bg px-5 py-8 font-body text-ink sm:-mx-8 sm:-my-10 sm:px-8 sm:py-10">
      {/* Terminal strip */}
      <div className="flex animate-fade-up flex-wrap items-center gap-x-4 gap-y-1 rounded-xl border border-line bg-surface px-4 py-2.5 font-mono text-xs text-muted shadow-card">
        <span className="text-accent">$</span>
        <span>whoami</span>
        <span aria-hidden className="text-faint">|</span>
        <span className="min-w-0 break-all text-ink">@{data.username}</span>
      </div>
      {resolveOrder(data).map((key) => (
        <Reveal key={key}>{blocks[key]()}</Reveal>
      ))}
    </div>
  );
}
