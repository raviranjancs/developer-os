import type { ReactNode } from "react";
import {
  ArrowUpRight,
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
  PublicProject,
  PublicSkill,
  PublicSocialLink,
} from "@/lib/api";
import { ContactForm } from "@/components/showcase/contact-form";

/**
 * Shared building blocks for the Phase 5 template component sets.
 *
 * Templates are trusted React components only — user content is always
 * rendered as text (never HTML, never executed), and only http(s) URLs
 * become links. Each template composes these pieces into a visibly
 * distinct layout; empty sections are hidden by the templates.
 */

/* ---------------------------------------------------------------- helpers */

/** Only http(s) URLs become links; anything else is dropped, never rendered raw. */
export function safeUrl(url: string | null | undefined): string | null {
  if (!url) return null;
  const trimmed = url.trim();
  return /^https?:\/\//i.test(trimmed) ? trimmed : null;
}

/**
 * Image sources additionally allow data:image/ URIs — uploaded profile
 * pictures are stored that way (Phase 13 avatar upload). Never use this
 * for links: only for <img src>.
 */
export function safeImageUrl(url: string | null | undefined): string | null {
  if (!url) return null;
  const trimmed = url.trim();
  return /^https?:\/\//i.test(trimmed) || /^data:image\//i.test(trimmed) ? trimmed : null;
}

const MONTHS = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];

/** Format an ISO LocalDate (yyyy-MM-dd) as "Jan 2024" without TZ shifting. */
export function formatMonthYear(date: string | null | undefined): string | null {
  if (!date) return null;
  const match = /^(\d{4})-(\d{2})/.exec(date);
  if (!match) return null;
  const month = MONTHS[Number(match[2]) - 1];
  return month ? `${month} ${match[1]}` : match[1];
}

export function dateRange(
  start: string | null | undefined,
  end: string | null | undefined,
  current?: boolean,
): string | null {
  const from = formatMonthYear(start);
  const to = current ? "Present" : formatMonthYear(end);
  if (from && to) return `${from} — ${to}`;
  return from ?? to;
}

export function byDisplayOrder<T extends { displayOrder: number }>(items: T[]): T[] {
  return [...items].sort((a, b) => a.displayOrder - b.displayOrder);
}

export function featuredFirst<T extends { displayOrder: number; featured: boolean }>(
  items: T[],
): T[] {
  return [...items].sort(
    (a, b) => Number(b.featured) - Number(a.featured) || a.displayOrder - b.displayOrder,
  );
}

export function initials(name: string): string {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() ?? "")
    .join("");
}

export function displayName(data: PublicPortfolio): string {
  return data.profile.fullName?.trim() || data.username;
}

export function clampProficiency(skill: PublicSkill): number {
  return Math.max(0, Math.min(100, Math.round(skill.proficiency ?? 0)));
}

export function groupSkills(data: PublicPortfolio): [string, PublicSkill[]][] {
  const groups = new Map<string, PublicSkill[]>();
  for (const skill of byDisplayOrder(data.skills)) {
    const category = skill.category?.trim() || "More";
    groups.set(category, [...(groups.get(category) ?? []), skill]);
  }
  return [...groups.entries()];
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

/* ----------------------------------------------------------------- pieces */

export function Avatar({
  data,
  className = "h-24 w-24 rounded-full text-3xl",
}: {
  data: PublicPortfolio;
  className?: string;
}) {
  const name = displayName(data);
  const avatar = safeImageUrl(data.profile.avatarUrl);
  if (avatar) {
    return (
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
        className={`shrink-0 border border-line object-cover ${className}`}
      />
    );
  }
  return (
    <div
      aria-hidden
      className={`flex shrink-0 items-center justify-center border border-line bg-accent-soft font-serif text-accent ${className}`}
    >
      {initials(name) || "S"}
    </div>
  );
}

export function AvailableBadge({ data }: { data: PublicPortfolio }) {
  if (!data.profile.availableForHire) return null;
  return (
    <span className="inline-flex items-center gap-1.5 rounded-full border border-success/40 bg-success/10 px-2.5 py-1 text-xs font-semibold text-success">
      <span className="h-1.5 w-1.5 rounded-full bg-success" aria-hidden />
      Available for hire
    </span>
  );
}

/** Location / public email / availability line. */
export function MetaLine({
  data,
  className = "flex flex-wrap items-center gap-x-5 gap-y-2.5 text-sm text-muted",
}: {
  data: PublicPortfolio;
  className?: string;
}) {
  const { profile } = data;
  if (!profile.availableForHire && !profile.location && !profile.email) return null;
  return (
    <div className={className}>
      <AvailableBadge data={data} />
      {profile.location && (
        <span className="inline-flex min-w-0 items-center gap-1.5 break-words">
          <MapPin size={15} aria-hidden className="shrink-0 text-faint" />
          {profile.location}
        </span>
      )}
      {profile.email && (
        <a
          href={`mailto:${profile.email}`}
          className="inline-flex min-w-0 items-center gap-1.5 break-all transition hover:text-ink"
        >
          <Mail size={15} aria-hidden className="shrink-0 text-faint" />
          {profile.email}
        </a>
      )}
    </div>
  );
}

export function SocialLinks({
  data,
  variant = "icon",
}: {
  data: PublicPortfolio;
  variant?: "icon" | "text" | "mono";
}) {
  const socials = byDisplayOrder(data.socialLinks).filter((s) => safeUrl(s.url));
  if (socials.length === 0) return null;
  if (variant === "icon") {
    return (
      <ul className="flex flex-wrap items-center gap-2" aria-label="Social links">
        {socials.map((link) => {
          const Icon = socialIcon(link);
          const label = link.handle ? `${link.platform}: ${link.handle}` : link.platform;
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
    );
  }
  return (
    <ul
      className={`flex flex-wrap items-center gap-x-5 gap-y-2 ${
        variant === "mono" ? "font-mono text-xs uppercase tracking-wider" : "text-sm"
      }`}
      aria-label="Social links"
    >
      {socials.map((link) => (
        <li key={`${link.platform}-${link.url}`}>
          <a
            href={safeUrl(link.url) ?? undefined}
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex min-w-0 items-center gap-1 break-all font-medium text-muted transition hover:text-accent"
          >
            {link.handle ? `${link.platform} · ${link.handle}` : link.platform}
            <span className="sr-only">(opens in a new tab)</span>
            <ArrowUpRight size={13} aria-hidden />
          </a>
        </li>
      ))}
    </ul>
  );
}

export function ResumeLink({
  data,
  className = "btn-ghost",
}: {
  data: PublicPortfolio;
  className?: string;
}) {
  // Phase 17: like the legacy Resume button, this opens the
  // auto-generated resume (published snapshot) — always available,
  // no external PDF URL required. The external PDF, if set, is linked
  // from the resume page itself.
  return (
    <a href={`/u/${data.username}/resume`} className={className}>
      <FileDown size={15} aria-hidden /> Resume
    </a>
  );
}

export function FeaturedBadge() {
  return (
    <span className="badge border-accent/40 bg-accent-soft text-accent">
      <Star size={10} aria-hidden /> Featured
    </span>
  );
}

export function ExternalLink({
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

/** Live demo / source links for a project. */
export function ProjectLinks({ project }: { project: PublicProject }) {
  const live = safeUrl(project.liveDemoUrl);
  const repo = safeUrl(project.githubRepoUrl);
  if (!live && !repo) return null;
  return (
    <>
      {live && <ExternalLink href={live}>Live demo</ExternalLink>}
      {repo && (
        <ExternalLink href={repo}>
          <Github size={14} aria-hidden /> Source
        </ExternalLink>
      )}
    </>
  );
}

export function SkillBar({ skill, barClassName = "h-1.5" }: { skill: PublicSkill; barClassName?: string }) {
  const proficiency = clampProficiency(skill);
  if (proficiency === 0) return null;
  return (
    <div
      className={`overflow-hidden rounded-full bg-line ${barClassName}`}
      role="progressbar"
      aria-valuenow={proficiency}
      aria-valuemin={0}
      aria-valuemax={100}
      aria-label={`${skill.name} proficiency`}
    >
      <div className="h-full rounded-full bg-accent" style={{ width: `${proficiency}%` }} />
    </div>
  );
}

/** Experience detail rows (Responsibilities / Technologies / Achievements). */
export function ExperienceDetails({
  job,
  className = "mt-3 max-w-prose text-sm leading-relaxed text-muted",
}: {
  job: PublicPortfolio["experiences"][number];
  className?: string;
}) {
  const details = [
    ["Responsibilities", job.responsibilities],
    ["Technologies", job.technologies],
    ["Achievements", job.achievements],
  ] as const;
  return (
    <>
      {details
        .filter(([, value]) => value)
        .map(([label, value]) => (
          <p key={label} className={className}>
            <span className="font-semibold text-ink">{label}: </span>
            <span className="whitespace-pre-line">{value}</span>
          </p>
        ))}
    </>
  );
}

/**
 * Contact section of the clone public panel. In preview mode the form is
 * replaced with a note — a draft must not accept messages.
 * `formClassName` lets a template restyle the reused form (e.g. square
 * corners for Technical Engineer) without forking the component.
 */
export function ContactSection({
  data,
  preview,
  heading,
  description,
  eyebrow = "Contact",
  headingClassName = "mt-2 font-serif text-3xl tracking-tight sm:text-4xl",
  eyebrowClassName = "eyebrow",
  formClassName = "",
  centered = false,
}: {
  data: PublicPortfolio;
  preview: boolean;
  heading?: string;
  /** Phase 18: legacy oneaios contact copy override. */
  description?: string;
  eyebrow?: string;
  headingClassName?: string;
  eyebrowClassName?: string;
  formClassName?: string;
  centered?: boolean;
}) {
  const name = displayName(data);
  const firstName = name.split(/\s+/)[0];
  return (
    <section id="contact" aria-labelledby="contact-heading" className="scroll-mt-24">
      <div className={centered ? "text-center" : ""}>
        <p className={eyebrowClassName}>{eyebrow}</p>
        <h2 id="contact-heading" className={headingClassName}>
          {heading ?? `Work with ${firstName}`}
        </h2>
        <p
          className={`mt-3 max-w-prose text-sm leading-relaxed text-muted ${
            centered ? "mx-auto" : ""
          }`}
        >
{description ?? (
            <>
              A role, a project, or a question about the work above — send a note and
              it lands in {name}&rsquo;s private inbox.
            </>
          )}
        </p>
      </div>
      <div className={`mt-8 max-w-3xl ${centered ? "mx-auto" : ""} ${formClassName}`}>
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
          <ContactForm username={data.username} ownerName={name} />
        )}
      </div>
    </section>
  );
}
