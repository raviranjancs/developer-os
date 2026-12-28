import type { ReactNode } from "react";
import { Award, BadgeCheck, Mail, Star } from "lucide-react";
import type { PublicPortfolio } from "@/lib/api";
import {
  Avatar,
  ContactSection,
  ExperienceDetails,
  ExternalLink,
  ProjectLinks,
  ResumeLink,
  SkillBar,
  SocialLinks,
  byDisplayOrder,
  clampProficiency,
  dateRange,
  displayName,
  featuredFirst,
  formatMonthYear,
  safeUrl,
} from "./shared";

/**
 * Technical Engineer (premium) — dense, telemetry-minded: mono labels,
 * metadata grids, square corners, and skill proficiency readouts.
 */

function Section({
  id,
  index,
  title,
  count,
  children,
}: {
  id: string;
  index: string;
  title: string;
  count: number;
  children: ReactNode;
}) {
  return (
    <section aria-labelledby={`${id}-heading`} className="scroll-mt-24">
      <div className="flex items-center gap-3">
        <h2
          id={`${id}-heading`}
          className="font-mono text-sm font-semibold uppercase tracking-[0.18em]"
        >
          <span className="text-accent">[{index}]</span> {title}
        </h2>
        <span aria-hidden className="h-px flex-1 bg-line" />
        <span className="font-mono text-[11px] text-faint">
          {String(count).padStart(2, "0")} entries
        </span>
      </div>
      <div className="mt-6">{children}</div>
    </section>
  );
}

function TelemetryRow({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex items-baseline justify-between gap-4 border-b border-line/70 py-2 last:border-b-0">
      <dt className="font-mono text-[11px] uppercase tracking-[0.18em] text-faint">{label}</dt>
      <dd className="text-right font-mono text-xs font-medium">{value}</dd>
    </div>
  );
}

export function TechnicalEngineerTemplate({
  data,
  preview = false,
}: {
  data: PublicPortfolio;
  preview?: boolean;
}) {
  const { profile } = data;
  const name = displayName(data);
  let sectionIndex = 0;
  const nextIndex = () => String(++sectionIndex).padStart(2, "0");

  return (
    <div data-template="technical-engineer" className="space-y-14 pb-4">
      {/* ------------------------------------------------------------- hero */}
      <header className="border border-line bg-surface">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-line px-5 py-2.5 font-mono text-[11px] uppercase tracking-[0.18em] text-faint">
          <span>
            profile<span className="text-accent">://</span>
            {data.username}
          </span>
          <span>{preview ? "status: draft-preview" : "status: published"}</span>
        </div>
        <div className="grid gap-8 px-5 py-7 sm:px-7 lg:grid-cols-[1fr_280px]">
          <div className="min-w-0">
            <div className="flex items-start gap-5">
              <Avatar data={data} className="h-20 w-20 rounded-none font-mono text-2xl" />
              <div className="min-w-0">
                <h1 className="text-4xl font-bold uppercase leading-none tracking-tight sm:text-5xl">
                  {name}
                </h1>
                {profile.headline && (
                  <p className="mt-3 font-mono text-sm text-accent">{profile.headline}</p>
                )}
              </div>
            </div>
            {profile.bio && (
              <p className="mt-6 max-w-2xl whitespace-pre-line text-sm leading-relaxed text-muted">
                {profile.bio}
              </p>
            )}
            <div className="mt-6 space-y-5">
              <SocialLinks data={data} variant="mono" />
              <div className="flex flex-wrap items-center gap-3">
                {!preview && (
                  <a href="#contact" className="btn-primary rounded-none px-5 py-2.5 font-mono text-xs uppercase tracking-wider">
                    <Mail size={15} aria-hidden /> Open channel
                  </a>
                )}
                <ResumeLink
                  data={data}
                  className="btn-ghost rounded-none font-mono text-xs uppercase tracking-wider"
                />
              </div>
            </div>
          </div>
          <dl aria-label="Profile metadata" className="h-fit border border-line bg-bg px-4 py-2">
            <TelemetryRow label="User" value={`@${data.username}`} />
            {profile.location && <TelemetryRow label="Location" value={profile.location} />}
            {profile.email && <TelemetryRow label="Email" value={profile.email} />}
            <TelemetryRow
              label="Availability"
              value={profile.availableForHire ? "available_for_hire" : "not_listed"}
            />
            <TelemetryRow label="Projects" value={String(data.projects.length).padStart(2, "0")} />
            <TelemetryRow label="Skills" value={String(data.skills.length).padStart(2, "0")} />
            <TelemetryRow
              label="Experience"
              value={String(data.experiences.length).padStart(2, "0")}
            />
          </dl>
        </div>
      </header>

      {/* --------------------------------------------------------- projects */}
      {data.projects.length > 0 && (
        <Section id="projects" index={nextIndex()} title="Projects" count={data.projects.length}>
          <ul className="grid gap-4 sm:grid-cols-2">
            {featuredFirst(data.projects).map((project, i) => (
              <li
                key={project.slug ?? project.title}
                className={`flex flex-col border bg-surface ${
                  project.featured ? "border-accent/60" : "border-line"
                }`}
              >
                <div className="flex items-center justify-between gap-3 border-b border-line px-4 py-2 font-mono text-[11px] uppercase tracking-wider text-faint">
                  <span>
                    prj-{String(i + 1).padStart(2, "0")}
                    {project.category ? ` · ${project.category}` : ""}
                  </span>
                  {project.featured && (
                    <span className="inline-flex items-center gap-1 text-accent">
                      <Star size={11} aria-hidden /> featured
                    </span>
                  )}
                </div>
                {safeUrl(project.featuredImageUrl) && (
                  // eslint-disable-next-line @next/next/no-img-element
                  <img
                    src={safeUrl(project.featuredImageUrl) ?? undefined}
                    alt={`Featured image for ${project.title}`}
                    loading="lazy"
                  decoding="async"
                  width={1280}
                  height={720}
                    className="aspect-video w-full border-b border-line object-cover"
                  />
                )}
                <div className="flex flex-1 flex-col p-4">
                  <h3 className="text-lg font-bold leading-tight tracking-tight">{project.title}</h3>
                  {project.shortSummary && (
                    <p className="mt-2 text-[13px] leading-relaxed text-muted">
                      {project.shortSummary}
                    </p>
                  )}
                  {project.fullDescription && (
                    <p className="mt-2 whitespace-pre-line text-[13px] leading-relaxed text-muted">
                      {project.fullDescription}
                    </p>
                  )}
                  <div className="mt-auto flex flex-wrap gap-x-5 gap-y-2 pt-4 font-mono text-xs uppercase tracking-wider">
                    <ProjectLinks project={project} />
                  </div>
                </div>
              </li>
            ))}
          </ul>
        </Section>
      )}

      {/* ----------------------------------------------------------- skills */}
      {data.skills.length > 0 && (
        <Section id="skills" index={nextIndex()} title="Skills" count={data.skills.length}>
          <ul className="grid gap-px border border-line bg-line sm:grid-cols-2 lg:grid-cols-3">
            {featuredFirst(data.skills).map((skill) => {
              const proficiency = clampProficiency(skill);
              return (
                <li key={`${skill.category}-${skill.name}`} className="bg-surface p-4">
                  <div className="flex items-baseline justify-between gap-3">
                    <h3 className="text-sm font-bold tracking-tight">
                      {skill.name}
                      {skill.featured && (
                        <span role="img" aria-label="Featured skill" className="inline-flex shrink-0"><Star size={11} aria-hidden className="ml-1.5 inline text-accent" /></span>
                      )}
                    </h3>
                    <span className="font-mono text-xs font-semibold text-accent">
                      {proficiency > 0 ? `${proficiency}%` : "—"}
                    </span>
                  </div>
                  <p className="mt-1 font-mono text-[11px] uppercase tracking-wider text-faint">
                    {[
                      skill.category,
                      skill.yearsExperience ? `${skill.yearsExperience} yrs exp` : null,
                    ]
                      .filter(Boolean)
                      .join(" · ") || "general"}
                  </p>
                  <div className="mt-3">
                    <SkillBar skill={skill} barClassName="h-1 rounded-none [&>div]:rounded-none" />
                  </div>
                  {skill.description && (
                    <p className="mt-2.5 text-[13px] leading-relaxed text-muted">
                      {skill.description}
                    </p>
                  )}
                </li>
              );
            })}
          </ul>
        </Section>
      )}

      {/* ------------------------------------------------------- experience */}
      {data.experiences.length > 0 && (
        <Section
          id="experience"
          index={nextIndex()}
          title="Experience"
          count={data.experiences.length}
        >
          <ol className="border border-line">
            {byDisplayOrder(data.experiences).map((job, i) => {
              const range = dateRange(job.startDate, job.endDate, job.current);
              const meta = [job.employmentType, job.location].filter(Boolean).join(" · ");
              return (
                <li
                  key={`${job.company}-${job.role}-${i}`}
                  className="grid gap-2 border-b border-line bg-surface px-5 py-5 last:border-b-0 sm:grid-cols-[170px_1fr] sm:gap-6"
                >
                  <div className="font-mono text-[11px] uppercase leading-relaxed tracking-wider text-faint">
                    {range && <p className="text-accent">{range}</p>}
                    {meta && <p className="mt-1">{meta}</p>}
                  </div>
                  <div>
                    <h3 className="text-lg font-bold tracking-tight">
                      {job.role} <span className="font-mono text-sm font-medium text-accent">@ {job.company}</span>
                    </h3>
                    {job.description && (
                      <p className="mt-2 whitespace-pre-line text-sm leading-relaxed text-muted">
                        {job.description}
                      </p>
                    )}
                    <ExperienceDetails job={job} className="mt-2 text-[13px] leading-relaxed text-muted" />
                  </div>
                </li>
              );
            })}
          </ol>
        </Section>
      )}

      {/* -------------------------------------------------------- education */}
      {data.education.length > 0 && (
        <Section id="education" index={nextIndex()} title="Education" count={data.education.length}>
          <ul className="grid gap-4 sm:grid-cols-2">
            {byDisplayOrder(data.education).map((edu, i) => {
              const degree = [edu.degree, edu.field].filter(Boolean).join(", ");
              const meta = [dateRange(edu.startDate, edu.endDate), edu.grade]
                .filter(Boolean)
                .join(" · ");
              return (
                <li key={`${edu.institution}-${i}`} className="border border-line bg-surface p-5">
                  <h3 className="text-lg font-bold tracking-tight">{edu.institution}</h3>
                  {degree && <p className="mt-1 font-mono text-xs text-accent">{degree}</p>}
                  {meta && (
                    <p className="mt-2 font-mono text-[11px] uppercase tracking-wider text-faint">
                      {meta}
                    </p>
                  )}
                  {edu.description && (
                    <p className="mt-2.5 whitespace-pre-line text-[13px] leading-relaxed text-muted">
                      {edu.description}
                    </p>
                  )}
                </li>
              );
            })}
          </ul>
        </Section>
      )}

      {/* --------------------------------------------- achievements + certs */}
      {data.achievements.length > 0 && (
        <Section
          id="achievements"
          index={nextIndex()}
          title="Achievements"
          count={data.achievements.length}
        >
          <ul className="grid gap-4 sm:grid-cols-2">
            {featuredFirst(data.achievements).map((item, i) => {
              const proof = safeUrl(item.proofUrl);
              const certificate = safeUrl(item.certificate);
              const meta = [item.category, item.organization, formatMonthYear(item.date)]
                .filter(Boolean)
                .join(" · ");
              return (
                <li key={`${item.title}-${i}`} className="border border-line bg-surface p-5">
                  <div className="flex items-center gap-2">
                    <Award size={15} aria-hidden className="text-accent" />
                    {item.featured && (
                      <span className="font-mono text-[11px] uppercase tracking-wider text-accent">
                        featured
                      </span>
                    )}
                  </div>
                  <h3 className="mt-2.5 text-lg font-bold tracking-tight">{item.title}</h3>
                  {meta && (
                    <p className="mt-1.5 font-mono text-[11px] uppercase tracking-wider text-faint">
                      {meta}
                    </p>
                  )}
                  {item.description && (
                    <p className="mt-2.5 whitespace-pre-line text-[13px] leading-relaxed text-muted">
                      {item.description}
                    </p>
                  )}
                  {(proof || certificate) && (
                    <div className="mt-3.5 flex flex-wrap gap-x-5 gap-y-2">
                      {proof && <ExternalLink href={proof}>Proof</ExternalLink>}
                      {certificate && <ExternalLink href={certificate}>Certificate</ExternalLink>}
                    </div>
                  )}
                  {item.certificate && !certificate && (
                    <p className="mt-2.5 text-[13px] text-muted">{item.certificate}</p>
                  )}
                </li>
              );
            })}
          </ul>
        </Section>
      )}

      {data.certifications.length > 0 && (
        <Section
          id="certifications"
          index={nextIndex()}
          title="Certifications"
          count={data.certifications.length}
        >
          <ul className="grid gap-4 sm:grid-cols-2">
            {featuredFirst(data.certifications).map((cert, i) => {
              const credential = safeUrl(cert.credentialUrl);
              const meta = [
                cert.issuer,
                formatMonthYear(cert.issueDate) ? `issued ${formatMonthYear(cert.issueDate)}` : null,
                formatMonthYear(cert.expiryDate) ? `expires ${formatMonthYear(cert.expiryDate)}` : null,
              ]
                .filter(Boolean)
                .join(" · ");
              return (
                <li key={`${cert.title}-${i}`} className="border border-line bg-surface p-5">
                  <div className="flex items-center gap-2">
                    <BadgeCheck size={15} aria-hidden className="text-accent" />
                    {cert.featured && (
                      <span className="font-mono text-[11px] uppercase tracking-wider text-accent">
                        featured
                      </span>
                    )}
                  </div>
                  <h3 className="mt-2.5 text-lg font-bold tracking-tight">{cert.title}</h3>
                  {meta && (
                    <p className="mt-1.5 font-mono text-[11px] uppercase tracking-wider text-faint">
                      {meta}
                    </p>
                  )}
                  {credential && (
                    <div className="mt-3.5">
                      <ExternalLink href={credential}>Verify credential</ExternalLink>
                    </div>
                  )}
                </li>
              );
            })}
          </ul>
        </Section>
      )}

      <ContactSection
        data={data}
        preview={preview}
        eyebrow={`[${nextIndex()}] contact`}
        eyebrowClassName="font-mono text-sm font-semibold uppercase tracking-[0.18em] text-accent"
        heading="Open a channel"
        headingClassName="mt-2 text-3xl font-bold uppercase tracking-tight"
        formClassName="[&_form]:rounded-none [&_form]:shadow-none [&_input]:rounded-none [&_textarea]:rounded-none [&_button]:rounded-none"
      />
    </div>
  );
}
