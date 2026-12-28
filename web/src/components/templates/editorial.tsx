import type { ReactNode } from "react";
import { Award, BadgeCheck, Mail, Star } from "lucide-react";
import type { PublicPortfolio } from "@/lib/api";
import {
  Avatar,
  ContactSection,
  ExperienceDetails,
  ExternalLink,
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
} from "./shared";

/**
 * Editorial (premium) — a magazine treatment: centered masthead, serif
 * display type, drop-cap bio in two columns, numbered sections, and
 * rules instead of cards.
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
    <section aria-labelledby={`${id}-heading`} className="scroll-mt-24">
      <div className="flex items-baseline gap-4 border-t-2 border-ink pt-5">
        <span className="font-mono text-xs uppercase tracking-[0.2em] text-accent">
          No. {index}
        </span>
        <h2 id={`${id}-heading`} className="font-serif text-3xl italic tracking-tight sm:text-4xl">
          {title}
        </h2>
        <span aria-hidden className="hidden h-px flex-1 bg-line sm:block" />
      </div>
      <div className="mt-9">{children}</div>
    </section>
  );
}

export function EditorialTemplate({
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
  const projects = featuredFirst(data.projects);
  const [leadProject, ...restProjects] = projects;

  return (
    <div data-template="editorial" className="space-y-20 pb-4">
      {/* ---------------------------------------------------------- masthead */}
      <header className="pt-2 text-center sm:pt-6">
        <div className="border-y-4 border-double border-ink py-3">
          <p className="font-mono text-[11px] uppercase tracking-[0.3em] text-muted">
            The Portfolio of @{data.username}
            {preview ? " · Draft preview" : ""}
          </p>
        </div>
        <div className="mt-10 flex justify-center">
          <Avatar data={data} className="h-24 w-24 rounded-full text-3xl shadow-card" />
        </div>
        <h1 className="mx-auto mt-7 max-w-3xl font-serif text-6xl leading-[1.02] tracking-tight sm:text-7xl">
          {name}
        </h1>
        {profile.headline && (
          <p className="mx-auto mt-5 max-w-2xl font-serif text-2xl italic leading-snug text-accent sm:text-3xl">
            {profile.headline}
          </p>
        )}
        <div className="mt-8 flex justify-center">
          <MetaLine
            data={data}
            className="flex flex-wrap items-center justify-center gap-x-5 gap-y-2.5 font-mono text-[11px] uppercase tracking-[0.18em] text-muted"
          />
        </div>
        {profile.bio && (
          <div className="mx-auto mt-12 max-w-3xl text-left">
            <p className="whitespace-pre-line text-base leading-[1.85] text-muted first-letter:float-left first-letter:mr-3 first-letter:font-serif first-letter:text-7xl first-letter:leading-[0.78] first-letter:text-accent sm:columns-2 sm:gap-10 sm:text-justify">
              {profile.bio}
            </p>
          </div>
        )}
        <div className="mt-12 flex flex-col items-center gap-6 border-y border-line py-6">
          <SocialLinks data={data} variant="text" />
          <div className="flex flex-wrap items-center justify-center gap-3">
            {!preview && (
              <a href="#contact" className="btn-primary px-5 py-2.5">
                <Mail size={15} aria-hidden /> Write to {name.split(/\s+/)[0]}
              </a>
            )}
            <ResumeLink data={data} />
          </div>
        </div>
      </header>

      {/* ---------------------------------------------------------- projects */}
      {projects.length > 0 && (
        <Section id="projects" index={nextIndex()} title="Selected Work">
          {leadProject && (
            <article className="border-b border-line pb-10">
              {safeUrl(leadProject.featuredImageUrl) && (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={safeUrl(leadProject.featuredImageUrl) ?? undefined}
                  alt={`Featured image for ${leadProject.title}`}
                  loading="lazy"
                  decoding="async"
                  width={1280}
                  height={720}
                  className="mb-7 aspect-[16/7] w-full border border-line object-cover"
                />
              )}
              <p className="font-mono text-[11px] uppercase tracking-[0.2em] text-accent">
                {leadProject.category ?? "Featured"}
                {leadProject.featured ? " · Featured" : ""}
              </p>
              <h3 className="mt-3 max-w-2xl font-serif text-4xl leading-tight tracking-tight sm:text-5xl">
                {leadProject.title}
              </h3>
              {leadProject.shortSummary && (
                <p className="mt-4 max-w-2xl font-serif text-xl italic leading-relaxed text-muted">
                  {leadProject.shortSummary}
                </p>
              )}
              {leadProject.fullDescription && (
                <p className="mt-4 max-w-3xl whitespace-pre-line leading-relaxed text-muted sm:columns-2 sm:gap-10">
                  {leadProject.fullDescription}
                </p>
              )}
              <div className="mt-5 flex flex-wrap gap-x-5 gap-y-2">
                <ProjectLinks project={leadProject} />
              </div>
            </article>
          )}
          {restProjects.length > 0 && (
            <ul className="mt-10 grid gap-x-10 gap-y-10 sm:grid-cols-2">
              {restProjects.map((project, i) => (
                <li key={project.slug ?? project.title} className="border-t border-line pt-6">
                  <p className="flex items-center justify-between font-mono text-[11px] uppercase tracking-[0.2em] text-faint">
                    <span>{project.category ?? "Project"}</span>
                    <span>{String(i + 2).padStart(2, "0")}</span>
                  </p>
                  {safeUrl(project.featuredImageUrl) && (
                    // eslint-disable-next-line @next/next/no-img-element
                    <img
                      src={safeUrl(project.featuredImageUrl) ?? undefined}
                      alt={`Featured image for ${project.title}`}
                      loading="lazy"
                  decoding="async"
                  width={1280}
                  height={720}
                      className="mt-4 aspect-video w-full border border-line object-cover"
                    />
                  )}
                  <h3 className="mt-3 font-serif text-3xl leading-tight tracking-tight">
                    {project.title}
                    {project.featured && (
                      <span role="img" aria-label="Featured project" className="inline-flex shrink-0"><Star size={14} aria-hidden className="ml-2 inline text-accent" /></span>
                    )}
                  </h3>
                  {project.shortSummary && (
                    <p className="mt-2 leading-relaxed text-muted">{project.shortSummary}</p>
                  )}
                  {project.fullDescription && (
                    <p className="mt-2 whitespace-pre-line text-sm leading-relaxed text-muted">
                      {project.fullDescription}
                    </p>
                  )}
                  <div className="mt-4 flex flex-wrap gap-x-5 gap-y-2">
                    <ProjectLinks project={project} />
                  </div>
                </li>
              ))}
            </ul>
          )}
        </Section>
      )}

      {/* -------------------------------------------------------- experience */}
      {data.experiences.length > 0 && (
        <Section id="experience" index={nextIndex()} title="The Career">
          <ol className="space-y-12">
            {byDisplayOrder(data.experiences).map((job, i) => {
              const range = dateRange(job.startDate, job.endDate, job.current);
              const meta = [job.employmentType, job.location].filter(Boolean).join(" · ");
              return (
                <li
                  key={`${job.company}-${job.role}-${i}`}
                  className="grid gap-3 sm:grid-cols-[180px_1fr] sm:gap-8"
                >
                  <div className="font-mono text-[11px] uppercase leading-relaxed tracking-[0.18em] text-faint">
                    {range && <p>{range}</p>}
                    {meta && <p className="mt-1">{meta}</p>}
                  </div>
                  <div>
                    <h3 className="font-serif text-3xl leading-tight tracking-tight">
                      {job.role}
                      <span className="italic text-muted"> at </span>
                      <span className="text-accent">{job.company}</span>
                    </h3>
                    {job.description && (
                      <p className="mt-3 max-w-2xl whitespace-pre-line leading-relaxed text-muted">
                        {job.description}
                      </p>
                    )}
                    <ExperienceDetails job={job} />
                  </div>
                </li>
              );
            })}
          </ol>
        </Section>
      )}

      {/* ------------------------------------------------------------ skills */}
      {data.skills.length > 0 && (
        <Section id="skills" index={nextIndex()} title="The Craft">
          <div className="grid gap-x-12 gap-y-10 sm:grid-cols-2">
            {groupSkills(data).map(([category, skills]) => (
              <div key={category}>
                <h3 className="font-serif text-2xl italic tracking-tight">{category}</h3>
                <ul className="mt-5 space-y-3.5">
                  {skills.map((skill) => {
                    const proficiency = clampProficiency(skill);
                    return (
                      <li key={`${category}-${skill.name}`}>
                        <div className="flex items-baseline gap-2">
                          <span className="font-medium">
                            {skill.name}
                            {skill.featured && (
                              <span role="img" aria-label="Featured skill" className="inline-flex shrink-0"><Star size={11} aria-hidden className="ml-1.5 inline text-accent" /></span>
                            )}
                          </span>
                          <span aria-hidden className="flex-1 border-b border-dotted border-faint/60" />
                          <span className="font-mono text-[11px] text-faint">
                            {[
                              skill.yearsExperience ? `${skill.yearsExperience} yrs` : null,
                              proficiency > 0 ? `${proficiency}%` : null,
                            ]
                              .filter(Boolean)
                              .join(" · ")}
                          </span>
                        </div>
                        {skill.description && (
                          <p className="mt-1 text-sm leading-relaxed text-muted">
                            {skill.description}
                          </p>
                        )}
                      </li>
                    );
                  })}
                </ul>
              </div>
            ))}
          </div>
        </Section>
      )}

      {/* --------------------------------------------------------- education */}
      {data.education.length > 0 && (
        <Section id="education" index={nextIndex()} title="Education">
          <ul className="grid gap-x-10 gap-y-10 sm:grid-cols-2">
            {byDisplayOrder(data.education).map((edu, i) => {
              const degree = [edu.degree, edu.field].filter(Boolean).join(", ");
              const meta = [dateRange(edu.startDate, edu.endDate), edu.grade]
                .filter(Boolean)
                .join(" · ");
              return (
                <li key={`${edu.institution}-${i}`} className="border-t border-line pt-6">
                  <h3 className="font-serif text-3xl leading-tight tracking-tight">
                    {edu.institution}
                  </h3>
                  {degree && <p className="mt-1.5 font-serif text-lg italic text-accent">{degree}</p>}
                  {meta && (
                    <p className="mt-2 font-mono text-[11px] uppercase tracking-[0.18em] text-faint">
                      {meta}
                    </p>
                  )}
                  {edu.description && (
                    <p className="mt-3 whitespace-pre-line leading-relaxed text-muted">
                      {edu.description}
                    </p>
                  )}
                </li>
              );
            })}
          </ul>
        </Section>
      )}

      {/* ---------------------------------------------- achievements + certs */}
      {data.achievements.length > 0 && (
        <Section id="achievements" index={nextIndex()} title="Recognition">
          <ul className="grid gap-x-10 gap-y-10 sm:grid-cols-2">
            {featuredFirst(data.achievements).map((item, i) => {
              const proof = safeUrl(item.proofUrl);
              const certificate = safeUrl(item.certificate);
              const meta = [item.category, item.organization, formatMonthYear(item.date)]
                .filter(Boolean)
                .join(" · ");
              return (
                <li key={`${item.title}-${i}`} className="border-t border-line pt-6">
                  <Award size={18} aria-hidden className="text-accent" />
                  <h3 className="mt-3 font-serif text-3xl leading-tight tracking-tight">
                    {item.title}
                  </h3>
                  {meta && (
                    <p className="mt-2 font-mono text-[11px] uppercase tracking-[0.18em] text-faint">
                      {meta}
                    </p>
                  )}
                  {item.description && (
                    <p className="mt-3 whitespace-pre-line leading-relaxed text-muted">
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
        <Section id="certifications" index={nextIndex()} title="Credentials">
          <ul className="grid gap-x-10 gap-y-10 sm:grid-cols-2">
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
                <li key={`${cert.title}-${i}`} className="border-t border-line pt-6">
                  <BadgeCheck size={18} aria-hidden className="text-accent" />
                  <h3 className="mt-3 font-serif text-3xl leading-tight tracking-tight">
                    {cert.title}
                  </h3>
                  {meta && (
                    <p className="mt-2 font-mono text-[11px] uppercase tracking-[0.18em] text-faint">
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
      )}

      <div className="border-t-2 border-ink pt-10">
        <ContactSection
          data={data}
          preview={preview}
          centered
          eyebrow={`No. ${nextIndex()} · Correspondence`}
          eyebrowClassName="font-mono text-[11px] uppercase tracking-[0.3em] text-accent"
          heading={`Write to ${name.split(/\s+/)[0]}`}
          headingClassName="mt-3 font-serif text-4xl italic tracking-tight sm:text-5xl"
          formClassName="[&_form]:rounded-none [&_form]:shadow-none"
        />
      </div>
    </div>
  );
}
