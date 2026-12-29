"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  Archive,
  Bold,
  Check,
  Code,
  Copy,
  ExternalLink,
  Heading2,
  Italic,
  Link2,
  List,
  PenLine,
  Plus,
  Quote,
  SquareCode,
  Trash2,
  X,
} from "lucide-react";
import { Alert, Field, Spinner } from "@/components/ui";
import { Markdown } from "@/components/markdown";
import { SubTabs } from "@/components/sub-tabs";
import {
  articlesApi,
  type Article,
  type ArticleStatus,
} from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { readingStats } from "@/lib/markdown";
import { safeHttpUrl } from "@/lib/safe-url";

/**
 * Phase 8A — Writing Studio. Replaces the generic CRUD form for
 * articles with a real editor: list + status filters, markdown
 * toolbar with safe live preview (components/markdown.tsx, never raw
 * HTML), tag chips (max 10, backend limit), draft/publish toggle,
 * archive, and the public article link with copy/open.
 *
 * Publishing is live: GET /api/v1/public/u/{username}/articles/{slug}
 * reads the article directly, so a published article is reachable at
 * /u/{username}/articles/{slug} immediately — no portfolio re-publish
 * needed for the article page itself (the writing cards on the
 * portfolio page still come from the published snapshot).
 */

const MAX_TAGS = 10;
const MAX_TAG_LENGTH = 50;

type Filter = "all" | "drafts" | "published" | "archived";

interface FormState {
  title: string;
  slug: string;
  summary: string;
  content: string;
  coverImageUrl: string;
  tags: string[];
  status: ArticleStatus;
}

const EMPTY_FORM: FormState = {
  title: "",
  slug: "",
  summary: "",
  content: "",
  coverImageUrl: "",
  tags: [],
  status: "DRAFT",
};

function formFromArticle(article: Article): FormState {
  return {
    title: article.title ?? "",
    slug: article.slug ?? "",
    summary: article.summary ?? "",
    content: article.content ?? "",
    coverImageUrl: article.coverImageUrl ?? "",
    tags: article.tags ?? [],
    status: (article.status?.toUpperCase() as ArticleStatus) || "DRAFT",
  };
}

function statusOf(article: Article): ArticleStatus {
  const status = article.status?.toUpperCase();
  return status === "PUBLISHED" || status === "ARCHIVED" ? status : "DRAFT";
}

function formatDate(value: string | null | undefined): string | null {
  if (!value) return null;
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return null;
  return date.toLocaleDateString("en-US", {
    year: "numeric",
    month: "short",
    day: "numeric",
  });
}

const STATUS_BADGE: Record<ArticleStatus, string> = {
  DRAFT: "bg-neutral-500/15 text-muted",
  PUBLISHED: "bg-success/15 text-success",
  ARCHIVED: "bg-neutral-500/10 text-faint",
};

export function WritingStudio() {
  const { user } = useAuth();
  const [articles, setArticles] = useState<Article[] | null>(null);
  const [filter, setFilter] = useState<Filter>("all");
  const [selectedId, setSelectedId] = useState<string | "new" | null>(null);
  const [form, setForm] = useState<FormState>(EMPTY_FORM);
  const [savedForm, setSavedForm] = useState<FormState>(EMPTY_FORM);
  const [tagDraft, setTagDraft] = useState("");
  const [mobileTab, setMobileTab] = useState<"write" | "preview">("write");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const contentRef = useRef<HTMLTextAreaElement | null>(null);
  const editorRef = useRef<HTMLDivElement | null>(null);

  const dirty = useMemo(
    () => JSON.stringify(form) !== JSON.stringify(savedForm),
    [form, savedForm],
  );
  const stats = readingStats(form.content);
  const selected =
    selectedId && selectedId !== "new"
      ? articles?.find((a) => String(a.id) === selectedId) ?? null
      : null;

  const load = useCallback(async () => {
    const list = await articlesApi.list();
    setArticles(list);
    return list;
  }, []);

  useEffect(() => {
    let live = true;
    load().catch((err) => {
      if (live) {
        setError(err instanceof Error ? err.message : "Could not load articles.");
        setArticles([]);
      }
    });
    return () => {
      live = false;
    };
  }, [load]);

  const counts = useMemo(() => {
    const all = articles ?? [];
    return {
      all: all.length,
      drafts: all.filter((a) => statusOf(a) === "DRAFT").length,
      published: all.filter((a) => statusOf(a) === "PUBLISHED").length,
      archived: all.filter((a) => statusOf(a) === "ARCHIVED").length,
    };
  }, [articles]);

  const visible = useMemo(() => {
    const all = articles ?? [];
    if (filter === "all") return all;
    const wanted: ArticleStatus =
      filter === "drafts" ? "DRAFT" : filter === "published" ? "PUBLISHED" : "ARCHIVED";
    return all.filter((a) => statusOf(a) === wanted);
  }, [articles, filter]);

  function confirmDiscard(): boolean {
    return !dirty || window.confirm("You have unsaved changes. Discard them?");
  }

  function openArticle(article: Article) {
    if (String(article.id) === selectedId) return;
    if (!confirmDiscard()) return;
    const next = formFromArticle(article);
    setSelectedId(String(article.id));
    setForm(next);
    setSavedForm(next);
    setTagDraft("");
    setError(null);
    setNotice(null);
    setConfirmDelete(false);
    editorRef.current?.scrollIntoView({ behavior: "smooth", block: "start" });
  }

  function openNew() {
    if (!confirmDiscard()) return;
    setSelectedId("new");
    setForm(EMPTY_FORM);
    setSavedForm(EMPTY_FORM);
    setTagDraft("");
    setError(null);
    setNotice(null);
    setConfirmDelete(false);
    editorRef.current?.scrollIntoView({ behavior: "smooth", block: "start" });
  }

  function patch(part: Partial<FormState>) {
    setForm((prev) => ({ ...prev, ...part }));
  }

  /* ------------------------------------------------------------ tags */

  function addTags(raw: string) {
    const candidates = raw
      .split(",")
      .map((t) => t.trim().replace(/^#+/, "").trim().slice(0, MAX_TAG_LENGTH))
      .filter(Boolean);
    if (candidates.length === 0) return;
    setForm((prev) => {
      const tags = [...prev.tags];
      for (const candidate of candidates) {
        if (tags.length >= MAX_TAGS) break;
        if (!tags.some((t) => t.toLowerCase() === candidate.toLowerCase())) {
          tags.push(candidate);
        }
      }
      return { ...prev, tags };
    });
    setTagDraft("");
  }

  /* -------------------------------------------------------- markdown */

  function wrapSelection(before: string, after: string, placeholder: string) {
    const el = contentRef.current;
    if (!el) return;
    const start = el.selectionStart ?? form.content.length;
    const end = el.selectionEnd ?? start;
    const selectedText = form.content.slice(start, end) || placeholder;
    const next =
      form.content.slice(0, start) +
      before +
      selectedText +
      after +
      form.content.slice(end);
    patch({ content: next });
    requestAnimationFrame(() => {
      el.focus();
      el.setSelectionRange(
        start + before.length,
        start + before.length + selectedText.length,
      );
    });
  }

  function prefixLines(prefix: string, placeholder: string) {
    const el = contentRef.current;
    if (!el) return;
    const start = el.selectionStart ?? form.content.length;
    const lineStart = form.content.lastIndexOf("\n", start - 1) + 1;
    const next =
      form.content.slice(0, lineStart) + prefix + form.content.slice(lineStart);
    patch({ content: next || prefix + placeholder });
    requestAnimationFrame(() => {
      el.focus();
      el.setSelectionRange(start + prefix.length, start + prefix.length);
    });
  }

  const toolbar: {
    label: string;
    icon: typeof Bold;
    run: () => void;
  }[] = [
    { label: "Bold", icon: Bold, run: () => wrapSelection("**", "**", "bold text") },
    { label: "Italic", icon: Italic, run: () => wrapSelection("*", "*", "italic text") },
    { label: "Heading", icon: Heading2, run: () => prefixLines("## ", "Heading") },
    { label: "Link", icon: Link2, run: () => wrapSelection("[", "](https://)", "link text") },
    { label: "Inline code", icon: Code, run: () => wrapSelection("`", "`", "code") },
    {
      label: "Code block",
      icon: SquareCode,
      run: () => wrapSelection("```\n", "\n```", "code"),
    },
    { label: "Bullet list", icon: List, run: () => prefixLines("- ", "List item") },
    { label: "Quote", icon: Quote, run: () => prefixLines("> ", "Quote") },
  ];

  /* ------------------------------------------------------------ save */

  async function save(statusOverride?: ArticleStatus) {
    const status = statusOverride ?? form.status;
    if (!form.title.trim()) {
      setError("A title is required.");
      return;
    }
    if (status === "PUBLISHED" && !form.content.trim()) {
      if (!window.confirm("Publish with empty content?")) return;
    }
    setSaving(true);
    setError(null);
    setNotice(null);
    const body = {
      title: form.title.trim(),
      slug: form.slug.trim() || null,
      summary: form.summary.trim() || null,
      content: form.content || null,
      coverImageUrl: form.coverImageUrl.trim() || null,
      status,
      tags: form.tags,
      readingTimeMinutes: stats.minutes,
    };
    try {
      const saved =
        selectedId && selectedId !== "new"
          ? await articlesApi.update(selectedId, body)
          : await articlesApi.create(body);
      const list = await load();
      const fresh = list.find((a) => String(a.id) === String(saved.id)) ?? saved;
      const next = formFromArticle(fresh);
      setSelectedId(String(fresh.id));
      setForm(next);
      setSavedForm(next);
      setNotice(
        status === "PUBLISHED"
          ? "Published — the article page is live now. Re-publish your portfolio from Homepage Builder to refresh the writing cards on your public page."
          : status === "ARCHIVED"
            ? "Archived. It is no longer reachable publicly."
            : "Draft saved. Drafts are private and not reachable publicly.",
      );
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not save the article.");
    } finally {
      setSaving(false);
    }
  }

  async function remove() {
    if (!selected || selected.id == null) return;
    setSaving(true);
    setError(null);
    try {
      await articlesApi.remove(selected.id);
      await load();
      setSelectedId(null);
      setForm(EMPTY_FORM);
      setSavedForm(EMPTY_FORM);
      setConfirmDelete(false);
      setNotice("Article deleted.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not delete the article.");
    } finally {
      setSaving(false);
    }
  }

  const publicPath =
    user?.username && selected && statusOf(selected) === "PUBLISHED" && selected.slug
      ? `/u/${encodeURIComponent(user.username)}/articles/${encodeURIComponent(selected.slug)}`
      : null;
  const publicUrl =
    publicPath && typeof window !== "undefined"
      ? `${window.location.origin}${publicPath}`
      : publicPath;

  async function copyPublicUrl() {
    if (!publicUrl) return;
    try {
      await navigator.clipboard.writeText(publicUrl);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      setError("Could not copy — select the link text and copy it manually.");
    }
  }

  const cover = safeHttpUrl(form.coverImageUrl);
  const saveLabel =
    form.status === "PUBLISHED"
      ? selected && statusOf(selected) === "PUBLISHED"
        ? "Save changes"
        : "Publish article"
      : form.status === "ARCHIVED"
        ? "Save archived"
        : "Save draft";

  if (articles === null) return <Spinner label="Loading your articles…" />;

  return (
    <div className="space-y-4">
      {error && <Alert kind="error">{error}</Alert>}
      {notice && <Alert kind="success">{notice}</Alert>}

      <div className="grid items-start gap-6 xl:grid-cols-[340px_minmax(0,1fr)]">
        {/* ------------------------------------------------------ list */}
        <section aria-label="Your articles" className="card p-4">
          <SubTabs
            label="Article filters"
            active={filter}
            onChange={setFilter}
            tabs={[
              { id: "all", label: `All (${counts.all})` },
              { id: "drafts", label: `Drafts (${counts.drafts})` },
              { id: "published", label: `Published (${counts.published})` },
              { id: "archived", label: `Archived (${counts.archived})` },
            ]}
          />
          <button
            type="button"
            className="btn-primary mt-4 w-full px-4 py-2"
            onClick={openNew}
          >
            <Plus size={16} aria-hidden /> New article
          </button>
          {visible.length === 0 ? (
            <p className="mt-4 text-sm leading-relaxed text-muted">
              {filter === "drafts"
                ? "No drafts. Start one with New article."
                : filter === "published"
                  ? "Nothing published yet. Publish an article to get its public link."
                  : filter === "archived"
                    ? "No archived articles."
                    : "No articles yet. Write your first engineering note."}
            </p>
          ) : (
            <ul className="mt-4 space-y-2">
              {visible.map((article) => {
                const status = statusOf(article);
                const date = formatDate(article.publishedAt ?? article.updatedAt);
                const tags = article.tags ?? [];
                const isSelected = String(article.id) === selectedId;
                return (
                  <li key={String(article.id)}>
                    <button
                      type="button"
                      onClick={() => openArticle(article)}
                      aria-current={isSelected || undefined}
                      className={`w-full rounded-lg border p-3 text-left transition ${
                        isSelected
                          ? "border-accent bg-accent/5 ring-1 ring-accent"
                          : "border-line hover:border-accent/50"
                      }`}
                    >
                      <span className="flex items-start justify-between gap-2">
                        <span className="min-w-0 font-medium leading-snug">
                          {article.title}
                        </span>
                        <span
                          className={`shrink-0 rounded-full px-2 py-0.5 text-[11px] font-semibold ${STATUS_BADGE[status]}`}
                        >
                          {status === "DRAFT"
                            ? "Draft"
                            : status === "PUBLISHED"
                              ? "Published"
                              : "Archived"}
                        </span>
                      </span>
                      <span className="mt-1 block text-xs text-muted">
                        {[
                          date,
                          article.readingTimeMinutes
                            ? `${article.readingTimeMinutes} min read`
                            : null,
                        ]
                          .filter(Boolean)
                          .join(" · ")}
                      </span>
                      {article.slug && (
                        <span className="mt-0.5 block truncate font-mono text-xs text-faint">
                          /articles/{article.slug}
                        </span>
                      )}
                      {tags.length > 0 && (
                        <span className="mt-2 flex flex-wrap gap-1">
                          {tags.slice(0, 3).map((tag) => (
                            <span
                              key={tag}
                              className="rounded-full bg-accent/10 px-2 py-0.5 text-[11px] font-medium text-accent"
                            >
                              {tag}
                            </span>
                          ))}
                          {tags.length > 3 && (
                            <span className="px-1 py-0.5 text-[11px] text-muted">
                              +{tags.length - 3}
                            </span>
                          )}
                        </span>
                      )}
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
        </section>

        {/* ---------------------------------------------------- editor */}
        <div ref={editorRef} className="scroll-mt-24">
          {selectedId === null ? (
            <section className="card p-8 text-center">
              <PenLine size={28} aria-hidden className="mx-auto text-faint" />
              <h2 className="mt-3 font-heading text-base font-semibold">
                Pick an article or start a new one
              </h2>
              <p className="mx-auto mt-1 max-w-sm text-sm leading-relaxed text-muted">
                Write in markdown with a live preview, save drafts, and
                publish to a public article page.
              </p>
              <button
                type="button"
                className="btn-primary mt-4 px-4 py-2"
                onClick={openNew}
              >
                <Plus size={16} aria-hidden /> New article
              </button>
            </section>
          ) : (
            <section aria-label="Article editor" className="card space-y-5 p-5">
              {/* status toggle + actions */}
              <div className="flex flex-wrap items-center gap-3">
                <div
                  role="radiogroup"
                  aria-label="Article status"
                  className="flex rounded-full border border-line p-1"
                >
                  {(["DRAFT", "PUBLISHED"] as ArticleStatus[]).map((status) => (
                    <button
                      key={status}
                      type="button"
                      role="radio"
                      aria-checked={form.status === status}
                      onClick={() => patch({ status })}
                      className={`rounded-full px-3.5 py-1.5 text-sm font-medium transition ${
                        form.status === status
                          ? "bg-accent text-white"
                          : "text-muted hover:text-ink"
                      }`}
                    >
                      {status === "DRAFT" ? "Draft" : "Published"}
                    </button>
                  ))}
                </div>
                {form.status === "ARCHIVED" && (
                  <span className="rounded-full bg-neutral-500/10 px-2.5 py-1 text-xs font-semibold text-faint">
                    Archived
                  </span>
                )}
                <div className="ml-auto flex flex-wrap gap-2">
                  {selected && form.status !== "ARCHIVED" && (
                    <button
                      type="button"
                      className="btn-ghost px-3 py-1.5 text-sm"
                      disabled={saving}
                      onClick={() => void save("ARCHIVED")}
                    >
                      <Archive size={15} aria-hidden /> Archive
                    </button>
                  )}
                  {selected && (
                    <button
                      type="button"
                      className="btn-ghost px-3 py-1.5 text-sm text-danger"
                      disabled={saving}
                      onClick={() => setConfirmDelete(true)}
                    >
                      <Trash2 size={15} aria-hidden /> Delete
                    </button>
                  )}
                  <button
                    type="button"
                    className="btn-primary px-4 py-1.5 text-sm"
                    disabled={saving || !form.title.trim()}
                    onClick={() => void save()}
                  >
                    {saving ? "Saving…" : saveLabel}
                    {dirty && !saving ? " •" : ""}
                  </button>
                </div>
              </div>

              {confirmDelete && selected && (
                <div
                  role="alertdialog"
                  aria-label="Confirm delete"
                  className="rounded-lg border border-danger/40 bg-danger/10 p-4 text-sm"
                >
                  <p>
                    Delete “{selected.title}” permanently? Its public link
                    will stop working.
                  </p>
                  <div className="mt-3 flex gap-2">
                    <button
                      type="button"
                      className="btn-primary px-3 py-1.5 text-sm"
                      disabled={saving}
                      onClick={() => void remove()}
                    >
                      Delete article
                    </button>
                    <button
                      type="button"
                      className="btn-ghost px-3 py-1.5 text-sm"
                      onClick={() => setConfirmDelete(false)}
                    >
                      Cancel
                    </button>
                  </div>
                </div>
              )}

              {/* public link */}
              {publicUrl ? (
                <div className="flex flex-wrap items-center gap-2 rounded-lg border border-line bg-accent/5 px-3 py-2">
                  <span className="min-w-0 flex-1 truncate font-mono text-xs">
                    {publicUrl}
                  </span>
                  <button
                    type="button"
                    className="btn-ghost px-2.5 py-1 text-xs"
                    onClick={() => void copyPublicUrl()}
                  >
                    {copied ? (
                      <>
                        <Check size={13} aria-hidden /> Copied ✓
                      </>
                    ) : (
                      <>
                        <Copy size={13} aria-hidden /> Copy
                      </>
                    )}
                  </button>
                  <a
                    href={publicPath ?? undefined}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="btn-ghost px-2.5 py-1 text-xs"
                  >
                    <ExternalLink size={13} aria-hidden /> Open
                  </a>
                </div>
              ) : (
                <p className="text-xs text-faint">
                  Publish this article to get its public link.
                </p>
              )}

              <Field label="Title" htmlFor="article-title">
                <input
                  id="article-title"
                  className="input"
                  maxLength={200}
                  value={form.title}
                  onChange={(e) => patch({ title: e.target.value })}
                  placeholder="How I cut p95 latency in half"
                />
              </Field>

              <div className="grid gap-4 sm:grid-cols-2">
                <Field
                  label="Slug"
                  htmlFor="article-slug"
                  hint={
                    selected && statusOf(selected) === "PUBLISHED"
                      ? "Changing the slug changes the public link."
                      : "Blank = auto-generated from the title."
                  }
                >
                  <input
                    id="article-slug"
                    className="input font-mono text-sm"
                    maxLength={150}
                    value={form.slug}
                    onChange={(e) => patch({ slug: e.target.value })}
                    placeholder="cutting-p95-latency"
                  />
                </Field>
                <Field label="Cover image URL" htmlFor="article-cover">
                  <input
                    id="article-cover"
                    className="input"
                    type="url"
                    maxLength={500}
                    value={form.coverImageUrl}
                    onChange={(e) => patch({ coverImageUrl: e.target.value })}
                    placeholder="https://…"
                  />
                </Field>
              </div>
              {cover && (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={cover}
                  alt="Cover preview"
                  width={1280}
                  height={720}
                  className="aspect-video w-full rounded-lg border border-line object-cover"
                />
              )}

              <Field
                label="Summary"
                htmlFor="article-summary"
                hint="Shown in listings and as the article intro."
              >
                <textarea
                  id="article-summary"
                  className="input"
                  rows={3}
                  maxLength={2000}
                  value={form.summary}
                  onChange={(e) => patch({ summary: e.target.value })}
                  placeholder="One or two sentences shown in listings."
                />
              </Field>

              {/* tags */}
              <div>
                <label className="label" htmlFor="article-tags">
                  Tags
                </label>
                <div className="input flex flex-wrap items-center gap-1.5 py-1.5">
                  {form.tags.map((tag) => (
                    <span
                      key={tag}
                      className="inline-flex items-center gap-1 rounded-full bg-accent/10 py-0.5 pl-2.5 pr-1 text-xs font-medium text-accent"
                    >
                      {tag}
                      <button
                        type="button"
                        aria-label={`Remove tag ${tag}`}
                        className="rounded-full p-0.5 hover:bg-accent/20"
                        onClick={() =>
                          patch({ tags: form.tags.filter((t) => t !== tag) })
                        }
                      >
                        <X size={12} aria-hidden />
                      </button>
                    </span>
                  ))}
                  <input
                    id="article-tags"
                    className="min-w-28 flex-1 bg-transparent text-sm outline-none"
                    value={tagDraft}
                    maxLength={MAX_TAG_LENGTH}
                    disabled={form.tags.length >= MAX_TAGS}
                    placeholder={
                      form.tags.length >= MAX_TAGS
                        ? `Maximum ${MAX_TAGS} tags`
                        : "Add a tag, press Enter"
                    }
                    onChange={(e) => {
                      if (e.target.value.includes(",")) addTags(e.target.value);
                      else setTagDraft(e.target.value);
                    }}
                    onKeyDown={(e) => {
                      if (e.key === "Enter") {
                        e.preventDefault();
                        addTags(tagDraft);
                      } else if (
                        e.key === "Backspace" &&
                        !tagDraft &&
                        form.tags.length > 0
                      ) {
                        patch({ tags: form.tags.slice(0, -1) });
                      }
                    }}
                    onPaste={(e) => {
                      const text = e.clipboardData.getData("text");
                      if (text.includes(",")) {
                        e.preventDefault();
                        addTags(text);
                      }
                    }}
                    onBlur={() => tagDraft.trim() && addTags(tagDraft)}
                  />
                </div>
                <p className="mt-1.5 text-xs text-faint">
                  Up to {MAX_TAGS} tags, {MAX_TAG_LENGTH} characters each.
                  Paste a comma-separated list to add several.
                </p>
              </div>

              {/* markdown editor + preview */}
              <div>
                <div className="flex flex-wrap items-center gap-2">
                  <span className="label mb-0">Content (markdown)</span>
                  <div className="ml-auto flex gap-1 xl:hidden" role="tablist" aria-label="Editor view">
                    {(["write", "preview"] as const).map((tab) => (
                      <button
                        key={tab}
                        type="button"
                        role="tab"
                        aria-selected={mobileTab === tab}
                        onClick={() => setMobileTab(tab)}
                        className={`rounded-full px-3 py-1 text-xs font-medium capitalize ${
                          mobileTab === tab
                            ? "bg-accent text-white"
                            : "text-muted hover:text-ink"
                        }`}
                      >
                        {tab}
                      </button>
                    ))}
                  </div>
                </div>

                <div className="mt-2 grid gap-4 xl:grid-cols-2">
                  <div className={mobileTab === "preview" ? "hidden xl:block" : ""}>
                    <div
                      className="flex flex-wrap gap-1 rounded-t-lg border border-b-0 border-line bg-surface px-2 py-1.5"
                      role="toolbar"
                      aria-label="Markdown formatting"
                    >
                      {toolbar.map(({ label, icon: Icon, run }) => (
                        <button
                          key={label}
                          type="button"
                          aria-label={label}
                          title={label}
                          onClick={run}
                          className="rounded p-1.5 text-muted transition hover:bg-accent/10 hover:text-ink"
                        >
                          <Icon size={15} aria-hidden />
                        </button>
                      ))}
                    </div>
                    <textarea
                      ref={contentRef}
                      aria-label="Article content in markdown"
                      className="input min-h-96 w-full rounded-t-none font-mono text-sm leading-relaxed"
                      rows={24}
                      maxLength={100000}
                      value={form.content}
                      onChange={(e) => patch({ content: e.target.value })}
                      placeholder={
                        "## Heading\n\nWrite in **markdown** — headings, lists, `code`, [links](https://example.com) and code blocks are supported.\n\n- First point\n- Second point"
                      }
                    />
                    <p className="mt-1.5 text-xs text-faint">
                      {stats.words} words · {stats.minutes} min read ·{" "}
                      {form.content.length}/100000 characters. Raw HTML is
                      shown as text, never rendered.
                    </p>
                  </div>

                  <div
                    className={mobileTab === "write" ? "hidden xl:block" : ""}
                    aria-label="Article preview"
                  >
                    <div className="sticky top-24 max-h-[42rem] overflow-y-auto rounded-lg border border-line p-5">
                      <p className="eyebrow">Preview</p>
                      <h3 className="mt-2 text-2xl font-bold tracking-tight">
                        {form.title.trim() || "Untitled article"}
                      </h3>
                      {form.summary.trim() && (
                        <p className="mt-2 leading-relaxed text-muted">
                          {form.summary}
                        </p>
                      )}
                      {form.tags.length > 0 && (
                        <ul className="mt-3 flex flex-wrap gap-1.5" aria-label="Tags">
                          {form.tags.map((tag) => (
                            <li
                              key={tag}
                              className="rounded-full bg-accent/10 px-2.5 py-0.5 text-xs font-medium text-accent"
                            >
                              {tag}
                            </li>
                          ))}
                        </ul>
                      )}
                      {form.content.trim() ? (
                        <Markdown text={form.content} className="mt-5" />
                      ) : (
                        <p className="mt-5 text-sm text-faint">
                          Nothing to preview yet — start writing.
                        </p>
                      )}
                    </div>
                  </div>
                </div>
              </div>
            </section>
          )}
        </div>
      </div>
    </div>
  );
}
