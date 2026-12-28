import type { ReactNode } from "react";
import { Award, BadgeCheck, Mail, Star } from "lucide-react";
import type { PublicPortfolio } from "@/lib/api";
import {
  Avatar,
  ContactSection,
  ExperienceDetails,
  ExternalLink,
  FeaturedBadge,
  MetaLine,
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
  groupSkills,
  safeUrl,
} from "./shared";

/**
 * Modern Professional — clean corporate: structured cards, restrained
 * sans type, and a single accent bar marking each section.
 */

function Section({
  id,
  title,
  children,
}: {
  id: string;
  title: string;
  children: ReactNode;
}) {
  return (
    <section aria-labelledby={`${id}-heading`} className="scroll-mt-24">
      <span aria-hidden className="block h-1 w-10 rounded-full bg-accent" />
      <h2 id={`${id}-heading`} className="mt-3 text-2xl font-bold tracking-tight sm:text-3xl">
        {title}
      </h2>
      <div className="mt-7">{children}</div>
    </section>
  );
}

export function ModernProfessionalTemplate({
  data,
  preview = false,
}: {
  data: PublicPortfolio;
  preview?: boolean;
}) {
  const { profile } = data;
  const name = displayName(data);

  return (
    <div data-template="modern-professional" className="space-y-16 pb-4">
      {/* ------------------------------------------------------------- hero */}
      <header className="card p-7 sm:p-10">
        <p className="font-mono text-[11px] uppercase tracking-[0.18em] text-faint">
          @{data.username}
          {preview ? " · Draft preview" : ""}
        </p>
        <div className="mt-6 flex flex-col gap-6 sm:flex-row sm:items-center">
          <Avatar data={data} className="h-24 w-24 rounded-xl text-3xl shadow-card" />
          <div className="min-w-0">
            <h1 className="text-4xl font-bold leading-tight tracking-tight sm:text-5xl">{name}</h1>
            {profile.headline && (
              <p className="mt-2 text-lg font-medium text-accent">{profile.headline}</p>
            )}
          </div>
        </div>
        {profile.bio && (
          <p className="mt-7 max-w-3xl whitespace-pre-line leading-relaxed text-muted">
            {profile.bio}
          </p>
        )}
        <MetaLine data={data} className="mt-6 flex flex-wrap items-center gap-x-5 gap-y-2.5 text-sm text-muted" />
        <div className="mt-7 flex flex-wrap items-center gap-3 border-t border-line pt-6">
          {!preview && (
            <a href="#contact" className="btn-primary px-5 py-2.5">
              <Mail size={15} aria-hidden /> Get in touch
            </a>
          )}
          <ResumeLink data={data} />
          <SocialLinks data={data} variant="icon" />
        </div>
      </header>

      {/* --------------------------------------------------------- projects */}
      {data.projects.length > 0 && (
        <Section id="projects" title="Projects">
          <ul className="grid gap-5 sm:grid-cols-2">
            {featuredFirst(data.projects).map((project) => (
              <li
                key={project.slug ?? project.title}
                className={`card flex flex-col overflow-hidden ${
                  project.featured ? "border-accent/40" : ""
                }`}
              >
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
                <div className="flex flex-1 flex-col p-6">
                  <div className="flex flex-wrap items-center gap-2">
                    {project.category && <span className="badge">{project.category}</span>}
                    {project.featured && <FeaturedBadge />}
                  </div>
                  <h3 className="mt-3 text-xl font-bold leading-tight tracking-tight">
                    {project.title}
                  </h3>
                  {project.shortSummary && (
                    <p className="mt-2 text-sm leading-relaxed text-muted">
                      {project.shortSummary}
                    </p>
                  )}
                  {project.fullDescription && (
                    <p className="mt-2 whitespace-pre-line text-sm leading-relaxed text-muted">
                      {project.fullDescription}
                    </p>
                  )}
                  <div className="mt-auto flex flex-wrap gap-x-5 gap-y-2 pt-5">
                    <ProjectLinks project={project} />
                  </div>
                </div>
              </li>
            ))}
          </ul>
        </Section>
      )}

      {/* ------------------------------------------------------- experience */}
      {data.experiences.length > 0 && (
        <Section id="experience" title="Experience">
          <ol className="space-y-5">
            {byDisplayOrder(data.experiences).map((job, i) => {
              const range = dateRange(job.startDate, job.endDate, job.current);
              const meta = [job.employmentType, job.location].filter(Boolean).join(" · ");
              return (
                <li key={`${job.company}-${job.role}-${i}`} className="card p-6 sm:p-7">
                  <div className="flex flex-wrap items-start justify-between gap-x-4 gap-y-2">
                    <div>
                      <h3 className="text-xl font-bold tracking-tight">{job.role}</h3>
                      <p className="mt-0.5 font-medium text-accent">{job.company}</p>
                    </div>
                    {range && <span className="badge">{range}</span>}
                  </div>
                  {meta && <p className="mt-2 text-sm text-faint">{meta}</p>}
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
        <Section id="skills" title="Skills">
          <div className="grid gap-5 sm:grid-cols-2">
            {groupSkills(data).map(([category, skills]) => (
              <div key={category} className="card p-6">
                <h3 className="font-mono text-[11px] font-medium uppercase tracking-[0.18em] text-faint">
                  {category}
                </h3>
                <ul className="mt-5 space-y-5">
                  {skills.map((skill) => {
                    const proficiency = clampProficiency(skill);
                    return (
                      <li key={`${category}-${skill.name}`}>
                        <div className="flex items-baseline justify-between gap-3">
                          <p className="flex items-center gap-1.5 text-sm font-semibold">
                            {skill.name}
                            {skill.featured && (
                              <span role="img" aria-label="Featured skill" className="inline-flex shrink-0"><Star size={12} aria-hidden className="text-accent" /></span>
                            )}
                          </p>
                          <p className="font-mono text-[11px] uppercase tracking-wider text-faint">
                            {[
                              skill.yearsExperience
                                ? `${skill.yearsExperience} yr${skill.yearsExperience === 1 ? "" : "s"}`
                                : null,
                              proficiency > 0 ? `${proficiency}%` : null,
                            ]
                              .filter(Boolean)
                              .join(" · ")}
                          </p>
                        </div>
                        {skill.description && (
                          <p className="mt-1 text-sm leading-relaxed text-muted">
                            {skill.description}
                          </p>
                        )}
                        <div className="mt-2">
                          <SkillBar skill={skill} />
                        </div>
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
        <Section id="education" title="Education">
          <ul className="grid gap-5 sm:grid-cols-2">
            {byDisplayOrder(data.education).map((edu, i) => {
              const degree = [edu.degree, edu.field].filter(Boolean).join(", ");
              const meta = [dateRange(edu.startDate, edu.endDate), edu.grade]
                .filter(Boolean)
                .join(" · ");
              return (
                <li key={`${edu.institution}-${i}`} className="card p-6">
                  <h3 className="text-xl font-bold tracking-tight">{edu.institution}</h3>
                  {degree && <p className="mt-1 text-sm font-medium text-accent">{degree}</p>}
                  {meta && <p className="mt-2 text-sm text-faint">{meta}</p>}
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
      )}

      {/* --------------------------------------------- achievements + certs */}
      {data.achievements.length > 0 && (
        <Section id="achievements" title="Achievements">
          <ul className="grid gap-5 sm:grid-cols-2">
            {featuredFirst(data.achievements).map((item, i) => {
              const proof = safeUrl(item.proofUrl);
              const certificate = safeUrl(item.certificate);
              const meta = [item.organization, formatMonthYear(item.date)]
                .filter(Boolean)
                .join(" · ");
              return (
                <li key={`${item.title}-${i}`} className="card p-6">
                  <div className="flex flex-wrap items-center gap-2">
                    <Award size={16} aria-hidden className="text-accent" />
                    {item.category && <span className="badge">{item.category}</span>}
                    {item.featured && <FeaturedBadge />}
                  </div>
                  <h3 className="mt-3 text-xl font-bold tracking-tight">{item.title}</h3>
                  {meta && <p className="mt-1.5 text-sm text-faint">{meta}</p>}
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
      )}

      {data.certifications.length > 0 && (
        <Section id="certifications" title="Certifications">
          <ul className="grid gap-5 sm:grid-cols-2">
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
                <li key={`${cert.title}-${i}`} className="card p-6">
                  <div className="flex flex-wrap items-center gap-2">
                    <BadgeCheck size={16} aria-hidden className="text-accent" />
                    {cert.featured && <FeaturedBadge />}
                  </div>
                  <h3 className="mt-3 text-xl font-bold tracking-tight">{cert.title}</h3>
                  {meta && <p className="mt-1.5 text-sm text-faint">{meta}</p>}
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
      )}

      <ContactSection
        data={data}
        preview={preview}
        eyebrow="Contact"
        eyebrowClassName="font-mono text-[11px] font-medium uppercase tracking-[0.18em] text-accent"
        headingClassName="mt-2 text-2xl font-bold tracking-tight sm:text-3xl"
      />
    </div>
  );
}
