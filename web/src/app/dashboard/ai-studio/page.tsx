"use client";

import { useCallback, useEffect, useState, type FormEvent } from "react";
import Link from "next/link";
import {
  Briefcase,
  Check,
  CheckCircle2,
  ClipboardCheck,
  Copy,
  KeyRound,
  Loader2,
  Search,
  Sparkles,
  Trash2,
  Type,
  UserRound,
  Wrench,
  X,
  XCircle,
  type LucideIcon,
} from "lucide-react";
import {
  aiApi,
  ApiError,
  compact,
  projectsApi,
  skillsApi,
  type AiFeature,
  type AiGenerateResult,
  type AiUsage,
  type Project,
} from "@/lib/api";
import { Alert, Field, PageHeading, Spinner } from "@/components/ui";

/**
 * AI Studio (Phase 7): AI-generated suggestions for the Showcase —
 * bio, headline, project descriptions, skills, a portfolio review, and
 * SEO. Nothing here writes to the user's content on its own: every
 * suggestion is labelled AI-generated and only lands when the user
 * explicitly applies it (bio/headline via /me/ai/apply, project
 * description via the existing project update, skills via the existing
 * skills create). Usage is plan-limited on the platform key; a
 * bring-your-own-key (BYOK) key is stored encrypted server-side and its
 * generations are not counted against platform credits.
 */

const TONES = ["professional", "warm", "concise", "bold", "friendly"] as const;

type ApplyKind = "bio" | "headline" | "project" | "skill" | "copy";

interface SectionDef {
  feature: AiFeature;
  title: string;
  description: string;
  icon: LucideIcon;
  applyKind: ApplyKind;
  /** Show the tone picker (writing features). */
  tone: boolean;
  instructionsPlaceholder: string;
  generateLabel: string;
}

const SECTIONS: SectionDef[] = [
  {
    feature: "bio-writer",
    title: "Bio writer",
    description:
      "Draft bios written from your profile, projects, and experience. Apply one to replace your current bio, or copy and edit it yourself.",
    icon: UserRound,
    applyKind: "bio",
    tone: true,
    instructionsPlaceholder: "Optional: e.g. emphasise backend systems, keep it first-person…",
    generateLabel: "Generate bio suggestions",
  },
  {
    feature: "headline-generator",
    title: "Headline generator",
    description:
      "One-line headlines for the masthead of your public page — what you build, and for whom.",
    icon: Type,
    applyKind: "headline",
    tone: true,
    instructionsPlaceholder: "Optional: e.g. mention open source, avoid buzzwords…",
    generateLabel: "Generate headline suggestions",
  },
  {
    feature: "project-description",
    title: "Project description",
    description:
      "A fuller write-up for one of your projects, drafted from what you have already entered. Applying replaces that project's full description.",
    icon: Briefcase,
    applyKind: "project",
    tone: true,
    instructionsPlaceholder: "Optional: e.g. lead with the outcome, name the stack…",
    generateLabel: "Generate description suggestions",
  },
  {
    feature: "skill-suggestions",
    title: "Skill suggestions",
    description:
      "Skills your projects and experience suggest you have, but have not listed yet. Add the ones that are true — you set the category and proficiency.",
    icon: Wrench,
    applyKind: "skill",
    tone: false,
    instructionsPlaceholder: "Optional: e.g. focus on tools I use in production…",
    generateLabel: "Suggest skills",
  },
  {
    feature: "portfolio-review",
    title: "Portfolio review",
    description:
      "A scored review of your Showcase as it stands: what is working, what is missing, and what to fix first.",
    icon: ClipboardCheck,
    applyKind: "copy",
    tone: false,
    instructionsPlaceholder: "Optional: e.g. review it as a hiring manager for backend roles…",
    generateLabel: "Review my portfolio",
  },
  {
    feature: "seo-suggestions",
    title: "SEO suggestions",
    description:
      "Title, description, and keyword suggestions so search engines describe your public page the way you would.",
    icon: Search,
    applyKind: "copy",
    tone: false,
    instructionsPlaceholder: "Optional: e.g. target searches for freelance backend work…",
    generateLabel: "Generate SEO suggestions",
  },
];

interface SuggestionItem {
  id: number;
  title: string;
  text: string;
  applied: boolean;
}

type SectionErrorKind = "not-configured" | "limit" | "provider" | "generic";

interface SectionError {
  kind: SectionErrorKind;
  message: string;
}

function toSectionError(err: unknown): SectionError {
  if (err instanceof ApiError) {
    if (err.code === "AI_NOT_CONFIGURED" || err.status === 503) {
      return {
        kind: "not-configured",
        message:
          "AI is not configured on the platform yet, and no personal key is saved. Add your own provider key below to use AI Studio now.",
      };
    }
    if (err.code === "AI_LIMIT_REACHED" || err.status === 429) {
      return {
        kind: "limit",
        message:
          "You have reached your plan's AI limit for now. It resets with the period shown in the usage meter — or add your own provider key below, whose generations are not counted against platform credits.",
      };
    }
    return {
      kind: "provider",
      message: `The AI provider could not complete that request. ${err.message} Nothing was changed — try again in a moment.`,
    };
  }
  return {
    kind: "generic",
    message: "Something went wrong generating suggestions. Nothing was changed — please try again.",
  };
}

/* ------------------------------------------------------------ usage meter */

function UsageBar({ label, used, limit }: { label: string; used: number; limit: number }) {
  const percent = limit > 0 ? Math.max(0, Math.min(100, Math.round((used / limit) * 100))) : 0;
  const full = limit > 0 && used >= limit;
  return (
    <div>
      <div className="flex items-baseline justify-between gap-2">
        <p className="font-mono text-[11px] uppercase tracking-wider text-faint">{label}</p>
        <p className="font-mono text-sm">
          {used}
          <span className="text-faint"> / {limit > 0 ? limit : "—"}</span>
        </p>
      </div>
      <div
        className="mt-2 h-2 overflow-hidden rounded-full bg-line"
        role="progressbar"
        aria-valuenow={used}
        aria-valuemin={0}
        aria-valuemax={limit > 0 ? limit : undefined}
        aria-label={`${label}: ${used} of ${limit} used`}
      >
        <div
          className={`h-full rounded-full transition-all ${full ? "bg-danger" : "bg-accent"}`}
          style={{ width: `${percent}%` }}
        />
      </div>
    </div>
  );
}

function UsageMeter({ usage }: { usage: AiUsage }) {
  const isPro = usage.plan === "pro";
  return (
    <section className="card p-6" aria-label="AI usage">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h2 className="font-serif text-2xl tracking-tight">Usage</h2>
        <div className="flex flex-wrap items-center gap-2">
          <span className={`badge ${isPro ? "border-accent/40 text-accent" : ""}`}>
            {isPro ? "Pro plan" : "Free plan"}
          </span>
          {usage.byokConfigured ? (
            <span className="badge border-accent/40 text-accent">
              <KeyRound size={11} aria-hidden /> Your key
              {usage.byokMasked ? ` · ${usage.byokMasked}` : ""}
            </span>
          ) : usage.configured ? (
            <span className="badge">Platform credits</span>
          ) : (
            <span className="badge">Not configured</span>
          )}
        </div>
      </div>
      <div className="mt-5 grid gap-5 sm:grid-cols-2">
        <UsageBar label="Today" used={usage.usedToday} limit={usage.limitToday} />
        <UsageBar label="This month" used={usage.usedThisMonth} limit={usage.limitThisMonth} />
      </div>
      <p className="mt-4 text-sm leading-relaxed text-muted">
        {usage.byokConfigured
          ? "Your own provider key is active, so generations run on your key and are not counted against platform credits. The meter above shows platform-credit usage only."
          : usage.configured
            ? `Generations run on the platform provider${usage.provider ? ` (${usage.provider})` : ""} and count against your ${isPro ? "Pro" : "Free"} plan limits. Add your own key below to generate without using platform credits.`
            : "No platform AI provider is configured yet. Add your own provider key below and AI Studio runs on your key instead."}
      </p>
    </section>
  );
}

/* ---------------------------------------------------------- feature cards */

function ReviewSummary({ result }: { result: AiGenerateResult }) {
  const review = result.review;
  if (!review) return null;
  // Contract does not state the scale; scores above 10 are read as /100,
  // smaller ones as /10, so the bar stays honest either way.
  const outOf = review.score > 10 ? 100 : 10;
  const percent = Math.max(0, Math.min(100, (review.score / outOf) * 100));
  return (
    <div className="rounded-xl border border-line bg-bg px-5 py-4">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <p className="eyebrow">Portfolio score</p>
        <p className="font-serif text-3xl leading-none">
          {review.score}
          <span className="text-base text-faint"> / {outOf}</span>
        </p>
      </div>
      <div
        className="mt-3 h-2 overflow-hidden rounded-full bg-line"
        role="progressbar"
        aria-valuenow={review.score}
        aria-valuemin={0}
        aria-valuemax={outOf}
        aria-label={`Portfolio score ${review.score} of ${outOf}`}
      >
        <div className="h-full rounded-full bg-accent transition-all" style={{ width: `${percent}%` }} />
      </div>
      {review.checks.length > 0 && (
        <ul className="mt-4 space-y-2.5">
          {review.checks.map((check) => (
            <li key={check.key} className="flex items-start gap-2.5 text-sm leading-relaxed">
              {check.passed ? (
                <CheckCircle2 size={16} className="mt-0.5 shrink-0 text-success" aria-hidden />
              ) : (
                <XCircle size={16} className="mt-0.5 shrink-0 text-danger" aria-hidden />
              )}
              <span>
                <span className="font-medium">{check.label}</span>
                <span className="sr-only">{check.passed ? " (passed)" : " (needs work)"}</span>
                {check.detail && <span className="text-muted"> — {check.detail}</span>}
              </span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

interface FeatureSectionProps {
  def: SectionDef;
  /** Why generation is unavailable right now, or null when it can run. */
  disabledReason: string | null;
  projects: Project[];
  projectsError: string | null;
  onUsageChanged: () => void;
}

function FeatureSection({
  def,
  disabledReason,
  projects,
  projectsError,
  onUsageChanged,
}: FeatureSectionProps) {
  const [tone, setTone] = useState("");
  const [instructions, setInstructions] = useState("");
  const [projectId, setProjectId] = useState<string>("");
  const [generating, setGenerating] = useState(false);
  const [error, setError] = useState<SectionError | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [result, setResult] = useState<AiGenerateResult | null>(null);
  const [suggestions, setSuggestions] = useState<SuggestionItem[]>([]);
  const [confirmingId, setConfirmingId] = useState<number | null>(null);
  const [applyingId, setApplyingId] = useState<number | null>(null);
  const [copiedId, setCopiedId] = useState<number | null>(null);
  const [skillDraft, setSkillDraft] = useState<{
    id: number;
    name: string;
    category: string;
    proficiency: string;
  } | null>(null);

  const isProject = def.applyKind === "project";
  const selectedProject =
    projects.find((p) => String(p.id) === projectId) ?? null;

  useEffect(() => {
    if (isProject && !projectId && projects.length > 0) {
      setProjectId(String(projects[0].id ?? ""));
    }
  }, [isProject, projectId, projects]);

  const canGenerate =
    !generating && !disabledReason && (!isProject || selectedProject !== null);

  async function generate() {
    setGenerating(true);
    setError(null);
    setNotice(null);
    setConfirmingId(null);
    setSkillDraft(null);
    setCopiedId(null);
    try {
      const res = await aiApi.generate(def.feature, {
        ...(isProject && selectedProject?.id !== undefined
          ? { projectId: selectedProject.id }
          : {}),
        ...(def.tone && tone ? { tone } : {}),
        ...(instructions.trim() ? { instructions: instructions.trim() } : {}),
      });
      setResult(res);
      setSuggestions(
        (res.suggestions ?? []).map((s, i) => ({
          id: i,
          title: s.title ?? "",
          text: s.text ?? "",
          applied: false,
        })),
      );
      if (res.configured === false) {
        setError({
          kind: "not-configured",
          message:
            "The backend reports AI is not configured. Add your own provider key below to generate suggestions.",
        });
      }
    } catch (err) {
      setResult(null);
      setSuggestions([]);
      setError(toSectionError(err));
    } finally {
      setGenerating(false);
      onUsageChanged();
    }
  }

  async function copySuggestion(item: SuggestionItem) {
    try {
      await navigator.clipboard.writeText(item.text || item.title);
      setCopiedId(item.id);
    } catch {
      setError({
        kind: "generic",
        message: "Copy failed in this browser — select the suggestion text and copy it manually.",
      });
    }
  }

  function markApplied(id: number, message: string) {
    setSuggestions((prev) =>
      prev.map((s) => (s.id === id ? { ...s, applied: true } : s)),
    );
    setConfirmingId(null);
    setSkillDraft(null);
    setNotice(message);
  }

  async function applyConfirmed(item: SuggestionItem) {
    setApplyingId(item.id);
    setError(null);
    try {
      if (def.applyKind === "bio" || def.applyKind === "headline") {
        await aiApi.apply(def.applyKind, item.text);
        markApplied(
          item.id,
          `Applied — your ${def.applyKind} now uses this suggestion. It is saved to your draft; re-publish from the Showcase editor to update your public page.`,
        );
      } else if (def.applyKind === "project" && selectedProject?.id !== undefined) {
        // Existing project update API; send the project's current fields
        // with the new full description so nothing else is disturbed.
        const {
          title,
          slug,
          shortSummary,
          category,
          featuredImageUrl,
          liveDemoUrl,
          githubRepoUrl,
          status,
          featured,
          displayOrder,
        } = selectedProject;
        await projectsApi.update(
          selectedProject.id,
          compact({
            title,
            slug,
            shortSummary,
            fullDescription: item.text,
            category,
            featuredImageUrl,
            liveDemoUrl,
            githubRepoUrl,
            status,
            featured,
            displayOrder,
          }),
        );
        markApplied(
          item.id,
          `Applied — the full description of “${selectedProject.title}” now uses this suggestion. Re-publish from the Showcase editor to update your public page.`,
        );
      }
    } catch (err) {
      setError({
        kind: "generic",
        message:
          err instanceof Error
            ? `Could not apply that suggestion. ${err.message}`
            : "Could not apply that suggestion. Please try again.",
      });
    } finally {
      setApplyingId(null);
    }
  }

  async function addSkill(e: FormEvent) {
    e.preventDefault();
    if (!skillDraft) return;
    setApplyingId(skillDraft.id);
    setError(null);
    try {
      const proficiency = skillDraft.proficiency.trim()
        ? Number(skillDraft.proficiency)
        : undefined;
      await skillsApi.create(
        compact({
          name: skillDraft.name.trim(),
          category: skillDraft.category.trim(),
          proficiency:
            proficiency !== undefined && Number.isFinite(proficiency)
              ? Math.max(0, Math.min(100, Math.round(proficiency)))
              : undefined,
        }),
      );
      markApplied(
        skillDraft.id,
        `Added “${skillDraft.name.trim()}” to your skills. Re-publish from the Showcase editor to show it on your public page.`,
      );
    } catch (err) {
      setError({
        kind: "generic",
        message:
          err instanceof Error
            ? `Could not add that skill. ${err.message}`
            : "Could not add that skill. Please try again.",
      });
    } finally {
      setApplyingId(null);
    }
  }

  const applyLabel =
    def.applyKind === "bio"
      ? "Apply as my bio"
      : def.applyKind === "headline"
        ? "Apply as my headline"
        : def.applyKind === "project"
          ? "Apply as full description"
          : def.applyKind === "skill"
            ? "Add as skill"
            : null;

  return (
    <section className="card p-6" aria-label={def.title} id={def.feature}>
      <div className="flex items-start gap-3.5">
        <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded bg-accent-soft text-accent">
          <def.icon size={19} aria-hidden />
        </span>
        <div className="min-w-0">
          <h2 className="font-serif text-2xl tracking-tight">{def.title}</h2>
          <p className="mt-1 max-w-xl text-sm leading-relaxed text-muted">{def.description}</p>
        </div>
      </div>

      <div className="mt-5 space-y-4">
        {isProject &&
          (projectsError ? (
            <Alert kind="error">{projectsError}</Alert>
          ) : projects.length === 0 ? (
            <div className="rounded border border-dashed border-line px-4 py-3 text-sm leading-relaxed text-muted">
              You have no projects yet, so there is nothing to describe.{" "}
              <Link href="/dashboard/showcase" className="font-semibold text-accent hover:underline">
                Add a project in the Showcase editor
              </Link>{" "}
              first, then come back.
            </div>
          ) : (
            <Field label="Project" htmlFor={`${def.feature}-project`}>
              <select
                id={`${def.feature}-project`}
                value={projectId}
                onChange={(e) => setProjectId(e.target.value)}
                className="input"
              >
                {projects.map((p) => (
                  <option key={String(p.id)} value={String(p.id)}>
                    {p.title}
                  </option>
                ))}
              </select>
            </Field>
          ))}

        <div className={`grid gap-4 ${def.tone ? "sm:grid-cols-[180px_1fr]" : ""}`}>
          {def.tone && (
            <Field label="Tone" htmlFor={`${def.feature}-tone`}>
              <select
                id={`${def.feature}-tone`}
                value={tone}
                onChange={(e) => setTone(e.target.value)}
                className="input"
              >
                <option value="">Default</option>
                {TONES.map((t) => (
                  <option key={t} value={t}>
                    {t[0].toUpperCase() + t.slice(1)}
                  </option>
                ))}
              </select>
            </Field>
          )}
          <Field label="Instructions (optional)" htmlFor={`${def.feature}-instructions`}>
            <textarea
              id={`${def.feature}-instructions`}
              rows={2}
              value={instructions}
              onChange={(e) => setInstructions(e.target.value)}
              placeholder={def.instructionsPlaceholder}
              className="input resize-y"
            />
          </Field>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <button
            type="button"
            className="btn-primary"
            disabled={!canGenerate}
            onClick={() => void generate()}
          >
            {generating ? (
              <>
                <Loader2 size={15} className="animate-spin" aria-hidden /> Generating…
              </>
            ) : (
              <>
                <Sparkles size={15} aria-hidden /> {def.generateLabel}
              </>
            )}
          </button>
          {disabledReason && <p className="text-sm text-muted">{disabledReason}</p>}
        </div>

        {error && <Alert kind="error">{error.message}</Alert>}
        {notice && (
          <Alert kind="success">
            {notice}{" "}
            <Link
              href={def.applyKind === "skill" ? "/dashboard/skills" : "/dashboard/showcase"}
              className="font-semibold underline underline-offset-2"
            >
              {def.applyKind === "skill" ? "Open Skills" : "Open Showcase editor"}
            </Link>
          </Alert>
        )}

        {result && (
          <div className="space-y-3">
            <p className="flex flex-wrap items-center gap-2 font-mono text-[11px] uppercase tracking-wider text-faint">
              <span className="badge border-accent/40 text-accent">AI-generated</span>
              {result.provider && <span>{result.provider}</span>}
              {result.model && <span>· {result.model}</span>}
              {result.usage?.byok && <span>· your key</span>}
            </p>

            <ReviewSummary result={result} />

            {suggestions.length === 0 ? (
              <div className="rounded border border-dashed border-line px-4 py-3 text-sm leading-relaxed text-muted">
                {result.suggestions?.length
                  ? "All suggestions dismissed. Generate again whenever you want a fresh set."
                  : "The provider returned no suggestions this time. Add a little more to your Showcase, or try again with different instructions."}
              </div>
            ) : (
              <ul className="space-y-3">
                {suggestions.map((item) => (
                  <li key={item.id} className="rounded-xl border border-line bg-bg px-5 py-4">
                    {item.title && (
                      <p className="font-serif text-lg leading-snug tracking-tight">{item.title}</p>
                    )}
                    {item.text && (
                      <p className="mt-1.5 whitespace-pre-wrap text-sm leading-relaxed text-muted">
                        {item.text}
                      </p>
                    )}

                    {confirmingId === item.id ? (
                      <div className="mt-4 rounded border border-accent/40 bg-accent-soft px-4 py-3">
                        <p className="text-sm leading-relaxed">
                          {def.applyKind === "project" && selectedProject
                            ? `Replace the full description of “${selectedProject.title}” with this suggestion? Your current description will be overwritten in the draft.`
                            : `Replace your current ${def.applyKind} with this suggestion? It is saved to your draft — your public page changes only when you re-publish.`}
                        </p>
                        <div className="mt-3 flex flex-wrap gap-2.5">
                          <button
                            type="button"
                            className="btn-primary px-4 py-2"
                            disabled={applyingId === item.id}
                            onClick={() => void applyConfirmed(item)}
                          >
                            {applyingId === item.id ? "Applying…" : "Yes, apply it"}
                          </button>
                          <button
                            type="button"
                            className="btn-ghost px-4 py-2"
                            disabled={applyingId === item.id}
                            onClick={() => setConfirmingId(null)}
                          >
                            Keep mine
                          </button>
                        </div>
                      </div>
                    ) : skillDraft?.id === item.id ? (
                      <form onSubmit={addSkill} className="mt-4 space-y-3">
                        <div className="grid gap-3 sm:grid-cols-3">
                          <Field label="Skill" htmlFor={`${def.feature}-skill-name`}>
                            <input
                              id={`${def.feature}-skill-name`}
                              required
                              value={skillDraft.name}
                              onChange={(e) =>
                                setSkillDraft({ ...skillDraft, name: e.target.value })
                              }
                              className="input"
                            />
                          </Field>
                          <Field label="Category" htmlFor={`${def.feature}-skill-category`}>
                            <input
                              id={`${def.feature}-skill-category`}
                              required
                              placeholder="Languages"
                              value={skillDraft.category}
                              onChange={(e) =>
                                setSkillDraft({ ...skillDraft, category: e.target.value })
                              }
                              className="input"
                            />
                          </Field>
                          <Field
                            label="Proficiency (0–100)"
                            htmlFor={`${def.feature}-skill-proficiency`}
                          >
                            <input
                              id={`${def.feature}-skill-proficiency`}
                              type="number"
                              min={0}
                              max={100}
                              placeholder="80"
                              value={skillDraft.proficiency}
                              onChange={(e) =>
                                setSkillDraft({ ...skillDraft, proficiency: e.target.value })
                              }
                              className="input"
                            />
                          </Field>
                        </div>
                        <div className="flex flex-wrap gap-2.5">
                          <button
                            type="submit"
                            className="btn-primary px-4 py-2"
                            disabled={applyingId === item.id}
                          >
                            {applyingId === item.id ? "Adding…" : "Add skill"}
                          </button>
                          <button
                            type="button"
                            className="btn-ghost px-4 py-2"
                            disabled={applyingId === item.id}
                            onClick={() => setSkillDraft(null)}
                          >
                            Cancel
                          </button>
                        </div>
                      </form>
                    ) : (
                      <div className="mt-4 flex flex-wrap items-center gap-2.5">
                        {item.applied ? (
                          <span className="inline-flex items-center gap-1.5 text-sm font-semibold text-success">
                            <Check size={15} aria-hidden /> Applied
                          </span>
                        ) : (
                          applyLabel && (
                            <button
                              type="button"
                              className="btn-primary px-4 py-2"
                              onClick={() => {
                                if (def.applyKind === "skill") {
                                  setSkillDraft({
                                    id: item.id,
                                    name: item.title || item.text,
                                    category: "",
                                    proficiency: "",
                                  });
                                } else {
                                  setConfirmingId(item.id);
                                }
                              }}
                            >
                              {applyLabel}
                            </button>
                          )
                        )}
                        <button
                          type="button"
                          className="btn-ghost px-4 py-2"
                          onClick={() => void copySuggestion(item)}
                        >
                          {copiedId === item.id ? (
                            <>
                              <Check size={14} aria-hidden /> Copied
                            </>
                          ) : (
                            <>
                              <Copy size={14} aria-hidden /> Copy
                            </>
                          )}
                        </button>
                        {!item.applied && (
                          <button
                            type="button"
                            className="btn-ghost px-4 py-2"
                            onClick={() =>
                              setSuggestions((prev) => prev.filter((s) => s.id !== item.id))
                            }
                          >
                            <X size={14} aria-hidden /> Dismiss
                          </button>
                        )}
                      </div>
                    )}
                  </li>
                ))}
              </ul>
            )}
          </div>
        )}
      </div>
    </section>
  );
}

/* ------------------------------------------------------------- BYOK card */

function ByokSection({
  usage,
  onUsageUpdated,
}: {
  usage: AiUsage;
  onUsageUpdated: (usage: AiUsage) => void;
}) {
  const [apiKey, setApiKey] = useState("");
  const [saving, setSaving] = useState(false);
  const [removing, setRemoving] = useState(false);
  const [confirmingRemove, setConfirmingRemove] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  async function save(e: FormEvent) {
    e.preventDefault();
    if (!apiKey.trim()) return;
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const updated = await aiApi.putKey(apiKey.trim());
      setApiKey("");
      onUsageUpdated(updated);
      setNotice(
        "Your key is saved. AI Studio now generates on your key, and those generations are not counted against platform credits.",
      );
    } catch (err) {
      setError(
        err instanceof Error
          ? `Could not save that key. ${err.message}`
          : "Could not save that key. Please check it and try again.",
      );
    } finally {
      setSaving(false);
    }
  }

  async function remove() {
    setRemoving(true);
    setError(null);
    setNotice(null);
    try {
      const updated = await aiApi.deleteKey();
      onUsageUpdated(updated);
      setConfirmingRemove(false);
      setNotice(
        "Your key has been removed. AI Studio falls back to platform credits where they are configured.",
      );
    } catch (err) {
      setError(
        err instanceof Error
          ? `Could not remove your key. ${err.message}`
          : "Could not remove your key. Please try again.",
      );
    } finally {
      setRemoving(false);
    }
  }

  return (
    <section className="card p-6" aria-label="Your own API key">
      <div className="flex items-start gap-3.5">
        <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded bg-accent-soft text-accent">
          <KeyRound size={19} aria-hidden />
        </span>
        <div className="min-w-0">
          <h2 className="font-serif text-2xl tracking-tight">Bring your own key</h2>
          <p className="mt-1 max-w-xl text-sm leading-relaxed text-muted">
            Use your own AI provider key instead of platform credits. The key
            is encrypted at rest, is never shown again after you save it —
            only a masked hint — and generations on your key are not counted
            against your plan limits. You pay your provider directly for what
            you generate.
          </p>
        </div>
      </div>

      <div className="mt-5 space-y-4">
        {error && <Alert kind="error">{error}</Alert>}
        {notice && <Alert kind="success">{notice}</Alert>}

        {usage.byokConfigured && (
          <div className="flex flex-wrap items-center justify-between gap-3 rounded border border-line bg-bg px-4 py-3">
            <p className="text-sm">
              <span className="font-semibold">Key saved</span>
              {usage.byokMasked && (
                <span className="ml-2 font-mono text-muted">{usage.byokMasked}</span>
              )}
              <span className="mt-0.5 block text-muted">
                Generations run on this key and skip platform credits.
              </span>
            </p>
            {confirmingRemove ? (
              <span className="flex gap-2.5">
                <button
                  type="button"
                  className="btn-danger px-4 py-2"
                  disabled={removing}
                  onClick={() => void remove()}
                >
                  {removing ? "Removing…" : "Yes, remove it"}
                </button>
                <button
                  type="button"
                  className="btn-ghost px-4 py-2"
                  disabled={removing}
                  onClick={() => setConfirmingRemove(false)}
                >
                  Keep it
                </button>
              </span>
            ) : (
              <button
                type="button"
                className="btn-ghost px-4 py-2 text-danger"
                onClick={() => setConfirmingRemove(true)}
              >
                <Trash2 size={14} aria-hidden /> Remove key
              </button>
            )}
          </div>
        )}

        <form onSubmit={save} className="space-y-3">
          <Field
            label={usage.byokConfigured ? "Replace with a new key" : "Provider API key"}
            htmlFor="byok-api-key"
            hint="Pasted keys go straight to the backend over the API and are stored encrypted. Shilp never displays the full key back to you."
          >
            <input
              id="byok-api-key"
              type="password"
              autoComplete="off"
              spellCheck={false}
              value={apiKey}
              onChange={(e) => setApiKey(e.target.value)}
              placeholder="Paste your provider API key"
              className="input font-mono"
            />
          </Field>
          <button type="submit" className="btn-primary" disabled={saving || !apiKey.trim()}>
            {saving ? "Saving…" : usage.byokConfigured ? "Replace key" : "Save key"}
          </button>
        </form>
      </div>
    </section>
  );
}

/* ------------------------------------------------------------------ page */

export default function AiStudioPage() {
  const [usage, setUsage] = useState<AiUsage | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [projects, setProjects] = useState<Project[]>([]);
  const [projectsError, setProjectsError] = useState<string | null>(null);

  const loadUsage = useCallback(async () => {
    try {
      const data = await aiApi.usage();
      setUsage(data);
      setLoadError(null);
    } catch (err) {
      setLoadError(
        err instanceof Error
          ? `Could not load AI Studio. ${err.message}`
          : "Could not load AI Studio. Please retry in a moment.",
      );
    }
  }, []);

  useEffect(() => {
    void loadUsage();
    projectsApi
      .list()
      .then((data) => {
        setProjects(Array.isArray(data) ? data : []);
        setProjectsError(null);
      })
      .catch(() =>
        setProjectsError(
          "Could not load your projects for the picker. Refresh the page to retry — your projects themselves are unaffected.",
        ),
      );
  }, [loadUsage]);

  // Respect the backend's feature list when it names known features;
  // an empty or unrecognised list falls back to the full studio.
  const visibleSections = (() => {
    const known = new Set(SECTIONS.map((s) => s.feature));
    const offered = (usage?.features ?? []).filter((f) => known.has(f as AiFeature));
    if (offered.length === 0) return SECTIONS;
    return SECTIONS.filter((s) => offered.includes(s.feature));
  })();

  const limitReached =
    usage !== null &&
    !usage.byokConfigured &&
    ((usage.limitToday > 0 && usage.usedToday >= usage.limitToday) ||
      (usage.limitThisMonth > 0 && usage.usedThisMonth >= usage.limitThisMonth));

  const disabledReason = !usage
    ? null
    : !usage.configured && !usage.byokConfigured
      ? "Unavailable until a platform provider is configured or you add your own key below."
      : limitReached
        ? "Plan limit reached — see the usage meter above."
        : null;

  return (
    <div className="space-y-10">
      <PageHeading
        eyebrow="AI Studio"
        title="A second pair of eyes on your Showcase."
        description="Draft bios and headlines, flesh out project descriptions, spot missing skills, review the whole page, and tune how search engines see it."
      />

      <div
        role="note"
        className="flex items-start gap-2.5 rounded border border-accent/40 bg-accent-soft px-4 py-3 text-sm leading-relaxed text-ink"
      >
        <Sparkles size={16} className="mt-0.5 shrink-0 text-accent" aria-hidden />
        <span>
          <strong className="font-semibold">AI-generated suggestions only.</strong>{" "}
          Nothing changes until you apply a suggestion, and applied changes
          land in your draft — your public page updates only when you
          re-publish. Read everything before you apply it; the model can be
          confidently wrong about your own work.
        </span>
      </div>

      {loadError && !usage ? (
        <div className="space-y-4">
          <Alert kind="error">{loadError}</Alert>
          <button type="button" className="btn-ghost" onClick={() => void loadUsage()}>
            Retry
          </button>
        </div>
      ) : !usage ? (
        <Spinner label="Loading AI Studio…" />
      ) : (
        <>
          {!usage.configured && (
            <div
              role="note"
              className="rounded border border-line bg-surface px-4 py-3 text-sm leading-relaxed text-muted"
            >
              <strong className="font-semibold text-ink">
                Platform AI is not configured yet.
              </strong>{" "}
              {usage.byokConfigured
                ? "That does not block you: your own key is saved, so every feature below runs on your key."
                : "Generations are unavailable on platform credits for now, but you can still use every feature by adding your own provider key below."}
            </div>
          )}

          {limitReached && (
            <div
              role="note"
              className="rounded border border-danger/40 bg-danger/10 px-4 py-3 text-sm leading-relaxed text-danger"
            >
              <strong className="font-semibold">AI limit reached.</strong> You
              have used your {usage.plan === "pro" ? "Pro" : "Free"} plan
              allowance for this period. It resets with the period in the
              meter below;{" "}
              <Link href="/dashboard/billing" className="font-semibold underline underline-offset-2">
                Pro raises the limits
              </Link>
              , and your own provider key is never counted against them.
            </div>
          )}

          <UsageMeter usage={usage} />

          {visibleSections.map((def) => (
            <FeatureSection
              key={def.feature}
              def={def}
              disabledReason={disabledReason}
              projects={projects}
              projectsError={projectsError}
              onUsageChanged={() => void loadUsage()}
            />
          ))}

          <ByokSection usage={usage} onUsageUpdated={setUsage} />
        </>
      )}
    </div>
  );
}
