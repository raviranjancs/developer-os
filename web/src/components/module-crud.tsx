"use client";

import { useCallback, useEffect, useState, type FormEvent } from "react";
import {
  Braces,
  Code2,
  ExternalLink,
  Github,
  Plug,
  RefreshCw,
  Trash2,
  type LucideIcon,
} from "lucide-react";
import { Alert, Spinner } from "@/components/ui";
import { CrudSection } from "@/components/crud";
import {
  dsaNotesApi,
  dsaProblemsApi,
  integrationsApi,
  storiesApi,
  type ContributionStory,
  type DsaProblem,
  type Integration,
  type IntegrationProvider,
} from "@/lib/api";

/**
 * Phase 10 module CRUD sections — one dashboard tab per module, each
 * with internal sub-tabs (status views) passed in as `view`. Every
 * section is real owner-scoped CRUD against /api/v1/me/*; published
 * entries appear on the public page after the next Showcase publish.
 */

const statusIs = (...statuses: string[]) => (item: Record<string, unknown>) =>
  typeof item.status === "string" && statuses.includes(item.status.toUpperCase());

export type WritingView = "articles" | "drafts" | "published";

export function WritingSection({ view }: { view: WritingView }) {
  return (
    <CrudSection
      key={view}
      segment="articles"
      title={view === "drafts" ? "Drafts" : view === "published" ? "Published articles" : "Articles"}
      description="Long-form engineering notes. Only PUBLISHED articles can appear on your public page; drafts and archived pieces stay private."
      addLabel="Add article"
      emptyText={
        view === "drafts"
          ? "No drafts. Start one with Add article."
          : view === "published"
            ? "Nothing published yet. Set an article's status to PUBLISHED."
            : "No articles yet. Write your first engineering note."
      }
      filter={
        view === "drafts"
          ? statusIs("DRAFT")
          : view === "published"
            ? statusIs("PUBLISHED")
            : undefined
      }
      titleKeys={["title"]}
      subtitleKeys={["status", "publishedAt", "readingTimeMinutes"]}
      fields={[
        { key: "title", label: "Title", required: true, placeholder: "How I cut p95 latency in half" },
        { key: "slug", label: "Slug", half: true, placeholder: "cutting-p95-latency", hint: "Optional URL slug." },
        {
          key: "status",
          label: "Status",
          type: "select",
          half: true,
          required: true,
          defaultValue: view === "published" ? "PUBLISHED" : "DRAFT",
          options: ["DRAFT", "PUBLISHED", "ARCHIVED"],
          hint: "Only PUBLISHED articles can appear on your public page.",
        },
        { key: "summary", label: "Summary", type: "textarea", rows: 3, placeholder: "One or two sentences shown in listings." },
        { key: "content", label: "Content", type: "textarea", rows: 12, placeholder: "Write the full article here. Plain text — line breaks are preserved." },
        { key: "coverImageUrl", label: "Cover image URL", type: "url", half: true, placeholder: "https://…" },
        { key: "readingTimeMinutes", label: "Reading time (minutes)", type: "number", half: true, placeholder: "6" },
      ]}
    />
  );
}

export type LabView = "experiments" | "backlog";

export function LabSection({ view }: { view: LabView }) {
  return (
    <CrudSection
      key={view}
      segment="lab"
      title={view === "backlog" ? "Ideas / Backlog" : "Experiments"}
      description={
        view === "backlog"
          ? "Your idea backlog, honestly labelled: experiments still ACTIVE or SHELVED for later. Completed work lives under Experiments."
          : "Experiments and prototypes — hypothesis, build, results, lessons. The builds that are not finished products yet, documented honestly."
      }
      addLabel={view === "backlog" ? "Add idea" : "Add experiment"}
      emptyText={
        view === "backlog"
          ? "Backlog is empty — no active or shelved experiments."
          : "No experiments yet. Log your first prototype or investigation."
      }
      filter={view === "backlog" ? statusIs("ACTIVE", "SHELVED") : undefined}
      titleKeys={["title"]}
      subtitleKeys={["status", "technologies", "conductedAt"]}
      fields={[
        { key: "title", label: "Title", required: true, placeholder: "Redis cache stampede simulation" },
        { key: "slug", label: "Slug", half: true, placeholder: "cache-stampede-simulation", hint: "Optional URL slug." },
        {
          key: "status",
          label: "Status",
          type: "select",
          half: true,
          required: true,
          defaultValue: view === "backlog" ? "SHELVED" : "ACTIVE",
          options: ["ACTIVE", "COMPLETED", "SHELVED"],
        },
        { key: "objective", label: "Objective", type: "textarea", rows: 3, placeholder: "What were you trying to prove or learn?" },
        { key: "description", label: "Description", type: "textarea", rows: 5, placeholder: "How the experiment was set up and run." },
        { key: "technologies", label: "Technologies", half: true, placeholder: "Spring Boot, Redis, k6" },
        { key: "progress", label: "Progress (0–100)", type: "number", half: true, placeholder: "60" },
        { key: "results", label: "Results", type: "textarea", rows: 4, placeholder: "What actually happened — numbers where you have them." },
        { key: "lessonsLearned", label: "Lessons learned", type: "textarea", rows: 4, placeholder: "What you would do differently next time." },
        { key: "githubUrl", label: "GitHub URL", type: "url", half: true, placeholder: "https://github.com/…" },
        { key: "demoUrl", label: "Demo URL", type: "url", half: true, placeholder: "https://…" },
        { key: "conductedAt", label: "Conducted on", type: "date", half: true },
      ]}
    />
  );
}

export type ResearchView = "papers" | "in-progress" | "published";

export function ResearchSection({ view }: { view: ResearchView }) {
  return (
    <CrudSection
      key={view}
      segment="research"
      title={view === "in-progress" ? "In progress" : view === "published" ? "Published research" : "Papers"}
      description="Papers, investigations, and deep-dives under your name. In Progress covers IN_PROGRESS and SUBMITTED work."
      addLabel="Add research"
      emptyText={
        view === "in-progress"
          ? "Nothing in progress. Start an investigation with Add research."
          : view === "published"
            ? "Nothing published yet. Set an entry's status to PUBLISHED."
            : "No research entries yet. Add a paper or investigation."
      }
      filter={
        view === "in-progress"
          ? statusIs("IN_PROGRESS", "SUBMITTED")
          : view === "published"
            ? statusIs("PUBLISHED")
            : undefined
      }
      titleKeys={["title"]}
      subtitleKeys={["status", "publication", "publishedDate"]}
      fields={[
        { key: "title", label: "Title", required: true, placeholder: "Adaptive retry budgets in microservice meshes" },
        { key: "slug", label: "Slug", half: true, placeholder: "adaptive-retry-budgets", hint: "Optional URL slug." },
        {
          key: "status",
          label: "Status",
          type: "select",
          half: true,
          required: true,
          defaultValue: view === "published" ? "PUBLISHED" : "IN_PROGRESS",
          options: ["IN_PROGRESS", "SUBMITTED", "PUBLISHED", "ARCHIVED"],
        },
        { key: "authors", label: "Authors", placeholder: "Your Name, Co-author Name" },
        { key: "abstractText", label: "Abstract", type: "textarea", rows: 5, placeholder: "The short version: problem, approach, finding." },
        { key: "methodology", label: "Methodology", type: "textarea", rows: 4, placeholder: "How the work was done." },
        { key: "results", label: "Results", type: "textarea", rows: 4, placeholder: "What the work found." },
        { key: "publication", label: "Publication / venue", half: true, placeholder: "Journal or conference name" },
        { key: "publishedDate", label: "Published date", type: "date", half: true },
        { key: "doi", label: "DOI", half: true, placeholder: "10.1000/xyz123" },
        { key: "pdfUrl", label: "PDF URL", type: "url", half: true, placeholder: "https://…" },
        { key: "githubUrl", label: "GitHub URL", type: "url", half: true, placeholder: "https://github.com/…" },
      ]}
    />
  );
}

export type DsaView = "notes" | "problems" | "progress";

export function DsaSection({ view }: { view: DsaView }) {
  // Problem list feeds the note form's problem picker; refreshed whenever
  // the problems section loads or changes.
  const [problems, setProblems] = useState<DsaProblem[]>([]);

  const refreshProblems = useCallback(() => {
    dsaProblemsApi
      .list()
      .then((data) => setProblems(Array.isArray(data) ? data : []))
      .catch(() => setProblems([]));
  }, []);

  useEffect(refreshProblems, [refreshProblems]);

  const problemOptions = problems
    .filter((p) => p.id !== undefined)
    .map((p) => ({
      value: String(p.id),
      label: [p.title, p.platform, p.difficulty].filter(Boolean).join(" · "),
    }));

  if (view === "progress") return <DsaProgress />;

  return (
    <div className="space-y-12">
      {view === "problems" && (
      <CrudSection
        segment="dsa-problems"
        title="Problems"
        description="Solved problems from LeetCode, GeeksforGeeks, or anywhere else."
        addLabel="Add problem"
        emptyText="No problems yet. Add the first one you solved."
        titleKeys={["title"]}
        subtitleKeys={["platform", "difficulty", "externalId"]}
        onChanged={refreshProblems}
        fields={[
          { key: "title", label: "Title", required: true, placeholder: "Two Sum" },
          { key: "platform", label: "Platform", half: true, placeholder: "LeetCode", hint: "e.g. LeetCode, GeeksforGeeks, Codeforces." },
          { key: "difficulty", label: "Difficulty", half: true, placeholder: "Easy", hint: "e.g. Easy, Medium, Hard." },
          { key: "externalId", label: "Problem ID on platform", half: true, placeholder: "1" },
          { key: "slug", label: "Slug", half: true, placeholder: "two-sum", hint: "Optional URL slug." },
          { key: "problemUrl", label: "Problem URL", type: "url", placeholder: "https://leetcode.com/problems/two-sum/" },
        ]}
      />
      )}
      {view === "notes" && (
      <CrudSection
        segment="dsa-notes"
        title="Solution notes"
        description="Your approach per problem: pattern, complexity, code, and the reasoning."
        addLabel="Add note"
        emptyText={
          problems.length === 0
            ? "Add a problem in the Problems tab first, then attach solution notes to it."
            : "No solution notes yet. Document how you solved a problem."
        }
        titleKeys={["pattern", "explanation"]}
        subtitleKeys={["timeComplexity", "spaceComplexity"]}
        fields={[
          {
            key: "problemId",
            label: "Problem",
            type: "select",
            required: true,
            options: problemOptions,
            hint: problems.length === 0 ? "Add a problem in the Problems tab first." : undefined,
          },
          { key: "pattern", label: "Pattern", half: true, placeholder: "Hash map complement lookup" },
          { key: "timeComplexity", label: "Time complexity", half: true, mono: true, placeholder: "O(n)" },
          { key: "spaceComplexity", label: "Space complexity", half: true, mono: true, placeholder: "O(n)" },
          { key: "explanation", label: "Explanation", type: "textarea", rows: 4, placeholder: "Why this approach works, and the edge cases you handled." },
          { key: "solutionCode", label: "Solution code", type: "textarea", rows: 10, mono: true, placeholder: "// Paste your solution" },
        ]}
      />
      )}
    </div>
  );
}

/** Real DSA progress: counts from your own problems and notes only. */
function DsaProgress() {
  const [problems, setProblems] = useState<DsaProblem[] | null>(null);
  const [noteCount, setNoteCount] = useState<number | null>(null);
  const [notedProblems, setNotedProblems] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let live = true;
    Promise.all([dsaProblemsApi.list(), dsaNotesApi.list()])
      .then(([problemData, noteData]) => {
        if (!live) return;
        setProblems(Array.isArray(problemData) ? problemData : []);
        const notes = Array.isArray(noteData) ? noteData : [];
        setNoteCount(notes.length);
        setNotedProblems(new Set(notes.map((n) => String(n.problemId))).size);
      })
      .catch((e) => live && setError(e instanceof Error ? e.message : "Could not load DSA progress."));
    return () => {
      live = false;
    };
  }, []);

  if (error) return <Alert kind="error">{error}</Alert>;
  if (problems === null) return <Spinner label="Counting your DSA practice…" />;

  const countBy = (key: "difficulty" | "platform") => {
    const counts = new Map<string, number>();
    for (const problem of problems) {
      const label = (problem[key] ?? "").trim() || "Unspecified";
      counts.set(label, (counts.get(label) ?? 0) + 1);
    }
    return [...counts.entries()].sort((a, b) => b[1] - a[1]);
  };
  const byDifficulty = countBy("difficulty");
  const byPlatform = countBy("platform");
  const max = Math.max(1, ...byDifficulty.map(([, n]) => n), ...byPlatform.map(([, n]) => n));

  const bars = (title: string, rows: [string, number][]) => (
    <div className="card p-5">
      <h3 className="font-heading text-base font-semibold">{title}</h3>
      {rows.length === 0 ? (
        <p className="mt-2 text-sm text-muted">No problems logged yet.</p>
      ) : (
        <ul className="mt-4 space-y-3">
          {rows.map(([label, count]) => (
            <li key={label}>
              <div className="flex items-baseline justify-between gap-3 text-sm">
                <span className="font-medium">{label}</span>
                <span className="font-mono text-xs text-muted">{count}</span>
              </div>
              <div className="mt-1 h-1.5 overflow-hidden rounded-full bg-line" role="progressbar" aria-valuenow={count} aria-valuemin={0} aria-valuemax={max} aria-label={`${label}: ${count} problems`}>
                <div className="h-full rounded-full bg-accent" style={{ width: `${(count / max) * 100}%` }} />
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  );

  return (
    <div className="space-y-6">
      <div>
        <h2 className="font-serif text-2xl tracking-tight">Progress</h2>
        <p className="mt-1 max-w-lg text-sm leading-relaxed text-muted">
          Counted from the problems and notes you logged here — not synced from
          LeetCode or GeeksforGeeks, and never estimated.
        </p>
      </div>
      <dl className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        {[
          ["Problems logged", problems.length],
          ["Solution notes", noteCount ?? 0],
          ["Problems with notes", notedProblems ?? 0],
          ["Platforms", byPlatform.length],
        ].map(([label, value]) => (
          <div key={label} className="rounded-xl border border-line bg-raised p-4">
            <dd className="font-mono text-xl font-bold tracking-tight text-white">{value}</dd>
            <dt className="mt-1 font-mono text-[10px] uppercase tracking-[0.18em] text-faint">{label}</dt>
          </div>
        ))}
      </dl>
      <div className="grid gap-4 md:grid-cols-2">
        {bars("By difficulty", byDifficulty)}
        {bars("By platform", byPlatform)}
      </div>
    </div>
  );
}

export type StoriesView = "all" | "by-repository";

export function StoriesSection({ view }: { view: StoriesView }) {
  if (view === "by-repository") return <StoriesByRepository />;
  return (
    <CrudSection
      segment="stories"
      title="All stories"
      description="Open-source contributions told properly: the problem, what you shipped, why, and what it changed. One entry per contribution worth talking about in an interview."
      addLabel="Add story"
      emptyText="No contribution stories yet. Add your first merged PR story."
      titleKeys={["title"]}
      subtitleKeys={["repository", "contributionDate"]}
      fields={[
        { key: "title", label: "Title", required: true, placeholder: "Fixed connection-pool leak in the HTTP client" },
        { key: "repository", label: "Repository", half: true, placeholder: "owner/repository" },
        { key: "contributionDate", label: "Contribution date", type: "date", half: true },
        { key: "problem", label: "The problem", type: "textarea", rows: 3, placeholder: "What was broken or missing, and who felt it?" },
        { key: "whatIContributed", label: "What I contributed", type: "textarea", rows: 4, placeholder: "The change you actually made." },
        { key: "whyIContributed", label: "Why I contributed", type: "textarea", rows: 3, placeholder: "What motivated the work?" },
        { key: "impact", label: "Impact", type: "textarea", rows: 3, placeholder: "What changed because of it — merged, released, adopted?" },
        { key: "whatILearned", label: "What I learned", type: "textarea", rows: 3, placeholder: "The lesson you took away." },
        { key: "technologies", label: "Technologies", placeholder: "Java, Netty, JUnit" },
        { key: "prUrl", label: "Pull request URL", type: "url", half: true, placeholder: "https://github.com/…/pull/…" },
        { key: "issueUrl", label: "Issue URL", type: "url", half: true, placeholder: "https://github.com/…/issues/…" },
      ]}
    />
  );
}

/** Stories grouped by repository (stories have no status field, so this
 *  grouping view replaces any fake draft/published split). Read-only —
 *  editing happens in the All stories tab. */
function StoriesByRepository() {
  const [stories, setStories] = useState<ContributionStory[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let live = true;
    storiesApi
      .list()
      .then((data) => live && setStories(Array.isArray(data) ? data : []))
      .catch((e) => live && setError(e instanceof Error ? e.message : "Could not load stories."));
    return () => {
      live = false;
    };
  }, []);

  if (error) return <Alert kind="error">{error}</Alert>;
  if (stories === null) return <Spinner label="Loading stories…" />;

  const groups = new Map<string, ContributionStory[]>();
  for (const story of stories) {
    const repo = (story.repository ?? "").trim() || "No repository recorded";
    groups.set(repo, [...(groups.get(repo) ?? []), story]);
  }

  return (
    <div className="space-y-6">
      <div>
        <h2 className="font-serif text-2xl tracking-tight">By repository</h2>
        <p className="mt-1 max-w-lg text-sm leading-relaxed text-muted">
          {stories.length} {stories.length === 1 ? "story" : "stories"} across{" "}
          {groups.size} {groups.size === 1 ? "repository" : "repositories"}. Edit
          entries in the All stories tab.
        </p>
      </div>
      {stories.length === 0 ? (
        <div className="rounded-xl border border-dashed border-line px-5 py-8 text-center text-sm text-muted">
          No contribution stories yet. Add your first merged PR story in All stories.
        </div>
      ) : (
        [...groups.entries()].map(([repo, items]) => (
          <section key={repo} aria-label={`Stories in ${repo}`} className="card p-5">
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <h3 className="font-mono text-sm font-semibold">{repo}</h3>
              <span className="badge">{items.length} {items.length === 1 ? "story" : "stories"}</span>
            </div>
            <ul className="mt-3 divide-y divide-line">
              {items.map((story, i) => (
                <li key={String(story.id ?? i)} className="flex flex-wrap items-baseline justify-between gap-2 py-3">
                  <span className="text-sm font-medium">{story.title}</span>
                  <span className="flex items-center gap-3 font-mono text-[11px] uppercase tracking-wider text-faint">
                    {story.contributionDate}
                    {story.prUrl && /^https?:\/\//i.test(story.prUrl) && (
                      <a href={story.prUrl} target="_blank" rel="noopener noreferrer" className="inline-flex items-center gap-1 text-accent hover:underline">
                        PR <ExternalLink size={12} aria-hidden />
                        <span className="sr-only">(opens in a new tab)</span>
                      </a>
                    )}
                  </span>
                </li>
              ))}
            </ul>
          </section>
        ))
      )}
    </div>
  );
}

/* ------------------------------------------------------------ integrations */

interface ProviderMeta {
  provider: IntegrationProvider;
  name: string;
  icon: LucideIcon;
  blurb: string;
  placeholder: string;
}

const PROVIDERS: ProviderMeta[] = [
  {
    provider: "GITHUB",
    name: "GitHub",
    icon: Github,
    blurb: "Link your GitHub profile from your public page.",
    placeholder: "your-github-username",
  },
  {
    provider: "LEETCODE",
    name: "LeetCode",
    icon: Code2,
    blurb: "Link your LeetCode profile next to your DSA practice.",
    placeholder: "your-leetcode-username",
  },
  {
    provider: "GFG",
    name: "GeeksforGeeks",
    icon: Braces,
    blurb: "Link your GeeksforGeeks profile next to your DSA practice.",
    placeholder: "your-gfg-username",
  },
];

function formatSync(value: string | null | undefined): string | null {
  if (!value) return null;
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

export function IntegrationsSection({ provider }: { provider: IntegrationProvider }) {
  const [items, setItems] = useState<Integration[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const data = await integrationsApi.list();
      setItems(Array.isArray(data) ? data : []);
      setError(null);
    } catch (e) {
      setItems([]);
      setError(e instanceof Error ? e.message : "Could not load integrations.");
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <div className="space-y-6">
      <div>
        <h2 className="font-serif text-2xl tracking-tight">Integrations</h2>
        <p className="mt-1 max-w-lg text-sm leading-relaxed text-muted">
          Connect your coding-platform usernames so your public page links straight
          to your profiles. Enabled integrations are included the next time you
          publish your Showcase.
        </p>
      </div>
      <div className="card flex items-start gap-4 p-5">
        <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-[10px] border border-line bg-raised text-accent">
          <Plug size={22} aria-hidden />
        </span>
        <p className="text-sm leading-relaxed text-muted">
          <span className="font-semibold text-ink">How it works:</span> connect a
          username, click <span className="font-semibold text-ink">Sync Now</span> to
          fetch your real platform stats, then re-publish from Homepage Builder —
          stat cards and the contribution heatmap then appear in the Activity
          section of your public page.
        </p>
      </div>

      {error && <Alert kind="error">{error}</Alert>}
      {items === null ? (
        <Spinner label="Loading integrations…" />
      ) : (
        <div className="max-w-xl">
          {PROVIDERS.filter((meta) => meta.provider === provider).map((meta) => (
            <ProviderCard
              key={meta.provider}
              meta={meta}
              saved={items.find((i) => i.provider === meta.provider) ?? null}
              onChanged={load}
            />
          ))}
        </div>
      )}
    </div>
  );
}

function ProviderCard({
  meta,
  saved,
  onChanged,
}: {
  meta: ProviderMeta;
  saved: Integration | null;
  onChanged: () => Promise<void>;
}) {
  const [username, setUsername] = useState(saved?.accountIdentifier ?? "");
  const [enabled, setEnabled] = useState(saved?.enabled ?? true);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [confirmingRemove, setConfirmingRemove] = useState(false);
  const [syncing, setSyncing] = useState(false);
  const [localLastSyncAt, setLocalLastSyncAt] = useState<string | null>(null);

  // Keep the form in step with the saved row after load/save/remove.
  useEffect(() => {
    setUsername(saved?.accountIdentifier ?? "");
    setEnabled(saved?.enabled ?? true);
  }, [saved?.accountIdentifier, saved?.enabled]);

  const Icon = meta.icon;
  const inputId = `integration-${meta.provider.toLowerCase()}`;
  const lastSync = formatSync(localLastSyncAt ?? saved?.lastSyncAt);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    const accountIdentifier = username.trim();
    if (!accountIdentifier) {
      setError("Enter your username first.");
      return;
    }
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await integrationsApi.put(meta.provider, { accountIdentifier, enabled });
      setNotice(
        saved
          ? "Integration updated. Click Sync Now, then re-publish from Homepage Builder to update your public page."
          : `${meta.name} connected. Click Sync Now to fetch your stats, then re-publish from Homepage Builder so they appear on your public page.`,
      );
      await onChanged();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not save. Please try again.");
    } finally {
      setBusy(false);
    }
  }

  async function onSync() {
    setSyncing(true);
    setError(null);
    setNotice(null);
    try {
      const result = (await integrationsApi.sync(meta.provider)) as
        | { message?: string; status?: string; synced?: boolean; stale?: boolean; fetchedAt?: string | null }
        | null;
      const base = result?.message ?? result?.status ?? `${meta.name} sync completed.`;
      setNotice(
        result?.synced
          ? `${base} Re-publish from Homepage Builder to show the latest stats on your public page.`
          : base,
      );
      if (result?.fetchedAt) setLocalLastSyncAt(result.fetchedAt);
      await onChanged();
    } catch (err) {
      // Backend reports provider outcomes in-band; HTTP errors are real failures.
      setError(err instanceof Error ? err.message : "Sync failed. Please try again.");
    } finally {
      setSyncing(false);
    }
  }

  async function onRemove() {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await integrationsApi.remove(meta.provider);
      setConfirmingRemove(false);
      setNotice(`${meta.name} disconnected.`);
      await onChanged();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not disconnect. Please try again.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <section aria-label={`${meta.name} integration`} className="card flex flex-col p-5">
      <div className="flex items-start justify-between gap-3">
        <span className="flex h-11 w-11 items-center justify-center rounded-[10px] border border-line bg-raised text-accent">
          <Icon size={22} aria-hidden />
        </span>
        <span className="badge">
          {saved ? (saved.enabled ? "Connected" : "Connected · disabled") : "Not connected"}
        </span>
      </div>
      <h3 className="mt-4 font-heading text-lg font-semibold">{meta.name}</h3>
      <p className="mt-1 text-sm leading-relaxed text-muted">{meta.blurb}</p>

      {saved?.profileUrl && /^https?:\/\//i.test(saved.profileUrl.trim()) && (
        <a
          href={saved.profileUrl.trim()}
          target="_blank"
          rel="noopener noreferrer"
          className="mt-3 inline-flex items-center gap-1.5 break-all font-mono text-xs text-accent hover:underline"
        >
          {saved.profileUrl}
          <ExternalLink size={13} aria-hidden />
          <span className="sr-only">(opens in a new tab)</span>
        </a>
      )}
      {saved && (
        <p className="mt-2 font-mono text-[11px] uppercase tracking-wider text-faint">
          {lastSync ? `Last synced ${lastSync}` : "Not synced yet — click Sync Now"}
        </p>
      )}

      <form onSubmit={onSubmit} className="mt-4 flex flex-1 flex-col">
        <label className="label" htmlFor={inputId}>
          {meta.name} username
        </label>
        <input
          id={inputId}
          type="text"
          autoComplete="off"
          placeholder={meta.placeholder}
          value={username}
          onChange={(e) => setUsername(e.target.value)}
          className="input font-mono text-[13px]"
        />
        <label
          htmlFor={`${inputId}-enabled`}
          className="mt-3 flex cursor-pointer items-center gap-2.5 text-sm font-medium"
        >
          <input
            id={`${inputId}-enabled`}
            type="checkbox"
            checked={enabled}
            onChange={(e) => setEnabled(e.target.checked)}
            className="h-4 w-4 accent-[rgb(var(--accent))]"
          />
          Show on my public page
        </label>

        <div className="mt-4 space-y-3">
          {error && <Alert kind="error">{error}</Alert>}
          {notice && !error && <Alert kind="success">{notice}</Alert>}
        </div>

        <div className="mt-auto flex flex-wrap gap-2.5 pt-5">
          <button type="submit" className="btn-primary px-4 py-2" disabled={busy}>
            {busy ? "Saving…" : saved ? "Update" : "Connect"}
          </button>
          {saved && (
            <button
              type="button"
              onClick={() => void onSync()}
              disabled={syncing || busy || !saved.enabled}
              title={saved.enabled ? `Fetch latest ${meta.name} stats` : "Enable this integration to sync"}
              className="btn-ghost px-4 py-2 disabled:opacity-50"
            >
              <RefreshCw size={15} aria-hidden className={syncing ? "animate-spin" : ""} />
              {syncing ? "Syncing…" : "Sync Now"}
            </button>
          )}
          {saved &&
            (confirmingRemove ? (
              <>
                <button type="button" className="btn-danger px-4 py-2" onClick={onRemove} disabled={busy}>
                  {busy ? "Removing…" : "Confirm disconnect"}
                </button>
                <button
                  type="button"
                  className="btn-ghost px-4 py-2"
                  onClick={() => setConfirmingRemove(false)}
                  disabled={busy}
                >
                  Keep
                </button>
              </>
            ) : (
              <button
                type="button"
                className="btn-ghost px-4 py-2 text-danger"
                onClick={() => setConfirmingRemove(true)}
                disabled={busy}
              >
                <Trash2 size={15} aria-hidden /> Disconnect
              </button>
            ))}
        </div>
      </form>
    </section>
  );
}
