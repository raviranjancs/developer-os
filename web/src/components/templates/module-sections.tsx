import type { ReactNode } from "react";
import { ArrowUpRight, Github } from "lucide-react";
import type {
  PublicArticle,
  PublicDsaProblem,
  PublicIntegration,
  PublicLabExperiment,
  PublicPortfolio,
  PublicResearch,
  PublicStory,
} from "@/lib/api";
import { formatMonthYear, safeUrl } from "./shared";
import { Markdown } from "@/components/markdown";

/**
 * Public module sections (legacy clone order) — Writing/Engineering Notes,
 * Engineering Lab, Research Hub, DSA, Contribution Stories, and
 * connected-profile links — shared by the OneAIOS and Showcase Default
 * templates in two visual variants.
 *
 * Snapshot fields are optional (pre-Phase-10 snapshots lack them) and
 * every empty section is omitted. User content renders as text only;
 * only http(s) URLs become links. Draft/archived articles never render
 * publicly even if a draft preview payload includes them.
 */

export type ModuleVariant = "oneaios" | "showcase";

/* ------------------------------------------------------------------ data */

function visibleArticles(data: PublicPortfolio): PublicArticle[] {
  return (data.articles ?? []).filter(
    (a) => !a.status || a.status.toUpperCase() === "PUBLISHED",
  );
}
function visibleResearch(data: PublicPortfolio): PublicResearch[] {
  return (data.research ?? []).filter(
    (r) => !r.status || r.status.toUpperCase() !== "ARCHIVED",
  );
}

/** How many module sections will render — OneAIOS uses it for numbering. */
export function countModuleSections(data: PublicPortfolio): number {
  return [
    visibleArticles(data).length,
    (data.labExperiments ?? []).length,
    visibleResearch(data).length,
    (data.dsaProblems ?? []).length,
    (data.stories ?? []).length,
    (data.integrations ?? []).length,
  ].filter((n) => n > 0).length;
}

const PROVIDER_LABELS: Record<string, string> = {
  GITHUB: "GitHub",
  LEETCODE: "LeetCode",
  GFG: "GeeksforGeeks",
};

function providerLabel(provider: string): string {
  return PROVIDER_LABELS[provider.toUpperCase()] ?? provider;
}

function prettyStatus(status: string | null | undefined): string | null {
  if (!status) return null;
  return status
    .toLowerCase()
    .split("_")
    .map((w) => w.charAt(0).toUpperCase() + w.slice(1))
    .join(" ");
}

/* -------------------------------------------------------------- primitives */

interface Styles {
  sectionHead: (index: string | null, eyebrow: string, title: string, subtitle?: string) => ReactNode;
  card: string;
  title: string;
  meta: string;
  body: string;
  label: string;
  chip: string;
  link: string;
  code: string;
  details: string;
}

function stylesFor(variant: ModuleVariant): Styles {
  if (variant === "oneaios") {
    return {
      sectionHead: (index, eyebrow, title, subtitle) => (
        <>
          <p className="font-mono text-[11px] uppercase tracking-[0.22em] text-accent">
            {index ? `${index} · ` : ""}
            {eyebrow}
          </p>
          <h2 className="mt-2 font-heading text-2xl font-semibold tracking-tight text-ink sm:text-3xl">
            {title}
          </h2>
          {subtitle && <p className="mt-1 text-sm text-muted">{subtitle}</p>}
        </>
      ),
      card: "rounded-2xl border border-line bg-surface p-5 shadow-card transition duration-200 hover:-translate-y-0.5 hover:border-accent/35 hover:shadow-raised",
      title: "font-heading text-lg font-semibold text-ink",
      meta: "font-mono text-[11px] uppercase tracking-[0.18em] text-muted",
      body: "text-sm leading-relaxed text-muted",
      label: "font-semibold text-ink",
      chip: "rounded-md border border-line bg-raised px-2 py-1 font-mono text-[11px] text-ink transition hover:border-accent/40",
      link: "inline-flex items-center gap-1 font-mono text-xs text-accent hover:text-accent",
      code: "overflow-x-auto rounded-md border border-line bg-bg p-4 font-mono text-[13px] leading-relaxed text-ink",
      details: "cursor-pointer font-mono text-xs text-accent hover:text-accent",
    };
  }
  return {
    sectionHead: (_index, eyebrow, title, subtitle) => (
      <>
        <p className="eyebrow">{eyebrow}</p>
        <h2 className="mt-2 font-serif text-3xl tracking-tight sm:text-4xl">{title}</h2>
        {subtitle && <p className="mt-2 text-sm text-muted">{subtitle}</p>}
      </>
    ),
    card: "card p-6",
    title: "font-serif text-2xl leading-tight tracking-tight",
    meta: "font-mono text-[11px] uppercase tracking-wider text-faint",
    body: "text-sm leading-relaxed text-muted",
    label: "font-semibold text-ink",
    chip: "badge",
    link: "inline-flex items-center gap-1 text-sm font-semibold text-accent transition hover:brightness-110",
    code: "overflow-x-auto rounded-md border border-line bg-bg p-4 font-mono text-[13px] leading-relaxed",
    details: "cursor-pointer text-sm font-semibold text-accent hover:brightness-110",
  };
}

function ExtLink({ href, styles, children }: { href: string; styles: Styles; children: ReactNode }) {
  return (
    <a href={href} target="_blank" rel="noopener noreferrer" className={styles.link}>
      {children}
      <span className="sr-only">(opens in a new tab)</span>
      <ArrowUpRight size={13} aria-hidden />
    </a>
  );
}

function Field({ label, value, styles }: { label: string; value: string | null | undefined; styles: Styles }) {
  if (!value) return null;
  return (
    <p className={`mt-3 ${styles.body}`}>
      <span className={styles.label}>{label}: </span>
      <span className="whitespace-pre-line">{value}</span>
    </p>
  );
}

function Expandable({
  summary,
  styles,
  children,
}: {
  summary: string;
  styles: Styles;
  children: ReactNode;
}) {
  return (
    <details className="mt-4">
      <summary className={styles.details}>{summary}</summary>
      <div className="mt-3">{children}</div>
    </details>
  );
}

/* ---------------------------------------------------------------- sections */

function Writing({
  items,
  styles,
  username,
}: {
  items: PublicArticle[];
  styles: Styles;
  username: string;
}) {
  return (
    <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
      {items.map((article, i) => {
        const cover = safeUrl(article.coverImageUrl);
        const meta = [
          formatMonthYear(article.publishedAt),
          article.readingTimeMinutes ? `${article.readingTimeMinutes} min read` : null,
        ]
          .filter(Boolean)
          .join(" · ");
        return (
          <li key={article.slug ?? `${article.title}-${i}`} className={`${styles.card} flex flex-col`}>
            {cover && (
              // eslint-disable-next-line @next/next/no-img-element
              <img
                src={cover}
                alt={`Cover image for ${article.title}`}
                loading="lazy"
                  decoding="async"
                  width={1280}
                  height={720}
                className="mb-4 aspect-video w-full rounded-md border border-line object-cover"
              />
            )}
            {meta && <p className={styles.meta}>{meta}</p>}
            <h3 className={`mt-1.5 ${styles.title}`}>
              {article.slug ? (
                <a
                  href={`/u/${encodeURIComponent(username)}/articles/${encodeURIComponent(article.slug)}`}
                  className="hover:underline"
                >
                  {article.title}
                </a>
              ) : (
                article.title
              )}
            </h3>
            {article.summary && <p className={`mt-2 ${styles.body}`}>{article.summary}</p>}
            {article.tags && article.tags.length > 0 && (
              <ul className="mt-2 flex flex-wrap gap-1.5" aria-label="Tags">
                {article.tags.map((tag) => (
                  <li key={tag} className={styles.chip}>{tag}</li>
                ))}
              </ul>
            )}
            {article.slug ? (
              <a
                href={`/u/${encodeURIComponent(username)}/articles/${encodeURIComponent(article.slug)}`}
                className={`mt-4 inline-block ${styles.details}`}
              >
                Read article →
              </a>
            ) : (
              article.content && (
                <Expandable summary="Read article" styles={styles}>
                  <Markdown text={article.content} className={styles.body} />
                </Expandable>
              )
            )}
          </li>
        );
      })}
    </ul>
  );
}

function Lab({ items, styles }: { items: PublicLabExperiment[]; styles: Styles }) {
  return (
    <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
      {items.map((exp, i) => {
        const github = safeUrl(exp.githubUrl);
        const demo = safeUrl(exp.demoUrl);
        const progress =
          exp.progress != null ? Math.max(0, Math.min(100, Math.round(exp.progress))) : null;
        const meta = [prettyStatus(exp.status), formatMonthYear(exp.conductedAt)]
          .filter(Boolean)
          .join(" · ");
        return (
          <li key={exp.slug ?? `${exp.title}-${i}`} className={styles.card}>
            {meta && <p className={styles.meta}>{meta}</p>}
            <h3 className={`mt-1.5 ${styles.title}`}>{exp.title}</h3>
            <Field label="Objective" value={exp.objective} styles={styles} />
            {exp.description && (
              <p className={`mt-3 whitespace-pre-line ${styles.body}`}>{exp.description}</p>
            )}
            {exp.technologies && (
              <ul className="mt-3 flex flex-wrap gap-1.5" aria-label="Technologies">
                {exp.technologies.split(",").map((tech) => tech.trim()).filter(Boolean).map((tech) => (
                  <li key={tech} className={styles.chip}>{tech}</li>
                ))}
              </ul>
            )}
            {progress != null && (
              <div className="mt-4">
                <p className={styles.meta}>Progress · {progress}%</p>
                <div
                  className="mt-1.5 h-1.5 overflow-hidden rounded-full bg-line"
                  role="progressbar"
                  aria-valuenow={progress}
                  aria-valuemin={0}
                  aria-valuemax={100}
                  aria-label={`${exp.title} progress`}
                >
                  <div className="h-full rounded-full bg-accent" style={{ width: `${progress}%` }} />
                </div>
              </div>
            )}
            <Field label="Results" value={exp.results} styles={styles} />
            <Field label="Lessons learned" value={exp.lessonsLearned} styles={styles} />
            {(github || demo) && (
              <div className="mt-4 flex flex-wrap gap-x-5 gap-y-2">
                {github && (
                  <ExtLink href={github} styles={styles}>
                    <Github size={13} aria-hidden /> Source
                  </ExtLink>
                )}
                {demo && <ExtLink href={demo} styles={styles}>Live demo</ExtLink>}
              </div>
            )}
          </li>
        );
      })}
    </ul>
  );
}

function Research({ items, styles }: { items: PublicResearch[]; styles: Styles }) {
  return (
    <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
      {items.map((entry, i) => {
        const pdf = safeUrl(entry.pdfUrl);
        const github = safeUrl(entry.githubUrl);
        const meta = [
          prettyStatus(entry.status),
          entry.publication,
          formatMonthYear(entry.publishedDate),
        ]
          .filter(Boolean)
          .join(" · ");
        return (
          <li key={entry.slug ?? `${entry.title}-${i}`} className={styles.card}>
            {meta && <p className={styles.meta}>{meta}</p>}
            <h3 className={`mt-1.5 ${styles.title}`}>{entry.title}</h3>
            {entry.authors && <p className={`mt-1.5 ${styles.body}`}>{entry.authors}</p>}
            {entry.abstractText && (
              <p className={`mt-3 whitespace-pre-line ${styles.body}`}>{entry.abstractText}</p>
            )}
            <Field label="Methodology" value={entry.methodology} styles={styles} />
            <Field label="Results" value={entry.results} styles={styles} />
            {entry.doi && <p className={`mt-3 ${styles.meta}`}>DOI · {entry.doi}</p>}
            {(pdf || github) && (
              <div className="mt-4 flex flex-wrap gap-x-5 gap-y-2">
                {pdf && <ExtLink href={pdf} styles={styles}>PDF</ExtLink>}
                {github && (
                  <ExtLink href={github} styles={styles}>
                    <Github size={13} aria-hidden /> Source
                  </ExtLink>
                )}
              </div>
            )}
          </li>
        );
      })}
    </ul>
  );
}

function Dsa({ items, styles }: { items: PublicDsaProblem[]; styles: Styles }) {
  return (
    <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
      {items.map((problem, i) => {
        const url = safeUrl(problem.problemUrl);
        const meta = [problem.platform, problem.difficulty, problem.externalId ? `#${problem.externalId}` : null]
          .filter(Boolean)
          .join(" · ");
        const notes = problem.notes ?? [];
        return (
          <li key={problem.slug ?? `${problem.title}-${i}`} className={styles.card}>
            {meta && <p className={styles.meta}>{meta}</p>}
            <h3 className={`mt-1.5 ${styles.title}`}>{problem.title}</h3>
            {url && (
              <div className="mt-2">
                <ExtLink href={url} styles={styles}>View problem</ExtLink>
              </div>
            )}
            {notes.map((note, j) => (
              <div key={j} className="mt-4 border-t border-line pt-4">
                {note.pattern && (
                  <p className={styles.body}>
                    <span className={styles.label}>Pattern: </span>
                    {note.pattern}
                  </p>
                )}
                {(note.timeComplexity || note.spaceComplexity) && (
                  <p className={`mt-2 ${styles.meta}`}>
                    {[
                      note.timeComplexity ? `Time ${note.timeComplexity}` : null,
                      note.spaceComplexity ? `Space ${note.spaceComplexity}` : null,
                    ]
                      .filter(Boolean)
                      .join(" · ")}
                  </p>
                )}
                {note.explanation && (
                  <p className={`mt-2 whitespace-pre-line ${styles.body}`}>{note.explanation}</p>
                )}
                {note.solutionCode && (
                  <Expandable summary="View solution code" styles={styles}>
                    <pre className={styles.code}>
                      <code>{note.solutionCode}</code>
                    </pre>
                  </Expandable>
                )}
              </div>
            ))}
          </li>
        );
      })}
    </ul>
  );
}

function Stories({ items, styles }: { items: PublicStory[]; styles: Styles }) {
  return (
    <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
      {items.map((story, i) => {
        const pr = safeUrl(story.prUrl);
        const issue = safeUrl(story.issueUrl);
        const meta = [story.repository, formatMonthYear(story.contributionDate)]
          .filter(Boolean)
          .join(" · ");
        return (
          <li key={`${story.title}-${i}`} className={styles.card}>
            {meta && <p className={styles.meta}>{meta}</p>}
            <h3 className={`mt-1.5 ${styles.title}`}>{story.title}</h3>
            <Field label="Problem" value={story.problem} styles={styles} />
            <Field label="What I contributed" value={story.whatIContributed} styles={styles} />
            <Field label="Why" value={story.whyIContributed} styles={styles} />
            <Field label="Impact" value={story.impact} styles={styles} />
            <Field label="What I learned" value={story.whatILearned} styles={styles} />
            {story.technologies && (
              <ul className="mt-3 flex flex-wrap gap-1.5" aria-label="Technologies">
                {story.technologies.split(",").map((tech) => tech.trim()).filter(Boolean).map((tech) => (
                  <li key={tech} className={styles.chip}>{tech}</li>
                ))}
              </ul>
            )}
            {(pr || issue) && (
              <div className="mt-4 flex flex-wrap gap-x-5 gap-y-2">
                {pr && <ExtLink href={pr} styles={styles}>Pull request</ExtLink>}
                {issue && <ExtLink href={issue} styles={styles}>Issue</ExtLink>}
              </div>
            )}
          </li>
        );
      })}
    </ul>
  );
}

function Integrations({ items, styles }: { items: PublicIntegration[]; styles: Styles }) {
  return (
    <ul className="flex flex-wrap gap-3">
      {items.map((integration) => {
        const url = safeUrl(integration.profileUrl);
        const label = `${providerLabel(integration.provider)} · ${integration.accountIdentifier}`;
        return (
          <li key={`${integration.provider}-${integration.accountIdentifier}`}>
            {url ? (
              <a
                href={url}
                target="_blank"
                rel="noopener noreferrer"
                className={`${styles.chip} inline-flex items-center gap-1.5 px-3 py-2`}
              >
                {label}
                <span className="sr-only">(opens in a new tab)</span>
                <ArrowUpRight size={13} aria-hidden />
              </a>
            ) : (
              <span className={`${styles.chip} inline-flex px-3 py-2`}>{label}</span>
            )}
          </li>
        );
      })}
    </ul>
  );
}

function EmptyState({ text, styles }: { text: string; styles: Styles }) {
  return (
    <div className={`${styles.card} p-8 text-center`}>
      <p className={styles.body}>{text}</p>
    </div>
  );
}

/* ------------------------------------------------------------------- main */

export type ModuleSectionKey =
  | "contributions"
  | "coding"
  | "research"
  | "lab"
  | "writing"
  | "profiles";

/** Whether one module section has anything to render (Phase 13 ordering). */
export function hasModuleSection(data: PublicPortfolio, key: ModuleSectionKey): boolean {
  switch (key) {
    case "contributions":
      return (data.stories ?? []).length > 0;
    case "coding":
      return (data.dsaProblems ?? []).length > 0;
    case "research":
      return visibleResearch(data).length > 0;
    case "lab":
      return (data.labExperiments ?? []).length > 0;
    case "writing":
      return visibleArticles(data).length > 0;
    case "profiles":
      return (data.integrations ?? []).length > 0;
  }
}

export function ModuleSections({
  data,
  variant,
  startIndex = 0,
  only,
  alwaysRender = false,
}: {
  data: PublicPortfolio;
  variant: ModuleVariant;
  /** OneAIOS section numbering continues from this offset. */
  startIndex?: number;
  /** Phase 13: render just this module section (homepage ordering). */
  only?: ModuleSectionKey;
  /**
   * Phase 18 (oneaios parity): render every legacy section even when
   * empty, with a visitor-appropriate empty state — never a stuck
   * "Loading..." and never owner-facing Admin CMS instructions.
   */
  alwaysRender?: boolean;
}) {
  const styles = stylesFor(variant);
  const articles = visibleArticles(data);
  const lab = data.labExperiments ?? [];
  const research = visibleResearch(data);
  const dsa = data.dsaProblems ?? [];
  const stories = data.stories ?? [];
  const integrations = data.integrations ?? [];

  let n = startIndex;
  const nextIndex = () =>
    variant === "oneaios" ? String(++n).padStart(2, "0") : null;

  const sections: { id: string; eyebrow: string; title: string; subtitle?: string; body: ReactNode }[] = [];
  // Legacy public-panel order (frontend/public/index.html):
  // Contribution Stories, Coding Journey & DSA, Research Hub,
  // Engineering Lab, Engineering Notes & Writing, connected profiles.
  if (stories.length > 0 || alwaysRender)
    sections.push({ id: "contributions", eyebrow: "Open Source", title: "Contribution Stories", subtitle: "Key engineering takeaways from open-source work.", body: stories.length > 0 ? <Stories items={stories} styles={styles} /> : <EmptyState text="No open-source contribution stories yet." styles={styles} /> });
  if (dsa.length > 0 || alwaysRender)
    sections.push({
      id: "coding",
      eyebrow: "DSA",
      title: "Coding Journey & DSA Notes",
      subtitle: "Algorithmic patterns & complexity notes.",
      body: (
        <div>
          <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
            <span className="text-xs font-bold uppercase tracking-wider text-ink">Featured Notes</span>
            {integrations.some((i) => /leetcode|geeksforgeeks|gfg/i.test(i.provider)) && (
              <span className="text-xs text-muted">LeetCode + GeeksforGeeks</span>
            )}
          </div>
          {dsa.length > 0 ? <Dsa items={dsa} styles={styles} /> : <EmptyState text="No DSA problem notes saved yet." styles={styles} />}
        </div>
      ),
    });
  if (research.length > 0 || alwaysRender)
    sections.push({ id: "research", eyebrow: "Research", title: "Research Hub", subtitle: "Systems architecture & AI pipeline notes.", body: research.length > 0 ? <Research items={research} styles={styles} /> : <EmptyState text="No research publications yet." styles={styles} /> });
  if (lab.length > 0 || alwaysRender)
    sections.push({ id: "lab", eyebrow: "Lab", title: "Engineering Lab", subtitle: "Rapid prototypes & technical experiments.", body: lab.length > 0 ? <Lab items={lab} styles={styles} /> : <EmptyState text="No engineering lab experiments yet." styles={styles} /> });
  if (articles.length > 0 || alwaysRender)
    sections.push({ id: "writing", eyebrow: "Writing", title: "Engineering Notes & Writing", subtitle: "Concise essays on backend & system design.", body: articles.length > 0 ? <Writing items={articles} styles={styles} username={data.username} /> : <EmptyState text="No engineering articles yet." styles={styles} /> });
  if (integrations.length > 0)
    sections.push({ id: "profiles", eyebrow: "Connected Platforms", title: "Connected Profiles", body: <Integrations items={integrations} styles={styles} /> });

  const visible = only ? sections.filter((section) => section.id === only) : sections;
  if (visible.length === 0) return null;

  return (
    <>
      {visible.map((section) => (
        <section key={section.id} id={section.id} aria-label={section.title} className="scroll-mt-24">
          {styles.sectionHead(nextIndex(), section.eyebrow, section.title, section.subtitle)}
          <div className={variant === "oneaios" ? "mt-6" : "mt-8"}>{section.body}</div>
        </section>
      ))}
    </>
  );
}
