"use client";

/**
 * VEYRA Phase 8 — LaTeX editor (/dashboard/latex).
 *
 * Owner-scoped documents over /api/v1/me/latex-documents (see
 * docs/VEYRA_LATEX.md): create from a server template or blank, edit
 * in a monospace textarea with line numbers, debounced autosave with
 * an honest Saving/Saved/Error status, delete with confirmation, and
 * compile. Compile is server-side on the SAVED document, so the
 * editor flushes autosave first. Until the isolated compile service
 * is configured the backend answers `configured: false` and this UI
 * shows Coming Soon — no PDF is ever fabricated client-side.
 */
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  AlertCircle,
  Check,
  ChevronDown,
  Copy,
  Download,
  ExternalLink,
  FileCode2,
  Hammer,
  Loader2,
  Play,
  Plus,
  Search,
  Sigma,
  Trash2,
} from "lucide-react";
import { Alert, Spinner } from "@/components/ui";
import {
  latexApi,
  type LatexCompileResult,
  type LatexDocument,
  type LatexTemplate,
} from "@/lib/api";

const AUTOSAVE_DELAY_MS = 1200;

const BLANK_CONTENT = `\\documentclass{article}
\\usepackage[utf8]{inputenc}

\\title{Untitled}
\\author{}
\\date{\\today}

\\begin{document}

\\maketitle

Hello, world!

\\end{document}
`;

type SaveState = "idle" | "dirty" | "saving" | "saved" | "error";

interface Snapshot {
  id: string;
  title: string;
  template: string | null;
  content: string;
}

function errorMessage(err: unknown, fallback: string): string {
  return err instanceof Error && err.message ? err.message : fallback;
}

function formatDateTime(value: string | null | undefined): string | null {
  if (!value) return null;
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return null;
  return date.toLocaleString("en-US", {
    month: "short",
    day: "numeric",
    year: "numeric",
    hour: "numeric",
    minute: "2-digit",
  });
}

function formatTime(value: string | null): string | null {
  if (!value) return null;
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return null;
  return date.toLocaleTimeString("en-US", { hour: "numeric", minute: "2-digit" });
}

function slugifyFileName(title: string): string {
  const slug = title
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "");
  return slug || "document";
}

function sortDocuments(docs: LatexDocument[]): LatexDocument[] {
  return [...docs].sort((a, b) => {
    const at = a.updatedAt ? Date.parse(a.updatedAt) : 0;
    const bt = b.updatedAt ? Date.parse(b.updatedAt) : 0;
    return (Number.isNaN(bt) ? 0 : bt) - (Number.isNaN(at) ? 0 : at);
  });
}

/** Decode a base64 PDF into a Blob (chunked; PDFs can be megabytes). */
function pdfBlobFromBase64(pdfBase64: string): Blob {
  const clean = pdfBase64
    .replace(/^data:application\/pdf;base64,/i, "")
    .replace(/\s/g, "");
  const binary = window.atob(clean);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) bytes[i] = binary.charCodeAt(i);
  return new Blob([bytes], { type: "application/pdf" });
}

export function LatexStudio() {
  const [documents, setDocuments] = useState<LatexDocument[] | null>(null);
  const [templates, setTemplates] = useState<LatexTemplate[] | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [templatesError, setTemplatesError] = useState<string | null>(null);
  const [query, setQuery] = useState("");

  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [title, setTitle] = useState("");
  const [templateKey, setTemplateKey] = useState<string | null>(null);
  const [content, setContent] = useState("");
  const [openingId, setOpeningId] = useState<string | null>(null);
  const [creating, setCreating] = useState<string | null>(null);

  const [saveState, setSaveState] = useState<SaveState>("idle");
  const [saveError, setSaveError] = useState<string | null>(null);
  const [lastSavedAt, setLastSavedAt] = useState<string | null>(null);

  const [confirmDelete, setConfirmDelete] = useState(false);
  const [deleting, setDeleting] = useState(false);

  const [compiling, setCompiling] = useState(false);
  const [compileResult, setCompileResult] = useState<LatexCompileResult | null>(null);
  const [compileError, setCompileError] = useState<string | null>(null);
  const [compiledSnapshot, setCompiledSnapshot] = useState<Snapshot | null>(null);
  const [logOpen, setLogOpen] = useState(false);
  const [logCopied, setLogCopied] = useState(false);
  const [pdfUrl, setPdfUrl] = useState<string | null>(null);

  const [cursor, setCursor] = useState({ line: 1, column: 1 });
  const textareaRef = useRef<HTMLTextAreaElement | null>(null);
  const gutterRef = useRef<HTMLPreElement | null>(null);

  /* Refs mirror the editor so async save/flush logic never reads stale
     state (typing during an in-flight save must stay dirty). */
  const formRef = useRef<Snapshot>({ id: "", title: "", template: null, content: "" });
  formRef.current = { id: selectedId ?? "", title, template: templateKey, content };
  const savedRef = useRef<Snapshot | null>(null);
  const saveTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const inFlightRef = useRef<Promise<boolean> | null>(null);

  const isDirty = useCallback((): boolean => {
    const form = formRef.current;
    const saved = savedRef.current;
    if (!form.id) return false;
    if (!saved || saved.id !== form.id) return true;
    return saved.title !== form.title || saved.content !== form.content;
  }, []);

  const armAutosave = useCallback(() => {
    if (saveTimerRef.current) clearTimeout(saveTimerRef.current);
    saveTimerRef.current = setTimeout(() => {
      saveTimerRef.current = null;
      void saveNowRef.current();
    }, AUTOSAVE_DELAY_MS);
  }, []);

  const saveNow = useCallback(async (): Promise<boolean> => {
    if (saveTimerRef.current) {
      clearTimeout(saveTimerRef.current);
      saveTimerRef.current = null;
    }
    if (inFlightRef.current) {
      await inFlightRef.current.catch(() => false);
    }
    const form = formRef.current;
    if (!form.id) return false;
    if (!form.title.trim()) {
      setSaveState("error");
      setSaveError("Title cannot be empty — autosave is paused until you add one.");
      return false;
    }
    if (!isDirty()) {
      setSaveState("saved");
      setSaveError(null);
      return true;
    }
    const sent: Snapshot = { ...form };
    setSaveState("saving");
    setSaveError(null);
    const promise: Promise<boolean> = latexApi
      .update(sent.id, { title: sent.title, template: sent.template, content: sent.content })
      .then((updated) => {
        savedRef.current = sent;
        setDocuments((prev) =>
          prev
            ? sortDocuments(
                prev.map((d) => (String(d.id) === sent.id ? { ...d, ...updated } : d)),
              )
            : prev,
        );
        setLastSavedAt(updated.updatedAt ?? new Date().toISOString());
        if (isDirty()) {
          // Typed while saving: stay dirty and autosave the rest.
          setSaveState("dirty");
          armAutosave();
        } else {
          setSaveState("saved");
        }
        return true;
      })
      .catch((err: unknown) => {
        setSaveState("error");
        setSaveError(errorMessage(err, "Could not save this document."));
        return false;
      })
      .finally(() => {
        if (inFlightRef.current === promise) inFlightRef.current = null;
      });
    inFlightRef.current = promise;
    return promise;
  }, [armAutosave, isDirty]);

  const saveNowRef = useRef(saveNow);
  saveNowRef.current = saveNow;

  /* Debounced autosave on every edit of the open document. */
  useEffect(() => {
    if (!selectedId) return;
    if (!isDirty()) return;
    setSaveState((prev) => (prev === "saving" ? prev : "dirty"));
    armAutosave();
    return () => {
      if (saveTimerRef.current) {
        clearTimeout(saveTimerRef.current);
        saveTimerRef.current = null;
      }
    };
  }, [title, content, selectedId, armAutosave, isDirty]);

  /* Warn before leaving the tab with unsaved changes. */
  useEffect(() => {
    const onBeforeUnload = (e: BeforeUnloadEvent) => {
      if (isDirty() || inFlightRef.current) {
        e.preventDefault();
        e.returnValue = "";
      }
    };
    window.addEventListener("beforeunload", onBeforeUnload);
    return () => window.removeEventListener("beforeunload", onBeforeUnload);
  }, [isDirty]);

  /* PDF preview object URL; revoked when replaced/unmounted. */
  useEffect(() => {
    const pdfBase64 = compileResult?.pdfBase64;
    if (!pdfBase64) {
      setPdfUrl(null);
      return;
    }
    let objectUrl: string | null = null;
    try {
      objectUrl = URL.createObjectURL(pdfBlobFromBase64(pdfBase64));
      setPdfUrl(objectUrl);
    } catch {
      // Fall back to a data URI if blob decoding is unavailable.
      setPdfUrl(
        pdfBase64.startsWith("data:")
          ? pdfBase64
          : `data:application/pdf;base64,${pdfBase64.replace(/\s/g, "")}`,
      );
    }
    return () => {
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [compileResult]);

  const openDocument = useCallback((doc: LatexDocument) => {
    const snapshot: Snapshot = {
      id: String(doc.id),
      title: doc.title ?? "",
      template: doc.template ?? null,
      content: doc.content ?? "",
    };
    savedRef.current = snapshot;
    setSelectedId(snapshot.id);
    setTitle(snapshot.title);
    setTemplateKey(snapshot.template);
    setContent(snapshot.content);
    setSaveState("saved");
    setSaveError(null);
    setLastSavedAt(doc.updatedAt ?? null);
    setConfirmDelete(false);
    setCompileResult(null);
    setCompileError(null);
    setCompiledSnapshot(null);
    setLogOpen(false);
    setCursor({ line: 1, column: 1 });
  }, []);

  const load = useCallback(async () => {
    setLoadError(null);
    setTemplatesError(null);
    const [docsResult, templatesResult] = await Promise.allSettled([
      latexApi.list(),
      latexApi.templates(),
    ]);
    if (templatesResult.status === "fulfilled") {
      setTemplates(Array.isArray(templatesResult.value) ? templatesResult.value : []);
    } else {
      setTemplates([]);
      setTemplatesError(
        errorMessage(templatesResult.reason, "Could not load templates."),
      );
    }
    if (docsResult.status === "fulfilled") {
      const docs = sortDocuments(
        Array.isArray(docsResult.value) ? docsResult.value : [],
      );
      setDocuments(docs);
      if (docs.length > 0 && !formRef.current.id) openDocument(docs[0]);
    } else {
      setDocuments([]);
      setLoadError(errorMessage(docsResult.reason, "Could not load your documents."));
    }
  }, [openDocument]);

  useEffect(() => {
    void load();
  }, [load]);

  /**
   * Flush pending autosave before switching/creating. Returns false
   * only when the save failed AND the user chose to stay.
   */
  const flushOrConfirm = useCallback(async (): Promise<boolean> => {
    if (!formRef.current.id || !isDirty()) return true;
    const ok = await saveNow();
    if (ok && !isDirty()) return true;
    if (ok && isDirty()) return flushOrConfirm();
    return window.confirm(
      "Your latest changes could not be saved. Discard them and continue?",
    );
  }, [isDirty, saveNow]);

  async function selectDocument(doc: LatexDocument) {
    if (String(doc.id) === selectedId || openingId) return;
    if (!(await flushOrConfirm())) return;
    // List rows carry content per the contract; fetch only if absent.
    if (typeof doc.content === "string") {
      openDocument(doc);
      return;
    }
    setOpeningId(String(doc.id));
    try {
      openDocument(await latexApi.get(doc.id));
    } catch (err) {
      setLoadError(errorMessage(err, "Could not open that document."));
    } finally {
      setOpeningId(null);
    }
  }

  async function createDocument(template: LatexTemplate | null) {
    const key = template ? template.id : "blank";
    if (creating) return;
    if (!(await flushOrConfirm())) return;
    setCreating(key);
    setLoadError(null);
    try {
      const created = await latexApi.create({
        title: template ? template.name : "Untitled document",
        template: template ? template.id : null,
        content: template ? template.content : BLANK_CONTENT,
      });
      setDocuments((prev) => sortDocuments([created, ...(prev ?? [])]));
      openDocument(created);
      requestAnimationFrame(() => textareaRef.current?.focus());
    } catch (err) {
      setLoadError(errorMessage(err, "Could not create the document."));
    } finally {
      setCreating(null);
    }
  }

  async function deleteDocument() {
    if (!selectedId || deleting) return;
    if (saveTimerRef.current) {
      clearTimeout(saveTimerRef.current);
      saveTimerRef.current = null;
    }
    setDeleting(true);
    try {
      if (inFlightRef.current) await inFlightRef.current.catch(() => false);
      await latexApi.remove(selectedId);
      const remaining = (documents ?? []).filter((d) => String(d.id) !== selectedId);
      setDocuments(remaining);
      savedRef.current = null;
      if (remaining.length > 0) {
        openDocument(remaining[0]);
      } else {
        setSelectedId(null);
        setTitle("");
        setTemplateKey(null);
        setContent("");
        setSaveState("idle");
        setLastSavedAt(null);
        setCompileResult(null);
        setCompileError(null);
        setCompiledSnapshot(null);
      }
      setConfirmDelete(false);
    } catch (err) {
      setSaveError(errorMessage(err, "Could not delete this document."));
      setSaveState("error");
    } finally {
      setDeleting(false);
    }
  }

  async function compile() {
    if (!selectedId || compiling) return;
    setCompileError(null);
    // Compile runs on the saved document — never compile a stale copy.
    let flushed = !isDirty();
    for (let attempt = 0; attempt < 3 && !flushed; attempt += 1) {
      const ok = await saveNow();
      if (!ok) break;
      flushed = !isDirty();
    }
    if (!flushed) {
      setCompileError(
        "Your latest changes could not be saved, so compilation was not started. Fix the save error and try again.",
      );
      return;
    }
    setCompiling(true);
    try {
      const result = await latexApi.compile(selectedId);
      setCompileResult(result);
      setCompiledSnapshot({ ...formRef.current });
      setLogOpen(Boolean(result.log) && !result.pdfBase64);
    } catch (err) {
      setCompileResult(null);
      setCompileError(errorMessage(err, "Compilation request failed."));
    } finally {
      setCompiling(false);
    }
  }

  function downloadTex() {
    const blob = new Blob([content], { type: "application/x-tex;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = `${slugifyFileName(title)}.tex`;
    link.click();
    URL.revokeObjectURL(url);
  }

  async function copyLog() {
    if (!compileResult?.log) return;
    try {
      await navigator.clipboard.writeText(compileResult.log);
      setLogCopied(true);
      setTimeout(() => setLogCopied(false), 2000);
    } catch {
      /* clipboard unavailable — the log stays selectable in the panel */
    }
  }

  function updateCursor(el: HTMLTextAreaElement) {
    const pos = el.selectionStart ?? 0;
    const before = el.value.slice(0, pos);
    const lines = before.split("\n");
    setCursor({ line: lines.length, column: lines[lines.length - 1].length + 1 });
  }

  function onEditorKeyDown(e: React.KeyboardEvent<HTMLTextAreaElement>) {
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "s") {
      e.preventDefault();
      void saveNow();
      return;
    }
    if ((e.metaKey || e.ctrlKey) && e.key === "Enter") {
      e.preventDefault();
      void compile();
      return;
    }
    if (e.key !== "Tab") return;
    e.preventDefault();
    const el = e.currentTarget;
    const start = el.selectionStart ?? content.length;
    const end = el.selectionEnd ?? start;
    if (e.shiftKey) {
      // Dedent the current line by up to two spaces.
      const lineStart = content.lastIndexOf("\n", start - 1) + 1;
      const removable = content.slice(lineStart, lineStart + 2).match(/^ {1,2}/)?.[0] ?? "";
      if (!removable) return;
      setContent(content.slice(0, lineStart) + content.slice(lineStart + removable.length));
      requestAnimationFrame(() => {
        el.focus();
        el.setSelectionRange(
          Math.max(lineStart, start - removable.length),
          Math.max(lineStart, end - removable.length),
        );
      });
      return;
    }
    const next = `${content.slice(0, start)}  ${content.slice(end)}`;
    setContent(next);
    requestAnimationFrame(() => {
      el.focus();
      el.setSelectionRange(start + 2, start + 2);
    });
  }

  const visibleDocuments = useMemo(() => {
    const docs = documents ?? [];
    const q = query.trim().toLowerCase();
    if (!q) return docs;
    return docs.filter((d) => d.title.toLowerCase().includes(q));
  }, [documents, query]);

  const templateName = useCallback(
    (id: string | null | undefined): string => {
      if (!id) return "Blank";
      return templates?.find((t) => t.id === id)?.name ?? id;
    },
    [templates],
  );

  const lineNumbers = useMemo(() => {
    const count = content.split("\n").length;
    return Array.from({ length: count }, (_, i) => i + 1).join("\n");
  }, [content]);

  const compileStale =
    compiledSnapshot !== null &&
    (compiledSnapshot.title !== title || compiledSnapshot.content !== content);

  const saveStatus = (() => {
    switch (saveState) {
      case "saving":
        return (
          <span className="inline-flex items-center gap-1.5 text-muted">
            <Loader2 size={13} className="animate-spin" aria-hidden /> Saving…
          </span>
        );
      case "dirty":
        return <span className="text-muted">Unsaved changes</span>;
      case "error":
        return (
          <span className="inline-flex items-center gap-1.5 text-danger">
            <AlertCircle size={13} aria-hidden /> Save failed
          </span>
        );
      case "saved": {
        const time = formatTime(lastSavedAt);
        return (
          <span className="inline-flex items-center gap-1.5 text-success">
            <Check size={13} aria-hidden /> Saved{time ? ` · ${time}` : ""}
          </span>
        );
      }
      default:
        return <span className="text-faint">Autosave on</span>;
    }
  })();

  return (
    <div className="grid items-start gap-5 lg:grid-cols-[300px_minmax(0,1fr)]">
      {/* ------------------------------------------------ documents */}
      <div className="space-y-5">
        <section className="card p-4" aria-label="New document">
          <h2 className="h-card">New document</h2>
          <button
            type="button"
            onClick={() => void createDocument(null)}
            disabled={creating !== null}
            className="btn-primary mt-3 w-full !min-h-10"
          >
            {creating === "blank" ? (
              <Loader2 size={15} className="animate-spin" aria-hidden />
            ) : (
              <Plus size={15} aria-hidden />
            )}
            Blank document
          </button>
          <p className="mt-4 text-xs font-semibold uppercase tracking-wider text-faint">
            Start from a template
          </p>
          {templates === null ? (
            <div className="mt-3">
              <Spinner label="Loading templates…" />
            </div>
          ) : templatesError ? (
            <div className="mt-3 space-y-2">
              <Alert kind="error">{templatesError}</Alert>
              <button type="button" onClick={() => void load()} className="btn-ghost !min-h-9">
                Retry
              </button>
            </div>
          ) : templates.length === 0 ? (
            <p className="mt-2 text-sm text-muted">
              No templates are available yet. A blank document still works.
            </p>
          ) : (
            <ul className="mt-2 space-y-2">
              {templates.map((template) => (
                <li key={template.id}>
                  <button
                    type="button"
                    onClick={() => void createDocument(template)}
                    disabled={creating !== null}
                    className="w-full rounded-lg border border-line bg-bg px-3 py-2.5 text-left transition hover:border-accent/50 disabled:opacity-60"
                  >
                    <span className="flex items-center justify-between gap-2 text-sm font-medium text-ink">
                      {template.name}
                      {creating === template.id ? (
                        <Loader2 size={14} className="shrink-0 animate-spin" aria-hidden />
                      ) : (
                        <Plus size={14} className="shrink-0 text-faint" aria-hidden />
                      )}
                    </span>
                    {template.description && (
                      <span className="mt-0.5 block text-xs leading-relaxed text-muted">
                        {template.description}
                      </span>
                    )}
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>

        <section className="card p-4" aria-label="Your documents">
          <div className="flex items-center justify-between gap-2">
            <h2 className="h-card">Your documents</h2>
            {documents !== null && (
              <span className="badge">{documents.length}</span>
            )}
          </div>
          <label className="relative mt-3 block">
            <span className="sr-only">Search documents</span>
            <Search
              size={14}
              aria-hidden
              className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-faint"
            />
            <input
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search documents…"
              className="input !py-2 !pl-9"
            />
          </label>
          {documents === null && !loadError ? (
            <div className="mt-4">
              <Spinner label="Loading documents…" />
            </div>
          ) : loadError ? (
            <div className="mt-3 space-y-2">
              <Alert kind="error">{loadError}</Alert>
              <button type="button" onClick={() => void load()} className="btn-ghost !min-h-9">
                Retry
              </button>
            </div>
          ) : visibleDocuments.length === 0 ? (
            <p className="mt-3 text-sm leading-relaxed text-muted">
              {documents && documents.length > 0
                ? "No documents match your search."
                : "No documents yet. Create a blank document or start from a template above."}
            </p>
          ) : (
            <ul className="mt-3 max-h-[420px] space-y-1.5 overflow-y-auto pr-0.5">
              {visibleDocuments.map((doc) => {
                const active = String(doc.id) === selectedId;
                const updated = formatDateTime(doc.updatedAt);
                return (
                  <li key={String(doc.id)}>
                    <button
                      type="button"
                      onClick={() => void selectDocument(doc)}
                      aria-current={active ? "true" : undefined}
                      className={`w-full rounded-lg border px-3 py-2.5 text-left transition ${
                        active
                          ? "border-accent/50 bg-accent-soft"
                          : "border-line bg-bg hover:border-faint/60"
                      }`}
                    >
                      <span className="flex items-center gap-2 text-sm font-medium text-ink">
                        <FileCode2 size={14} aria-hidden className="shrink-0 text-accent" />
                        <span className="min-w-0 flex-1 truncate">
                          {doc.title.trim() || "Untitled document"}
                        </span>
                        {openingId === String(doc.id) && (
                          <Loader2 size={13} className="shrink-0 animate-spin" aria-hidden />
                        )}
                      </span>
                      <span className="mt-1 block truncate pl-6 text-xs text-faint">
                        {templateName(doc.template)}
                        {updated ? ` · Updated ${updated}` : ""}
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
        </section>
      </div>

      {/* --------------------------------------------------- editor */}
      <div className="min-w-0 space-y-5">
        {!selectedId ? (
          <section className="card flex flex-col items-center px-6 py-16 text-center">
            <span className="flex h-12 w-12 items-center justify-center rounded-xl bg-accent-soft text-accent">
              <Sigma size={22} aria-hidden />
            </span>
            <h2 className="mt-4 text-lg font-semibold text-ink">No document open</h2>
            <p className="mt-1 max-w-sm text-sm leading-relaxed text-muted">
              Select a document from the list, or create a new one from a
              template. Your work autosaves as you type.
            </p>
          </section>
        ) : (
          <>
            <section className="card overflow-hidden" aria-label="LaTeX editor">
              <div className="flex flex-wrap items-center gap-2 border-b border-line px-4 py-3">
                <label className="sr-only" htmlFor="latex-title">
                  Document title
                </label>
                <input
                  id="latex-title"
                  type="text"
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  placeholder="Untitled document"
                  maxLength={200}
                  disabled={deleting}
                  className="input min-w-[180px] flex-1 !border-transparent !bg-transparent !px-2 !py-1.5 text-base font-semibold shadow-none hover:!border-line focus:!border-accent"
                />
                <span className="badge">{templateName(templateKey)}</span>
                <span aria-live="polite" className="text-xs font-medium">
                  {saveStatus}
                </span>
                {saveState === "error" && (
                  <button
                    type="button"
                    onClick={() => void saveNow()}
                    className="btn-ghost !min-h-8 !px-3 !py-1 text-xs"
                  >
                    Retry save
                  </button>
                )}
              </div>

              {saveError && saveState === "error" && (
                <div className="border-b border-line px-4 py-3">
                  <Alert kind="error">{saveError}</Alert>
                </div>
              )}

              {confirmDelete ? (
                <div
                  role="alertdialog"
                  aria-label="Confirm delete"
                  className="flex flex-wrap items-center gap-3 border-b border-danger/30 bg-danger/5 px-4 py-3"
                >
                  <p className="min-w-0 flex-1 text-sm text-ink">
                    Delete “{title.trim() || "Untitled document"}”? This cannot be
                    undone.
                  </p>
                  <button
                    type="button"
                    onClick={() => setConfirmDelete(false)}
                    disabled={deleting}
                    className="btn-ghost !min-h-9"
                  >
                    Cancel
                  </button>
                  <button
                    type="button"
                    onClick={() => void deleteDocument()}
                    disabled={deleting}
                    className="btn-danger !min-h-9"
                  >
                    {deleting ? (
                      <Loader2 size={14} className="animate-spin" aria-hidden />
                    ) : (
                      <Trash2 size={14} aria-hidden />
                    )}
                    Delete document
                  </button>
                </div>
              ) : null}

              <div className="flex">
                <pre
                  ref={gutterRef}
                  aria-hidden
                  className="shrink-0 select-none overflow-hidden border-r border-line bg-bg px-2.5 py-4 text-right font-mono text-[13px] leading-6 text-faint"
                >
                  {lineNumbers}
                </pre>
                <label className="sr-only" htmlFor="latex-content">
                  LaTeX source
                </label>
                <textarea
                  id="latex-content"
                  ref={textareaRef}
                  value={content}
                  onChange={(e) => {
                    setContent(e.target.value);
                    updateCursor(e.currentTarget);
                  }}
                  onKeyDown={onEditorKeyDown}
                  onKeyUp={(e) => updateCursor(e.currentTarget)}
                  onClick={(e) => updateCursor(e.currentTarget)}
                  onSelect={(e) => updateCursor(e.currentTarget)}
                  onScroll={(e) => {
                    if (gutterRef.current) {
                      gutterRef.current.scrollTop = e.currentTarget.scrollTop;
                    }
                  }}
                  wrap="off"
                  disabled={deleting}
                  spellCheck={false}
                  autoCapitalize="off"
                  autoCorrect="off"
                  placeholder={"\\documentclass{article}\n\\begin{document}\nHello, world!\n\\end{document}"}
                  className="h-[560px] min-w-0 flex-1 resize-y overflow-auto bg-surface px-4 py-4 font-mono text-[13px] leading-6 text-ink outline-none placeholder:text-faint"
                />
              </div>

              <div className="flex flex-wrap items-center gap-2 border-t border-line px-4 py-3">
                <button
                  type="button"
                  onClick={() => void compile()}
                  disabled={compiling || deleting}
                  className="btn-primary !min-h-10"
                >
                  {compiling ? (
                    <Loader2 size={15} className="animate-spin" aria-hidden />
                  ) : (
                    <Play size={15} aria-hidden />
                  )}
                  {compiling ? "Compiling…" : "Compile PDF"}
                </button>
                <button
                  type="button"
                  onClick={downloadTex}
                  className="btn-ghost !min-h-10"
                >
                  <Download size={15} aria-hidden /> Download .tex
                </button>
                <button
                  type="button"
                  onClick={() => setConfirmDelete(true)}
                  disabled={deleting || confirmDelete}
                  className="btn-ghost !min-h-10 !text-danger"
                >
                  <Trash2 size={15} aria-hidden /> Delete
                </button>
                <span className="ml-auto text-xs text-faint">
                  Ln {cursor.line}, Col {cursor.column} ·{" "}
                  {content.split("\n").length} lines · {content.length} chars
                </span>
              </div>
              <p className="border-t border-line px-4 py-2 text-xs text-faint">
                Autosaves as you type · Ctrl/⌘+S saves now · Ctrl/⌘+Enter compiles ·
                Tab indents
              </p>
            </section>

            {(compileError || compileResult) && (
              <section className="card overflow-hidden" aria-label="Compile result">
                <div className="flex flex-wrap items-center gap-2 border-b border-line px-4 py-3">
                  <h2 className="h-card">PDF preview</h2>
                  {compileResult && (
                    <span className="badge">{compileResult.status}</span>
                  )}
                  {compileStale && compileResult?.pdfBase64 && (
                    <span className="text-xs text-muted">
                      Preview is from the last compile — recompile to update it.
                    </span>
                  )}
                  {pdfUrl && (
                    <span className="ml-auto flex items-center gap-2">
                      <a
                        href={pdfUrl}
                        download={`${slugifyFileName(title)}.pdf`}
                        className="btn-ghost !min-h-9 !px-3"
                      >
                        <Download size={14} aria-hidden /> PDF
                      </a>
                      <a
                        href={pdfUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="btn-ghost !min-h-9 !px-3"
                      >
                        <ExternalLink size={14} aria-hidden /> Open
                      </a>
                    </span>
                  )}
                </div>

                <div className="space-y-4 px-4 py-4">
                  {compileError && <Alert kind="error">{compileError}</Alert>}

                  {compileResult && !compileResult.configured && (
                    <div className="flex flex-col items-center px-4 py-10 text-center">
                      <span className="flex h-12 w-12 items-center justify-center rounded-xl bg-accent-soft text-accent">
                        <Hammer size={22} aria-hidden />
                      </span>
                      <h3 className="mt-4 text-base font-semibold text-ink">
                        PDF compilation — Coming soon
                      </h3>
                      <p className="mt-1 max-w-md text-sm leading-relaxed text-muted">
                        {compileResult.message?.trim() ||
                          "Your document is saved, but PDF compilation is not enabled on this server yet. You can keep editing and download the .tex file in the meantime."}
                      </p>
                    </div>
                  )}

                  {compileResult?.configured && pdfUrl && (
                    <iframe
                      title={`PDF preview of ${title.trim() || "document"}`}
                      src={pdfUrl}
                      className="h-[70vh] min-h-[420px] w-full rounded-lg border border-line bg-bg"
                    />
                  )}

                  {compileResult?.configured && !compileResult.pdfBase64 && (
                    <Alert kind="error">
                      {compileResult.message?.trim() ||
                        "Compilation did not produce a PDF. Check the compiler log below for the error."}
                    </Alert>
                  )}

                  {compileResult && (
                    <div className="rounded-lg border border-line">
                      <div className="flex items-center gap-2 px-3 py-2">
                        <button
                          type="button"
                          onClick={() => setLogOpen((open) => !open)}
                          aria-expanded={logOpen}
                          className="flex items-center gap-1.5 text-sm font-medium text-ink"
                        >
                          <ChevronDown
                            size={15}
                            aria-hidden
                            className={`transition-transform ${logOpen ? "" : "-rotate-90"}`}
                          />
                          Compiler log
                        </button>
                        {compileResult.log && (
                          <button
                            type="button"
                            onClick={() => void copyLog()}
                            className="ml-auto inline-flex items-center gap-1 text-xs font-medium text-muted hover:text-ink"
                          >
                            {logCopied ? (
                              <Check size={13} aria-hidden />
                            ) : (
                              <Copy size={13} aria-hidden />
                            )}
                            {logCopied ? "Copied" : "Copy log"}
                          </button>
                        )}
                      </div>
                      {logOpen &&
                        (compileResult.log ? (
                          <pre className="max-h-80 overflow-auto whitespace-pre-wrap break-words border-t border-line bg-bg px-3 py-3 font-mono text-xs leading-relaxed text-muted">
                            {compileResult.log}
                          </pre>
                        ) : (
                          <p className="border-t border-line px-3 py-3 text-sm text-muted">
                            No compiler log was returned.
                          </p>
                        ))}
                    </div>
                  )}
                </div>
              </section>
            )}
          </>
        )}
      </div>
    </div>
  );
}
