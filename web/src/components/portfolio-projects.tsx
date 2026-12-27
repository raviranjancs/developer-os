"use client";

import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import Link from "next/link";
import {
  Check,
  CheckCircle2,
  Copy,
  CopyPlus,
  ExternalLink,
  Globe,
  Loader2,
  Pencil,
  Plus,
  Rocket,
  Star,
  Trash2,
  X,
  Zap,
} from "lucide-react";
import {
  ApiError,
  portfoliosApi,
  templatesApi,
  type Portfolio,
  type PortfolioList,
  type TemplateDto,
} from "@/lib/api";
import { ACCENTS, MODES } from "@/lib/templates";
import { useDialog } from "@/lib/use-dialog";
import { Alert, Field, Spinner } from "@/components/ui";

function slugify(name: string): string {
  return name
    .toLowerCase()
    .trim()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 60);
}

function formatDate(iso: string | null): string | null {
  if (!iso) return null;
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return null;
  return new Intl.DateTimeFormat(undefined, { dateStyle: "medium" }).format(date);
}

/** Human message for portfolio errors, with the server code honoured. */
function portfolioError(err: unknown): { message: string; premium: boolean; limit: boolean } {
  if (err instanceof ApiError) {
    if (err.code === "PREMIUM_REQUIRED") {
      return {
        message: "Multiple portfolios are a Pro feature. Upgrade to create up to 5 portfolios.",
        premium: true,
        limit: false,
      };
    }
    if (err.code === "PORTFOLIO_LIMIT_REACHED") {
      return {
        message: "You have reached your portfolio limit. Delete a portfolio to create another.",
        premium: false,
        limit: true,
      };
    }
    return { message: err.message, premium: false, limit: false };
  }
  return {
    message: err instanceof Error ? err.message : "Something went wrong. Please try again.",
    premium: false,
    limit: false,
  };
}

const smallBtn =
  "inline-flex items-center gap-1.5 rounded-md border border-[#232838] px-2.5 py-1.5 text-xs font-medium text-slate-300 transition-colors hover:border-sky-500/40 hover:text-sky-300 disabled:cursor-not-allowed disabled:opacity-50";

/**
 * Overview "Projects" section (Phase 11, Render-style): one card per
 * portfolio with a live/draft status strip, plus a dashed create card.
 * Free accounts get one portfolio; Pro accounts up to five, each with
 * its own slug, template, theme, and publish state over the same
 * owner content. The server is the source of truth for limits — every
 * mutation re-reads the list.
 */
export function PortfolioProjects({
  username,
  onPortfoliosChanged,
}: {
  username: string;
  onPortfoliosChanged?: () => void;
}) {
  const [list, setList] = useState<PortfolioList | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [templates, setTemplates] = useState<TemplateDto[]>([]);
  const [error, setError] = useState<{ message: string; premium: boolean } | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [copiedId, setCopiedId] = useState<string | null>(null);
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);
  const [editing, setEditing] = useState<Portfolio | null>(null);

  const [createOpen, setCreateOpen] = useState(false);
  const [createName, setCreateName] = useState("");
  const [createSlug, setCreateSlug] = useState("");
  const [slugTouched, setSlugTouched] = useState(false);
  const [createTemplate, setCreateTemplate] = useState("");
  const [creating, setCreating] = useState(false);
  const createRef = useRef<HTMLDivElement>(null);

  const reload = useCallback(async () => {
    const fresh = await portfoliosApi.list();
    setList(fresh);
    return fresh;
  }, []);

  useEffect(() => {
    reload().catch((e: unknown) =>
      setLoadError(
        e instanceof Error ? e.message : "Could not load your portfolios.",
      ),
    );
    templatesApi
      .list()
      .then(setTemplates)
      .catch(() => setTemplates([]));
  }, [reload]);

  // + New -> New Portfolio lands here as /dashboard?new=portfolio:
  // open the create form and clean the param so refresh doesn't reopen it.
  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    if (params.get("new") === "portfolio") {
      setCreateOpen(true);
      params.delete("new");
      const query = params.toString();
      window.history.replaceState(
        null,
        "",
        `${window.location.pathname}${query ? `?${query}` : ""}`,
      );
      requestAnimationFrame(() =>
        createRef.current?.scrollIntoView({ behavior: "smooth", block: "center" }),
      );
    }
  }, []);

  const templateName = (key: string) =>
    templates.find((t) => t.key === key)?.name ?? key;

  async function act(
    portfolio: Portfolio,
    action: string,
    run: () => Promise<unknown>,
    done: string,
  ) {
    setBusy(`${portfolio.id}:${action}`);
    setError(null);
    setNotice(null);
    try {
      await run();
      await reload();
      setNotice(done);
      onPortfoliosChanged?.();
    } catch (err) {
      const parsed = portfolioError(err);
      setError({ message: parsed.message, premium: parsed.premium });
    } finally {
      setBusy(null);
      setConfirmDeleteId(null);
    }
  }

  async function onCreate(e: FormEvent) {
    e.preventDefault();
    setCreating(true);
    setError(null);
    setNotice(null);
    try {
      const created = await portfoliosApi.create({
        name: createName.trim(),
        slug: createSlug.trim(),
        ...(createTemplate ? { templateKey: createTemplate } : {}),
      });
      await reload();
      setNotice(
        `Portfolio “${created.name}” created as a draft. Publish it when ready — it will live at ${created.publicUrl}.`,
      );
      setCreateOpen(false);
      setCreateName("");
      setCreateSlug("");
      setSlugTouched(false);
      setCreateTemplate("");
      onPortfoliosChanged?.();
    } catch (err) {
      const parsed = portfolioError(err);
      setError({ message: parsed.message, premium: parsed.premium });
    } finally {
      setCreating(false);
    }
  }

  async function copyLink(portfolio: Portfolio) {
    try {
      await navigator.clipboard.writeText(
        `${window.location.origin}${portfolio.publicUrl}`,
      );
      setCopiedId(portfolio.id);
      setTimeout(() => setCopiedId(null), 2000);
    } catch {
      setError({ message: "Could not copy the link. Copy it from the card instead.", premium: false });
    }
  }

  if (loadError) {
    return (
      <section aria-label="Projects">
        <ProjectsHeading list={null} />
        <div className="mt-4">
          <Alert kind="error">
            Could not load your portfolios: {loadError} The rest of your
            dashboard below still works.
          </Alert>
        </div>
      </section>
    );
  }
  if (!list) {
    return (
      <section aria-label="Projects">
        <ProjectsHeading list={null} />
        <div className="mt-4">
          <Spinner label="Loading your portfolios…" />
        </div>
      </section>
    );
  }

  const atLimit = list.count >= list.limit;

  return (
    <section aria-label="Projects">
      <ProjectsHeading list={list} />

      {error && (
        <div className="mt-4">
          <Alert kind="error">
            {error.message}
            {error.premium && (
              <>
                {" "}
                <Link href="/dashboard/billing" className="font-semibold underline">
                  Upgrade in Billing
                </Link>
              </>
            )}
          </Alert>
        </div>
      )}
      {notice && (
        <div className="mt-4">
          <Alert kind="success">{notice}</Alert>
        </div>
      )}

      <div className="mt-5 grid gap-4 sm:grid-cols-2">
        {list.portfolios.map((portfolio) => {
          const published = portfolio.status === "PUBLISHED";
          const publishedDate = formatDate(portfolio.publishedAt);
          const isBusy = (action: string) => busy === `${portfolio.id}:${action}`;
          const anyBusy = busy?.startsWith(`${portfolio.id}:`) ?? false;
          return (
            <article key={portfolio.id} className="card flex flex-col overflow-hidden">
              <div className="p-5 pb-4">
                <div className="flex items-start justify-between gap-3">
                  <h3 className="min-w-0 truncate font-serif text-2xl tracking-tight">
                    {portfolio.name}
                  </h3>
                  <div className="flex shrink-0 gap-1.5">
                    {portfolio.isDefault && (
                      <span className="badge border-sky-500/30 bg-sky-500/10 text-sky-400">
                        <Star size={11} aria-hidden /> Default
                      </span>
                    )}
                    <span className="badge">{published ? "Published" : "Draft"}</span>
                  </div>
                </div>
                <p className="mt-1 truncate font-mono text-xs text-muted">
                  {portfolio.publicUrl}
                </p>
                <dl className="mt-4 grid grid-cols-2 gap-x-4 gap-y-2 text-xs">
                  <div>
                    <dt className="font-mono uppercase tracking-wider text-faint">Template</dt>
                    <dd className="mt-0.5 text-sm text-slate-200">{templateName(portfolio.templateKey)}</dd>
                  </div>
                  <div>
                    <dt className="font-mono uppercase tracking-wider text-faint">Theme</dt>
                    <dd className="mt-0.5 text-sm capitalize text-slate-200">
                      {portfolio.themeOptions?.accent ?? "ink"} · {portfolio.themeOptions?.mode ?? "auto"}
                    </dd>
                  </div>
                  <div>
                    <dt className="font-mono uppercase tracking-wider text-faint">Slug</dt>
                    <dd className="mt-0.5 font-mono text-sm text-slate-200">{portfolio.slug}</dd>
                  </div>
                  <div>
                    <dt className="font-mono uppercase tracking-wider text-faint">Published</dt>
                    <dd className="mt-0.5 text-sm text-slate-200">{publishedDate ?? "Never"}</dd>
                  </div>
                </dl>
              </div>

              {/* Render-style status strip */}
              <p
                className={`flex items-center gap-2 border-y px-5 py-2.5 text-xs font-medium ${
                  published
                    ? "border-emerald-500/20 bg-emerald-500/10 text-emerald-400"
                    : "border-[#232838] bg-[#0c0e14] text-slate-400"
                }`}
              >
                {published ? (
                  <>
                    <CheckCircle2 size={15} aria-hidden />
                    Live — all services up and running
                  </>
                ) : (
                  <>
                    <Globe size={15} aria-hidden />
                    Draft — not public until you publish
                  </>
                )}
              </p>

              <div className="flex flex-wrap gap-1.5 p-4">
                {published ? (
                  <button
                    type="button"
                    disabled={anyBusy}
                    onClick={() =>
                      void act(portfolio, "unpublish", () => portfoliosApi.unpublish(portfolio.id), `“${portfolio.name}” unpublished.`)
                    }
                    className={smallBtn}
                  >
                    {isBusy("unpublish") ? <Loader2 size={13} className="animate-spin" aria-hidden /> : <X size={13} aria-hidden />}
                    Unpublish
                  </button>
                ) : (
                  <button
                    type="button"
                    disabled={anyBusy}
                    onClick={() =>
                      void act(portfolio, "publish", () => portfoliosApi.publish(portfolio.id), `“${portfolio.name}” published at ${portfolio.publicUrl}.`)
                    }
                    className={`${smallBtn} border-emerald-500/30 text-emerald-400 hover:border-emerald-400/60 hover:text-emerald-300`}
                  >
                    {isBusy("publish") ? <Loader2 size={13} className="animate-spin" aria-hidden /> : <Rocket size={13} aria-hidden />}
                    Publish
                  </button>
                )}
                {published && (
                  <button
                    type="button"
                    disabled={anyBusy}
                    onClick={() =>
                      void act(portfolio, "publish", () => portfoliosApi.publish(portfolio.id), `“${portfolio.name}” re-published with your latest content.`)
                    }
                    className={smallBtn}
                  >
                    <Rocket size={13} aria-hidden /> Re-publish
                  </button>
                )}
                <Link href={portfolio.publicUrl} target="_blank" className={smallBtn}>
                  <ExternalLink size={13} aria-hidden /> Open public page
                </Link>
                <button type="button" onClick={() => void copyLink(portfolio)} className={smallBtn}>
                  {copiedId === portfolio.id ? <Check size={13} aria-hidden /> : <Copy size={13} aria-hidden />}
                  {copiedId === portfolio.id ? "Copied" : "Copy link"}
                </button>
                <button type="button" disabled={anyBusy} onClick={() => setEditing(portfolio)} className={smallBtn}>
                  <Pencil size={13} aria-hidden /> Edit
                </button>
                <button
                  type="button"
                  disabled={anyBusy}
                  onClick={() =>
                    void act(portfolio, "duplicate", () => portfoliosApi.duplicate(portfolio.id), `“${portfolio.name}” duplicated as a draft.`)
                  }
                  className={smallBtn}
                >
                  {isBusy("duplicate") ? <Loader2 size={13} className="animate-spin" aria-hidden /> : <CopyPlus size={13} aria-hidden />}
                  Duplicate
                </button>
                {!portfolio.isDefault && (
                  <button
                    type="button"
                    disabled={anyBusy}
                    onClick={() =>
                      void act(
                        portfolio,
                        "default",
                        () => portfoliosApi.update(portfolio.id, { makeDefault: true }),
                        `“${portfolio.name}” is now your default portfolio at /u/${username}.`,
                      )
                    }
                    className={smallBtn}
                  >
                    {isBusy("default") ? <Loader2 size={13} className="animate-spin" aria-hidden /> : <Star size={13} aria-hidden />}
                    Make default
                  </button>
                )}
                {!portfolio.isDefault &&
                  (confirmDeleteId === portfolio.id ? (
                    <span className="inline-flex items-center gap-1.5 text-xs text-slate-300">
                      Delete “{portfolio.name}”?
                      <button
                        type="button"
                        disabled={anyBusy}
                        onClick={() =>
                          void act(portfolio, "delete", () => portfoliosApi.remove(portfolio.id), `“${portfolio.name}” deleted.`)
                        }
                        className={`${smallBtn} border-red-500/40 text-red-400 hover:border-red-400/70 hover:text-red-300`}
                      >
                        {isBusy("delete") ? <Loader2 size={13} className="animate-spin" aria-hidden /> : <Trash2 size={13} aria-hidden />}
                        Confirm delete
                      </button>
                      <button type="button" onClick={() => setConfirmDeleteId(null)} className={smallBtn}>
                        Cancel
                      </button>
                    </span>
                  ) : (
                    <button
                      type="button"
                      disabled={anyBusy}
                      onClick={() => setConfirmDeleteId(portfolio.id)}
                      className={`${smallBtn} hover:border-red-500/40 hover:text-red-400`}
                    >
                      <Trash2 size={13} aria-hidden /> Delete
                    </button>
                  ))}
              </div>
            </article>
          );
        })}

        {/* Dashed create card (Render-style) */}
        <div ref={createRef} className="flex">
          {!createOpen ? (
            <button
              type="button"
              onClick={() => setCreateOpen(true)}
              className="flex min-h-[12rem] w-full flex-col items-center justify-center gap-2 rounded-xl border border-dashed border-[#2a3042] p-6 text-center transition-colors hover:border-sky-500/50 hover:bg-sky-500/5"
            >
              <span className="flex h-10 w-10 items-center justify-center rounded-full border border-dashed border-[#2a3042] text-slate-400">
                <Plus size={20} aria-hidden />
              </span>
              <span className="font-serif text-xl tracking-tight text-slate-200">
                Create new portfolio
              </span>
              <span className="max-w-xs text-xs leading-relaxed text-slate-500">
                {list.premium
                  ? atLimit
                    ? `You are using all ${list.limit} portfolios on your Pro plan.`
                    : `A second face for the same content — own slug, template, and publish state. ${list.count} of ${list.limit} used.`
                  : "Multiple portfolios are a Pro feature — up to 5, each with its own slug and template."}
              </span>
              {!list.premium && (
                <span className="badge border-sky-500/30 bg-sky-500/10 text-sky-400">
                  <Zap size={11} aria-hidden /> Pro
                </span>
              )}
            </button>
          ) : (
            <form onSubmit={onCreate} className="card w-full space-y-4 p-5" aria-label="Create new portfolio">
              <div className="flex items-start justify-between gap-3">
                <h3 className="font-serif text-2xl tracking-tight">Create new portfolio</h3>
                <button
                  type="button"
                  aria-label="Close create form"
                  onClick={() => setCreateOpen(false)}
                  className="rounded-md p-1.5 text-slate-400 hover:bg-[#171b28] hover:text-slate-200"
                >
                  <X size={17} aria-hidden />
                </button>
              </div>

              {!list.premium && (
                <div className="rounded-lg border border-sky-500/25 bg-sky-500/10 px-4 py-3 text-sm leading-relaxed text-slate-200">
                  <p className="flex items-center gap-1.5 font-semibold text-sky-300">
                    <Zap size={15} aria-hidden /> Pro feature
                  </p>
                  <p className="mt-1 text-slate-300">
                    Free accounts include one portfolio. Pro unlocks up to 5 —
                    for example one for engineering roles, one for design.{" "}
                    <Link href="/dashboard/billing" className="font-semibold text-sky-300 underline">
                      Upgrade in Billing
                    </Link>
                  </p>
                </div>
              )}
              {list.premium && atLimit && (
                <Alert kind="error">
                  You have reached your limit of {list.limit} portfolios.
                  Delete one above to create another.
                </Alert>
              )}

              <Field label="Name" htmlFor="new-portfolio-name" hint="Shown in your dashboard and in the page title.">
                <input
                  id="new-portfolio-name"
                  className="input"
                  value={createName}
                  required
                  maxLength={120}
                  placeholder="e.g. Design portfolio"
                  onChange={(e) => {
                    setCreateName(e.target.value);
                    if (!slugTouched) setCreateSlug(slugify(e.target.value));
                  }}
                />
              </Field>
              <Field
                label="Slug"
                htmlFor="new-portfolio-slug"
                hint={`Public at /u/${username}/${createSlug || "your-slug"} once published.`}
              >
                <input
                  id="new-portfolio-slug"
                  className="input font-mono"
                  value={createSlug}
                  required
                  maxLength={60}
                  pattern="[a-z0-9]+(-[a-z0-9]+)*"
                  title="Lowercase letters, numbers, and single hyphens"
                  placeholder="design"
                  onChange={(e) => {
                    setSlugTouched(true);
                    setCreateSlug(e.target.value.toLowerCase());
                  }}
                />
              </Field>
              <Field label="Template" htmlFor="new-portfolio-template" hint="Optional — defaults to your current template.">
                <select
                  id="new-portfolio-template"
                  className="input"
                  value={createTemplate}
                  onChange={(e) => setCreateTemplate(e.target.value)}
                >
                  <option value="">Same as my default portfolio</option>
                  {templates.map((t) => (
                    <option key={t.key} value={t.key} disabled={!t.entitled}>
                      {t.name}
                      {!t.entitled ? " (premium — not unlocked)" : ""}
                    </option>
                  ))}
                </select>
              </Field>
              <div className="flex flex-wrap gap-2">
                <button
                  type="submit"
                  disabled={creating || (list.premium && atLimit)}
                  className="btn-primary px-4 py-2 disabled:cursor-not-allowed disabled:opacity-50"
                >
                  {creating ? <Loader2 size={15} className="animate-spin" aria-hidden /> : <Plus size={15} aria-hidden />}
                  Create portfolio
                </button>
                <button type="button" onClick={() => setCreateOpen(false)} className="btn-ghost px-4 py-2">
                  Cancel
                </button>
              </div>
            </form>
          )}
        </div>
      </div>

      {editing && (
        <EditPortfolioDialog
          portfolio={editing}
          templates={templates}
          username={username}
          onClose={() => setEditing(null)}
          onSaved={async (message) => {
            setEditing(null);
            await reload().catch(() => undefined);
            setNotice(message);
            onPortfoliosChanged?.();
          }}
        />
      )}
    </section>
  );
}

function ProjectsHeading({ list }: { list: PortfolioList | null }) {
  return (
    <div className="flex flex-wrap items-end justify-between gap-3">
      <div>
        <p className="eyebrow">Overview</p>
        <h2 className="mt-1.5 font-serif text-3xl tracking-tight">Projects</h2>
        <p className="mt-1 text-sm text-muted">
          Your portfolios — each publishes the same content with its own
          slug, template, and theme.
        </p>
      </div>
      {list && (
        <span className="badge">
          {list.count} of {list.limit} portfolios · {list.premium ? "Pro" : "Free"} plan
        </span>
      )}
    </div>
  );
}

function EditPortfolioDialog({
  portfolio,
  templates,
  username,
  onClose,
  onSaved,
}: {
  portfolio: Portfolio;
  templates: TemplateDto[];
  username: string;
  onClose: () => void;
  onSaved: (message: string) => Promise<void>;
}) {
  const [name, setName] = useState(portfolio.name);
  const [slug, setSlug] = useState(portfolio.slug);
  const [templateKey, setTemplateKey] = useState(portfolio.templateKey);
  const [accent, setAccent] = useState(portfolio.themeOptions?.accent ?? "ink");
  const [mode, setMode] = useState(portfolio.themeOptions?.mode ?? "auto");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const dialogRef = useDialog<HTMLDivElement>({ onClose, closeDisabled: saving });

  const templateOptions = templates.some((t) => t.key === portfolio.templateKey)
    ? templates
    : [
        {
          key: portfolio.templateKey,
          name: portfolio.templateKey,
          entitled: true,
        } as TemplateDto,
        ...templates,
      ];

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const updated = await portfoliosApi.update(portfolio.id, {
        name: name.trim(),
        slug: slug.trim(),
        templateKey,
        themeOptions: { accent, mode },
      });
      await onSaved(
        `“${updated.name}” saved. Re-publish it for template, theme, or slug changes to go live at ${updated.publicUrl}.`,
      );
    } catch (err) {
      setError(portfolioError(err).message);
      setSaving(false);
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-start justify-center overflow-y-auto bg-black/60 px-4 py-[8vh]"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget && !saving) onClose();
      }}
    >
      <div
        ref={dialogRef}
        role="dialog"
        aria-modal="true"
        aria-label={`Edit portfolio ${portfolio.name}`}
        className="w-full max-w-lg rounded-xl border border-[#232838] bg-[#10121a] p-6 shadow-2xl"
      >
        <div className="flex items-start justify-between gap-3">
          <h3 className="font-serif text-2xl tracking-tight">Edit portfolio</h3>
          <button
            type="button"
            aria-label="Close edit form"
            onClick={onClose}
            disabled={saving}
            className="rounded-md p-1.5 text-slate-400 hover:bg-[#171b28] hover:text-slate-200 disabled:opacity-50"
          >
            <X size={17} aria-hidden />
          </button>
        </div>
        <form onSubmit={onSubmit} className="mt-5 space-y-4">
          {error && <Alert kind="error">{error}</Alert>}
          <Field label="Name" htmlFor="edit-portfolio-name">
            <input
              id="edit-portfolio-name"
              className="input"
              value={name}
              required
              maxLength={120}
              onChange={(e) => setName(e.target.value)}
            />
          </Field>
          <Field
            label="Slug"
            htmlFor="edit-portfolio-slug"
            hint={
              portfolio.isDefault
                ? `Default portfolio stays public at /u/${username}; the slug is its internal name.`
                : `Public at /u/${username}/${slug || "your-slug"} once published.`
            }
          >
            <input
              id="edit-portfolio-slug"
              className="input font-mono"
              value={slug}
              required
              maxLength={60}
              pattern="[a-z0-9]+(-[a-z0-9]+)*"
              title="Lowercase letters, numbers, and single hyphens"
              onChange={(e) => setSlug(e.target.value.toLowerCase())}
            />
          </Field>
          <Field label="Template" htmlFor="edit-portfolio-template">
            <select
              id="edit-portfolio-template"
              className="input"
              value={templateKey}
              onChange={(e) => setTemplateKey(e.target.value)}
            >
              {templateOptions.map((t) => (
                <option key={t.key} value={t.key} disabled={!t.entitled && t.key !== portfolio.templateKey}>
                  {t.name}
                  {!t.entitled && t.key !== portfolio.templateKey ? " (premium — not unlocked)" : ""}
                </option>
              ))}
            </select>
          </Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Accent" htmlFor="edit-portfolio-accent">
              <select
                id="edit-portfolio-accent"
                className="input"
                value={accent}
                onChange={(e) => setAccent(e.target.value)}
              >
                {ACCENTS.map((a) => (
                  <option key={a.key} value={a.key}>
                    {a.label}
                  </option>
                ))}
              </select>
            </Field>
            <Field label="Mode" htmlFor="edit-portfolio-mode">
              <select
                id="edit-portfolio-mode"
                className="input"
                value={mode}
                onChange={(e) => setMode(e.target.value)}
              >
                {MODES.map((m) => (
                  <option key={m.key} value={m.key}>
                    {m.label}
                  </option>
                ))}
              </select>
            </Field>
          </div>
          <div className="flex flex-wrap gap-2 pt-1">
            <button
              type="submit"
              disabled={saving}
              className="btn-primary px-4 py-2 disabled:cursor-not-allowed disabled:opacity-50"
            >
              {saving ? <Loader2 size={15} className="animate-spin" aria-hidden /> : <Check size={15} aria-hidden />}
              Save changes
            </button>
            <button type="button" onClick={onClose} disabled={saving} className="btn-ghost px-4 py-2">
              Cancel
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
