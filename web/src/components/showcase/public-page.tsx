import type { ReactNode } from "react";
import {
  ArrowUpRight,
  Award,
  BadgeCheck,
  FileDown,
  Github,
  Globe,
  Link2,
  Linkedin,
  Mail,
  MapPin,
  Sparkles,
  Star,
  Twitter,
  type LucideIcon,
} from "lucide-react";
import type {
  PublicPortfolio,
  PublicSkill,
  PublicSocialLink,
} from "@/lib/api";
import { ContactForm } from "./contact-form";
import { ModuleSections } from "@/components/templates/module-sections";

/**
 * Showcase Template #1 renderer (Phase 4).
 *
 * Shared by the public /u/{username} page (Server Component, published
 * snapshot) and the dashboard draft preview (client, preview payload) so
 * the two can never drift apart. In preview mode the contact form is
 * replaced with a note — a draft must not accept messages.
 */

/* ---------------------------------------------------------------- helpers */

/** Only http(s) URLs become links; anything else is dropped, never rendered raw. */
function safeUrl(url: string | null | undefined): string | null {
  if (!url) return null;
  const trimmed = url.trim();
  return /^https?:\/\//i.test(trimmed) ? trimmed : null;
}

/** Avatar <img> sources also allow data:image/ (uploaded profile pictures). */
function safeImageUrl(url: string | null | undefined): string | null {
  if (!url) return null;
  const trimmed = url.trim();
  return /^https?:\/\//i.test(trimmed) || /^data:image\//i.test(trimmed) ? trimmed : null;
}

const MONTHS = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];

/** Format an ISO LocalDate (yyyy-MM-dd) as "Jan 2024" without TZ shifting. */
function formatMonthYear(date: string | null | undefined): string | null {
  if (!date) return null;
  const match = /^(\d{4})-(\d{2})/.exec(date);
  if (!match) return null;
  const month = MONTHS[Number(match[2]) - 1];
  return month ? `${month} ${match[1]}` : match[1];
}

function dateRange(
  start: string | null | undefined,
  end: string | null | undefined,
  current?: boolean,
): string | null {
  const from = formatMonthYear(start);
  const to = current ? "Present" : formatMonthYear(end);
  if (from && to) return `${from} — ${to}`;
  return from ?? to;
}

function byDisplayOrder<T extends { displayOrder: number }>(items: T[]): T[] {
  return [...items].sort((a, b) => a.displayOrder - b.displayOrder);
}

function featuredFirst<T extends { displayOrder: number; featured: boolean }>(items: T[]): T[] {
  return [...items].sort(
    (a, b) => Number(b.featured) - Number(a.featured) || a.displayOrder - b.displayOrder,
  );
}

function initials(name: string): string {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() ?? "")
    .join("");
}

function socialIcon(link: PublicSocialLink): LucideIcon {
  const key = `${link.iconKey ?? ""} ${link.platform}`.toLowerCase();
  if (key.includes("github")) return Github;
  if (key.includes("linkedin")) return Linkedin;
  if (key.includes("twitter") || /(^|\s)x(\s|$)/.test(key)) return Twitter;
  if (key.includes("mail") || key.includes("email")) return Mail;
  if (key.includes("web") || key.includes("site") || key.includes("blog")) return Globe;
  return Link2;
}

function Section({
  id,
  eyebrow,
  title,
  children,
}: {
  id: string;
  eyebrow: string;
  title: string;
  children: ReactNode;
}) {
  return (
    <section aria-labelledby={`${id}-heading`} className="scroll-mt-24">
      <p className="eyebrow">{eyebrow}</p>
      <h2
        id={`${id}-heading`}
        className="mt-2 font-serif text-3xl tracking-tight sm:text-4xl"
      >
        {title}
      </h2>
      <div className="mt-8">{children}</div>
    </section>
  );
}

function ExternalLink({
  href,
  children,
  className = "",
}: {
  href: string;
  children: ReactNode;
  className?: string;
}) {
  return (
    <a
      href={href}
      target="_blank"
      rel="noopener noreferrer"
      className={`inline-flex items-center gap-1 text-sm font-semibold text-accent transition hover:brightness-110 ${className}`}
    >
      {children}
      <span className="sr-only">(opens in a new tab)</span>
      <ArrowUpRight size={14} aria-hidden />
    </a>
  );
}

function FeaturedBadge() {
  return (
    <span className="badge border-accent/40 bg-accent-soft text-accent">
      <Star size={10} aria-hidden /> Featured
    </span>
  );
}

/* ------------------------------------------------------------------- hero */

function Hero({ data, preview }: { data: PublicPortfolio; preview: boolean }) {
  const { profile } = data;
  const name = profile.fullName?.trim() || data.username;
  const avatar = safeImageUrl(profile.avatarUrl);
  const socials = byDisplayOrder(data.socialLinks).filter((s) => safeUrl(s.url));

  return (
    <header className="pt-4 sm:pt-10">
      <p className="eyebrow">
        @{data.username} · Showcase{preview ? " · Draft preview" : ""}
      </p>
      <div className="mt-7 flex flex-col gap-7 sm:flex-row sm:items-center">
        {avatar ? (
          // Plain <img>: avatar hosts are user-supplied, so next/image remote
          // patterns cannot be allow-listed ahead of time.
          // eslint-disable-next-line @next/next/no-img-element
          <img
            src={avatar}
            alt={`Portrait of ${name}`}
            width={112}
            height={112}
            decoding="async"
            fetchPriority="high"
            className="h-28 w-28 shrink-0 rounded-full border border-line object-cover shadow-card"
          />
        ) : (
          <div
            aria-hidden
            className="flex h-28 w-28 shrink-0 items-center justify-center rounded-full border border-line bg-accent-soft font-serif text-4xl text-accent shadow-card"
          >
            {initials(name) || "S"}
          </div>
        )}
        <div className="min-w-0">
          <h1 className="font-serif text-5xl leading-[1.05] tracking-tight sm:text-6xl">
            {name}
          </h1>
          {profile.headline && (
            <p className="mt-3 font-serif text-2xl italic leading-snug text-accent">
              {profile.headline}
            </p>
          )}
        </div>
      </div>

      {profile.bio && (
        <p className="mt-8 max-w-2xl whitespace-pre-line text-base leading-relaxed text-muted sm:text-lg">
          {profile.bio}
        </p>
      )}

      <div className="mt-7 flex flex-wrap items-center gap-x-5 gap-y-2.5 text-sm text-muted">
        {profile.availableForHire && (
          <span className="inline-flex items-center gap-1.5 rounded-full border border-success/40 bg-success/10 px-2.5 py-1 text-xs font-semibold text-success">
            <span className="h-1.5 w-1.5 rounded-full bg-success" aria-hidden />
            Available for hire
          </span>
        )}
        {profile.location && (
          <span className="inline-flex items-center gap-1.5">
            <MapPin size={15} aria-hidden className="text-faint" />
            {profile.location}
          </span>
        )}
        {profile.email && (
          <a
            href={`mailto:${profile.email}`}
            className="inline-flex items-center gap-1.5 transition hover:text-ink"
          >
            <Mail size={15} aria-hidden className="text-faint" />
            {profile.email}
          </a>
        )}
      </div>

      {(socials.length > 0 || !preview) && (
        <div className="mt-8 flex flex-wrap items-center gap-3">
          {!preview && (
            <a href="#contact" className="btn-primary px-5 py-2.5">
              <Mail size={15} aria-hidden /> Get in touch
            </a>
          )}
          <a
            href={preview ? "/dashboard/resume" : `/u/${data.username}/resume`}
            className="btn-ghost"
          >
            <FileDown size={15} aria-hidden /> Resume
          </a>
          {socials.length > 0 && (
            <ul className="flex flex-wrap items-center gap-2" aria-label="Social links">
              {socials.map((link) => {
                const Icon = socialIcon(link);
                const label = link.handle
                  ? `${link.platform}: ${link.handle}`
                  : link.platform;
                return (
                  <li key={`${link.platform}-${link.url}`}>
                    <a
                      href={safeUrl(link.url) ?? undefined}
                      target="_blank"
                      rel="noopener noreferrer"
                      aria-label={`${label} (opens in a new tab)`}
                      title={label}
                      className="inline-flex h-10 w-10 items-center justify-center rounded border border-line bg-surface text-muted transition hover:border-accent/50 hover:text-accent"
                    >
                      <Icon size={17} aria-hidden />
                    </a>
                  </li>
                );
              })}
            </ul>
          )}
        </div>
      )}
    </header>
  );
}

/* --------------------------------------------------------------- sections */

function Projects({ data }: { data: PublicPortfolio }) {
  if (data.projects.length === 0) return null;
  return (
    <Section id="projects" eyebrow="Selected work" title="Projects">
      <ul className="grid gap-5 sm:grid-cols-2">
        {featuredFirst(data.projects).map((project) => {
          const image = safeUrl(project.featuredImageUrl);
          const live = safeUrl(project.liveDemoUrl);
          const repo = safeUrl(project.githubRepoUrl);
          return (
            <li
              key={project.slug ?? project.title}
              className={`card flex flex-col overflow-hidden ${
                project.featured ? "border-accent/40" : ""
              }`}
            >
              {image && (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={image}
                  alt={`Featured image for ${project.title}`}
                  loading="lazy"
                  decoding="async"
                  width={1280}
                  height={720}
                  className="aspect-video w-full border-b border-line object-cover"
                />
              )}
              <div className="flex flex-1 flex-col p-6">
                <div className="flex flex-wrap items-center gap-2">
                  {project.category && <span className="badge">{project.category}</span>}
                  {project.featured && <FeaturedBadge />}
                </div>
                <h3 className="mt-3 font-serif text-2xl leading-tight tracking-tight">
                  {project.title}
                </h3>
                {project.shortSummary && (
                  <p className="mt-2 text-sm leading-relaxed text-muted">
                    {project.shortSummary}
                  </p>
                )}
                {project.fullDescription && (
                  <p className="mt-3 whitespace-pre-line text-sm leading-relaxed text-muted">
                    {project.fullDescription}
                  </p>
                )}
                {(live || repo) && (
                  <div className="mt-auto flex flex-wrap gap-x-5 gap-y-2 pt-5">
                    {live && <ExternalLink href={live}>Live demo</ExternalLink>}
                    {repo && (
                      <ExternalLink href={repo}>
                        <Github size={14} aria-hidden /> Source
                      </ExternalLink>
                    )}
                  </div>
                )}
              </div>
            </li>
          );
        })}
      </ul>
    </Section>
  );
}

function Experience({ data }: { data: PublicPortfolio }) {
  if (data.experiences.length === 0) return null;
  return (
    <Section id="experience" eyebrow="Career" title="Experience">
      <ol className="space-y-0">
        {byDisplayOrder(data.experiences).map((job, index) => {
          const range = dateRange(job.startDate, job.endDate, job.current);
          const meta = [range, job.employmentType, job.location].filter(Boolean).join(" · ");
          const details = [
            ["Responsibilities", job.responsibilities],
            ["Technologies", job.technologies],
            ["Achievements", job.achievements],
          ] as const;
          return (
            <li
              key={`${job.company}-${job.role}-${index}`}
              className="relative border-l border-line pb-10 pl-6 last:pb-0 sm:pl-8"
            >
              <span
                aria-hidden
                className="absolute -left-[5px] top-2 h-2.5 w-2.5 rounded-full border-2 border-bg bg-accent"
              />
              <h3 className="font-serif text-2xl leading-tight tracking-tight">
                {job.role}
                <span className="text-muted"> · </span>
                <span className="text-accent">{job.company}</span>
              </h3>
              {meta && (
                <p className="mt-1.5 font-mono text-[11px] uppercase tracking-wider text-faint">
                  {meta}
                </p>
              )}
              {job.description && (
                <p className="mt-3 max-w-2xl whitespace-pre-line text-sm leading-relaxed text-muted">
                  {job.description}
                </p>
              )}
              {details
                .filter(([, value]) => value)
                .map(([label, value]) => (
                  <p key={label} className="mt-3 max-w-2xl text-sm leading-relaxed text-muted">
                    <span className="font-semibold text-ink">{label}: </span>
                    <span className="whitespace-pre-line">{value}</span>
                  </p>
                ))}
            </li>
          );
        })}
      </ol>
    </Section>
  );
}

function Education({ data }: { data: PublicPortfolio }) {
  if (data.education.length === 0) return null;
  return (
    <Section id="education" eyebrow="Study" title="Education">
      <ul className="grid gap-5 sm:grid-cols-2">
        {byDisplayOrder(data.education).map((edu, index) => {
          const range = dateRange(edu.startDate, edu.endDate);
          const degree = [edu.degree, edu.field].filter(Boolean).join(", ");
          return (
            <li key={`${edu.institution}-${index}`} className="card p-6">
              <h3 className="font-serif text-2xl leading-tight tracking-tight">
                {edu.institution}
              </h3>
              {degree && <p className="mt-1.5 text-sm font-medium text-accent">{degree}</p>}
              {(range || edu.grade) && (
                <p className="mt-2 font-mono text-[11px] uppercase tracking-wider text-faint">
                  {[range, edu.grade].filter(Boolean).join(" · ")}
                </p>
              )}
              {edu.description && (
                <p className="mt-3 whitespace-pre-line text-sm leading-relaxed text-muted">
                  {edu.description}
                </p>
              )}
            </li>
          );
        })}
      </ul>
    </Section>
  );
}

function SkillRow({ skill }: { skill: PublicSkill }) {
  const proficiency = Math.max(0, Math.min(100, Math.round(skill.proficiency ?? 0)));
  const years =
    skill.yearsExperience != null && skill.yearsExperience > 0
      ? `${skill.yearsExperience} yr${skill.yearsExperience === 1 ? "" : "s"}`
      : null;
  return (
    <li>
      <div className="flex items-baseline justify-between gap-3">
        <p className="flex items-center gap-1.5 text-sm font-semibold">
          {skill.name}
          {skill.featured && <span role="img" aria-label="Featured skill" className="inline-flex shrink-0"><Star size={12} aria-hidden className="text-accent" /></span>}
        </p>
        <p className="font-mono text-[11px] uppercase tracking-wider text-faint">
          {[years, proficiency > 0 ? `${proficiency}%` : null].filter(Boolean).join(" · ")}
        </p>
      </div>
      {skill.description && (
        <p className="mt-1 text-sm leading-relaxed text-muted">{skill.description}</p>
      )}
      {proficiency > 0 && (
        <div
          className="mt-2 h-1.5 overflow-hidden rounded-full bg-line"
          role="progressbar"
          aria-valuenow={proficiency}
          aria-valuemin={0}
          aria-valuemax={100}
          aria-label={`${skill.name} proficiency`}
        >
          <div className="h-full rounded-full bg-accent" style={{ width: `${proficiency}%` }} />
        </div>
      )}
    </li>
  );
}

function Skills({ data }: { data: PublicPortfolio }) {
  if (data.skills.length === 0) return null;
  const groups = new Map<string, PublicSkill[]>();
  for (const skill of byDisplayOrder(data.skills)) {
    const category = skill.category?.trim() || "More";
    groups.set(category, [...(groups.get(category) ?? []), skill]);
  }
  return (
    <Section id="skills" eyebrow="Craft" title="Skills">
      <div className="grid gap-x-10 gap-y-9 sm:grid-cols-2">
        {[...groups.entries()].map(([category, skills]) => (
          <div key={category}>
            <h3 className="font-mono text-[11px] font-medium uppercase tracking-[0.18em] text-faint">
              {category}
            </h3>
            <ul className="mt-4 space-y-5">
              {skills.map((skill) => (
                <SkillRow key={`${category}-${skill.name}`} skill={skill} />
              ))}
            </ul>
          </div>
        ))}
      </div>
    </Section>
  );
}

function Achievements({ data }: { data: PublicPortfolio }) {
  if (data.achievements.length === 0) return null;
  return (
    <Section id="achievements" eyebrow="Recognition" title="Achievements">
      <ul className="grid gap-5 sm:grid-cols-2">
        {featuredFirst(data.achievements).map((item, index) => {
          const proof = safeUrl(item.proofUrl);
          const certificate = safeUrl(item.certificate);
          const meta = [item.organization, formatMonthYear(item.date)]
            .filter(Boolean)
            .join(" · ");
          return (
            <li key={`${item.title}-${index}`} className="card p-6">
              <div className="flex flex-wrap items-center gap-2">
                <Award size={16} aria-hidden className="text-accent" />
                {item.category && <span className="badge">{item.category}</span>}
                {item.featured && <FeaturedBadge />}
              </div>
              <h3 className="mt-3 font-serif text-2xl leading-tight tracking-tight">
                {item.title}
              </h3>
              {meta && (
                <p className="mt-1.5 font-mono text-[11px] uppercase tracking-wider text-faint">
                  {meta}
                </p>
              )}
              {item.description && (
                <p className="mt-3 whitespace-pre-line text-sm leading-relaxed text-muted">
                  {item.description}
                </p>
              )}
              {(proof || certificate) && (
                <div className="mt-4 flex flex-wrap gap-x-5 gap-y-2">
                  {proof && <ExternalLink href={proof}>Proof</ExternalLink>}
                  {certificate && <ExternalLink href={certificate}>Certificate</ExternalLink>}
                </div>
              )}
              {item.certificate && !certificate && (
                <p className="mt-3 text-sm text-muted">{item.certificate}</p>
              )}
            </li>
          );
        })}
      </ul>
    </Section>
  );
}

function Certifications({ data }: { data: PublicPortfolio }) {
  if (data.certifications.length === 0) return null;
  return (
    <Section id="certifications" eyebrow="Credentials" title="Certifications">
      <ul className="grid gap-5 sm:grid-cols-2">
        {featuredFirst(data.certifications).map((cert, index) => {
          const credential = safeUrl(cert.credentialUrl);
          const issued = formatMonthYear(cert.issueDate);
          const expires = formatMonthYear(cert.expiryDate);
          const meta = [
            cert.issuer,
            issued ? `Issued ${issued}` : null,
            expires ? `Expires ${expires}` : null,
          ]
            .filter(Boolean)
            .join(" · ");
          return (
            <li key={`${cert.title}-${index}`} className="card p-6">
              <div className="flex flex-wrap items-center gap-2">
                <BadgeCheck size={16} aria-hidden className="text-accent" />
                {cert.featured && <FeaturedBadge />}
              </div>
              <h3 className="mt-3 font-serif text-2xl leading-tight tracking-tight">
                {cert.title}
              </h3>
              {meta && (
                <p className="mt-1.5 font-mono text-[11px] uppercase tracking-wider text-faint">
                  {meta}
                </p>
              )}
              {credential && (
                <div className="mt-4">
                  <ExternalLink href={credential}>Verify credential</ExternalLink>
                </div>
              )}
            </li>
          );
        })}
      </ul>
    </Section>
  );
}

function Contact({ data, preview }: { data: PublicPortfolio; preview: boolean }) {
  const name = data.profile.fullName?.trim() || data.username;
  return (
    <section id="contact" aria-labelledby="contact-heading" className="scroll-mt-24">
      <p className="eyebrow">Contact</p>
      <h2 id="contact-heading" className="mt-2 font-serif text-3xl tracking-tight sm:text-4xl">
        Work with {name.split(/\s+/)[0]}
      </h2>
      <p className="mt-3 max-w-xl text-sm leading-relaxed text-muted">
        A role, a project, or a question about the work above — send a note and
        it lands in {name}&rsquo;s private inbox.
      </p>
      <div className="mt-8 max-w-2xl">
        {preview ? (
          <div className="rounded-xl border border-dashed border-line p-6 text-sm leading-relaxed text-muted">
            <p className="flex items-center gap-2 font-semibold text-ink">
              <Sparkles size={15} aria-hidden className="text-accent" />
              Contact form appears here once published
            </p>
            <p className="mt-1.5">
              Visitors will be able to message you from this page; inquiries
              arrive in your dashboard Inbox. Drafts never accept messages.
            </p>
          </div>
        ) : (
          <ContactForm username={data.username} ownerName={name} portfolioSlug={data.portfolioSlug} />
        )}
      </div>
    </section>
  );
}

/* ------------------------------------------------------------------ page */

export function ShowcasePage({
  data,
  preview = false,
}: {
  data: PublicPortfolio;
  preview?: boolean;
}) {
  return (
    <div className="space-y-20 pb-4">
      <Hero data={data} preview={preview} />
      <Projects data={data} />
      <Experience data={data} />
      <Skills data={data} />
      <Education data={data} />
      <Achievements data={data} />
      <Certifications data={data} />
      {/* Phase 10 modules; each section omitted when the snapshot has none. */}
      <ModuleSections data={data} variant="showcase" />
      <Contact data={data} preview={preview} />
    </div>
  );
}
