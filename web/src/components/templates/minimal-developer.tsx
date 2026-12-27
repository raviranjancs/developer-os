import type { ReactNode } from "react";
import { Award, BadgeCheck, Mail, Star } from "lucide-react";
import type { PublicPortfolio } from "@/lib/api";
import {
  Avatar,
  ContactSection,
  ExperienceDetails,
  MetaLine,
  ProjectLinks,
  ResumeLink,
  SocialLinks,
  byDisplayOrder,
  clampProficiency,
  dateRange,
  displayName,
  featuredFirst,
  formatMonthYear,
  groupSkills,
  safeUrl,
  ExternalLink,
} from "./shared";

/**
 * Minimal Developer — sparse, single column, mono accents, generous
 * whitespace. No cards; sections are plain lists divided by hairlines.
 */

function Section({
  id,
  index,
  title,
  children,
}: {
  id: string;
  index: string;
  title: string;
  children: ReactNode;
}) {
  return (
    <section aria-labelledby={`${id}-heading`} className="scroll-mt-24 border-t border-line pt-10">
      <h2
        id={`${id}-heading`}
        className="font-mono text-xs font-medium uppercase tracking-[0.2em] text-faint"
      >
        <span className="text-accent">{index}</span>
        <span aria-hidden> / </span>
        {title}
      </h2>
      <div className="mt-8">{children}</div>
    </section>
  );
}

export function MinimalDeveloperTemplate({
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
    <div data-template="minimal-developer" className="mx-auto max-w-2xl space-y-24 pb-4">
      {/* ------------------------------------------------------------- hero */}
      <header className="pt-6 sm:pt-14">
        <p className="font-mono text-xs text-faint">
          <span className="text-accent">~/</span>
          {data.username}
          {preview ? " · draft preview" : ""}
        </p>
        <div className="mt-10 flex items-center gap-5">
          <Avatar data={data} className="h-16 w-16 rounded-full text-xl" />
          <div className="min-w-0">
            <h1 className="text-4xl font-semibold leading-tight tracking-tight sm:text-5xl">
              {name}
            </h1>
            {profile.headline && <p className="mt-1.5 text-lg text-muted">{profile.headline}</p>}
          </div>
        </div>
        {profile.bio && (
          <p className="mt-10 whitespace-pre-line text-base leading-loose text-muted">
            {profile.bio}
          </p>
        )}
        <MetaLine data={data} className="mt-8 flex flex-wrap items-center gap-x-5 gap-y-2.5 font-mono text-xs text-muted" />
        <div className="mt-8 space-y-5">
          <SocialLinks data={data} variant="mono" />
          <div className="flex flex-wrap items-center gap-5 text-sm">
            {!preview && (
              <a
                href="#contact"
                className="inline-flex items-center gap-1.5 font-semibold text-accent transition hover:brightness-110"
              >
                <Mail size={15} aria-hidden /> Get in touch
              </a>
            )}
            <ResumeLink
              data={data}
              className="inline-flex items-center gap-1.5 font-medium text-muted transition hover:text-ink"
            />
          </div>
        </div>
      </header>

      {/* --------------------------------------------------------- projects */}
      {data.projects.length > 0 && (
        <Section id="projects" index={nextIndex()} title="Projects">
          <ul className="divide-y divide-line">
            {featuredFirst(data.projects).map((project) => (
              <li key={project.slug ?? project.title} className="py-7 first:pt-0 last:pb-0">
                <div className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1">
                  <h3 className="text-xl font-semibold tracking-tight">
                    {project.title}
                    {project.featured && (
                      <span role="img" aria-label="Featured project" className="inline-flex shrink-0"><Star size={13} aria-hidden className="ml-2 inline text-accent" /></span>
                    )}
                  </h3>
                  {project.category && (
                    <span className="font-mono text-[11px] uppercase tracking-wider text-faint">
                      {project.category}
                    </span>
                  )}
                </div>
                {project.shortSummary && (
                  <p className="mt-2 text-sm leading-relaxed text-muted">{project.shortSummary}</p>
                )}
                {project.fullDescription && (
                  <p className="mt-2 whitespace-pre-line text-sm leading-relaxed text-muted">
                    {project.fullDescription}
                  </p>
                )}
                <div className="mt-3 flex flex-wrap gap-x-5 gap-y-2">
                  <ProjectLinks project={project} />
                </div>
              </li>
            ))}
          </ul>
        </Section>
      )}

      {/* ------------------------------------------------------- experience */}
      {data.experiences.length > 0 && (
        <Section id="experience" index={nextIndex()} title="Experience">
          <ol className="space-y-10">
            {byDisplayOrder(data.experiences).map((job, i) => {
              const range = dateRange(job.startDate, job.endDate, job.current);
              const meta = [job.employmentType, job.location].filter(Boolean).join(" · ");
              return (
                <li key={`${job.company}-${job.role}-${i}`}>
                  <div className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1">
                    <h3 className="text-lg font-semibold tracking-tight">
                      {job.role} <span className="font-normal text-faint">at</span>{" "}
                      <span className="text-accent">{job.company}</span>
                    </h3>
                    {range && (
                      <span className="font-mono text-[11px] uppercase tracking-wider text-faint">
                        {range}
                      </span>
                    )}
                  </div>
                  {meta && <p className="mt-1 font-mono text-[11px] uppercase tracking-wider text-faint">{meta}</p>}
                  {job.description && (
                    <p className="mt-3 whitespace-pre-line text-sm leading-relaxed text-muted">
                      {job.description}
                    </p>
                  )}
                  <ExperienceDetails job={job} />
                </li>
              );
            })}
          </ol>
        </Section>
      )}

      {/* ----------------------------------------------------------- skills */}
      {data.skills.length > 0 && (
        <Section id="skills" index={nextIndex()} title="Skills">
          <div className="space-y-10">
            {groupSkills(data).map(([category, skills]) => (
              <div key={category}>
                <h3 className="font-mono text-[11px] uppercase tracking-[0.18em] text-faint">
                  {category}
                </h3>
                <ul className="mt-4 grid gap-x-10 gap-y-3 sm:grid-cols-2">
                  {skills.map((skill) => {
                    const proficiency = clampProficiency(skill);
                    return (
                      <li
                        key={`${category}-${skill.name}`}
                        className="flex items-baseline justify-between gap-3 border-b border-dotted border-line pb-2"
                      >
                        <span className="text-sm font-medium">
                          {skill.name}
                          {skill.featured && (
                            <span role="img" aria-label="Featured skill" className="inline-flex shrink-0"><Star size={11} aria-hidden className="ml-1.5 inline text-accent" /></span>
                          )}
                        </span>
                        <span className="font-mono text-[11px] text-faint">
                          {[
                            skill.yearsExperience ? `${skill.yearsExperience}y` : null,
                            proficiency > 0 ? `${proficiency}%` : null,
                          ]
                            .filter(Boolean)
                            .join(" · ")}
                        </span>
                      </li>
                    );
                  })}
                </ul>
              </div>
            ))}
          </div>
        </Section>
      )}

      {/* -------------------------------------------------------- education */}
      {data.education.length > 0 && (
        <Section id="education" index={nextIndex()} title="Education">
          <ul className="space-y-8">
            {byDisplayOrder(data.education).map((edu, i) => {
              const degree = [edu.degree, edu.field].filter(Boolean).join(", ");
              const meta = [dateRange(edu.startDate, edu.endDate), edu.grade]
                .filter(Boolean)
                .join(" · ");
              return (
                <li key={`${edu.institution}-${i}`}>
                  <div className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1">
                    <h3 className="text-lg font-semibold tracking-tight">{edu.institution}</h3>
                    {meta && (
                      <span className="font-mono text-[11px] uppercase tracking-wider text-faint">
                        {meta}
                      </span>
                    )}
                  </div>
                  {degree && <p className="mt-1 text-sm text-accent">{degree}</p>}
                  {edu.description && (
                    <p className="mt-2 whitespace-pre-line text-sm leading-relaxed text-muted">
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
        <Section id="achievements" index={nextIndex()} title="Achievements">
          <ul className="space-y-8">
            {featuredFirst(data.achievements).map((item, i) => {
              const proof = safeUrl(item.proofUrl);
              const certificate = safeUrl(item.certificate);
              const meta = [item.category, item.organization, formatMonthYear(item.date)]
                .filter(Boolean)
                .join(" · ");
              return (
                <li key={`${item.title}-${i}`}>
                  <h3 className="flex items-center gap-2 text-lg font-semibold tracking-tight">
                    <Award size={16} aria-hidden className="shrink-0 text-accent" />
                    {item.title}
                  </h3>
                  {meta && (
                    <p className="mt-1 font-mono text-[11px] uppercase tracking-wider text-faint">
                      {meta}
                    </p>
                  )}
                  {item.description && (
                    <p className="mt-2 whitespace-pre-line text-sm leading-relaxed text-muted">
                      {item.description}
                    </p>
                  )}
                  {(proof || certificate) && (
                    <div className="mt-3 flex flex-wrap gap-x-5 gap-y-2">
                      {proof && <ExternalLink href={proof}>Proof</ExternalLink>}
                      {certificate && <ExternalLink href={certificate}>Certificate</ExternalLink>}
                    </div>
                  )}
                  {item.certificate && !certificate && (
                    <p className="mt-2 text-sm text-muted">{item.certificate}</p>
                  )}
                </li>
              );
            })}
          </ul>
        </Section>
      )}

      {data.certifications.length > 0 && (
        <Section id="certifications" index={nextIndex()} title="Certifications">
          <ul className="space-y-8">
            {featuredFirst(data.certifications).map((cert, i) => {
              const credential = safeUrl(cert.credentialUrl);
              const meta = [
                cert.issuer,
                formatMonthYear(cert.issueDate) ? `Issued ${formatMonthYear(cert.issueDate)}` : null,
                formatMonthYear(cert.expiryDate) ? `Expires ${formatMonthYear(cert.expiryDate)}` : null,
              ]
                .filter(Boolean)
                .join(" · ");
              return (
                <li key={`${cert.title}-${i}`}>
                  <h3 className="flex items-center gap-2 text-lg font-semibold tracking-tight">
                    <BadgeCheck size={16} aria-hidden className="shrink-0 text-accent" />
                    {cert.title}
                  </h3>
                  {meta && (
                    <p className="mt-1 font-mono text-[11px] uppercase tracking-wider text-faint">
                      {meta}
                    </p>
                  )}
                  {credential && (
                    <div className="mt-3">
                      <ExternalLink href={credential}>Verify credential</ExternalLink>
                    </div>
                  )}
                </li>
              );
            })}
          </ul>
        </Section>
      )}

      <div className="border-t border-line pt-10">
        <ContactSection
          data={data}
          preview={preview}
          eyebrow={`${nextIndex()} / contact`}
          eyebrowClassName="font-mono text-xs font-medium uppercase tracking-[0.2em] text-faint"
          headingClassName="mt-3 text-3xl font-semibold tracking-tight"
          formClassName="[&_form]:border-0 [&_form]:bg-transparent [&_form]:p-0 [&_form]:shadow-none"
        />
      </div>
    </div>
  );
}
