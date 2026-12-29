"use client";
import { useCallback, useEffect, useMemo, useState } from "react";
import { Check, Copy, Link2, Lock, Globe, Pencil, Plus, Trash2 } from "lucide-react";
import { snippetsApi, type CodeSnippet } from "@/lib/api";
import { Alert, Spinner } from "@/components/ui";

const LANGUAGES = ["java","typescript","javascript","python","rust","go","sql","bash","html","css","json","yaml","other"];
type Form = { title: string; language: string; description: string; code: string; visibility: "PUBLIC"|"PRIVATE"; tags: string };
const EMPTY: Form = { title: "", language: "java", description: "", code: "", visibility: "PRIVATE", tags: "" };

export function SnippetsStudio() {
  const [items, setItems] = useState<CodeSnippet[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState<"ALL"|"PUBLIC"|"PRIVATE">("ALL");
  const [editing, setEditing] = useState<CodeSnippet | "new" | null>(null);
  const [form, setForm] = useState<Form>(EMPTY);
  const [busy, setBusy] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState<string | number | null>(null);
  const [copied, setCopied] = useState<string | null>(null);
  const load = useCallback(async () => {
    try { setItems(await snippetsApi.list()); }
    catch (e) { setError(e instanceof Error ? e.message : "Could not load snippets."); }
  }, []);
  useEffect(() => { void load(); }, [load]);
  const visible = useMemo(() => (items ?? []).filter((s) =>
    (filter === "ALL" || s.visibility === filter) &&
    (!query.trim() || `${s.title} ${s.language} ${(s.tags ?? []).join(" ")}`.toLowerCase().includes(query.trim().toLowerCase()))), [items, filter, query]);
  function startNew() { setForm(EMPTY); setEditing("new"); setError(null); }
  function startEdit(s: CodeSnippet) {
    setForm({ title: s.title, language: s.language, description: s.description ?? "", code: s.code,
      visibility: s.visibility === "PUBLIC" ? "PUBLIC" : "PRIVATE", tags: (s.tags ?? []).join(", ") });
    setEditing(s); setError(null);
  }
  async function save() {
    if (!form.title.trim() || !form.code.trim()) { setError("Title and code are required."); return; }
    setBusy(true); setError(null);
    const body = { title: form.title.trim(), language: form.language, description: form.description.trim() || null,
      code: form.code, visibility: form.visibility,
      tags: form.tags.split(",").map((t) => t.trim()).filter(Boolean).slice(0, 10) };
    try {
      if (editing === "new") await snippetsApi.create(body);
      else if (editing) await snippetsApi.update(editing.id, body);
      setEditing(null); setNotice("Snippet saved."); await load();
    } catch (e) { setError(e instanceof Error ? e.message : "Could not save snippet."); }
    finally { setBusy(false); }
  }
  async function remove(s: CodeSnippet) {
    setBusy(true);
    try { await snippetsApi.remove(s.id); setConfirmDelete(null); setNotice("Snippet deleted."); await load(); }
    catch (e) { setError(e instanceof Error ? e.message : "Could not delete snippet."); }
    finally { setBusy(false); }
  }
  async function copy(text: string, key: string) {
    try { await navigator.clipboard.writeText(text); setCopied(key); setTimeout(() => setCopied(null), 2000); }
    catch { setError("Copy failed — select and copy manually."); }
  }
  if (items === null && !error) return <Spinner label="Loading snippets…" />;
  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center gap-3">
        <input aria-label="Search snippets" placeholder="Search title, language, tag…" value={query}
          onChange={(e) => setQuery(e.target.value)} className="input max-w-xs" />
        <div className="flex gap-1" role="group" aria-label="Visibility filter">
          {(["ALL","PUBLIC","PRIVATE"] as const).map((f) => (
            <button key={f} type="button" onClick={() => setFilter(f)} aria-pressed={filter === f}
              className={filter === f ? "btn-primary px-3 py-1.5 text-sm" : "btn-ghost px-3 py-1.5 text-sm"}>{f === "ALL" ? "All" : f === "PUBLIC" ? "Public" : "Private"}</button>
          ))}
        </div>
        <button type="button" onClick={startNew} className="btn-primary ml-auto px-4 py-2"><Plus size={15} aria-hidden /> New snippet</button>
      </div>
      {error && <Alert kind="error">{error}</Alert>}
      {notice && !error && <Alert kind="success">{notice}</Alert>}
      {editing && (
        <section aria-label={editing === "new" ? "New snippet" : "Edit snippet"} className="card space-y-4 p-5">
          <div className="grid gap-4 sm:grid-cols-2">
            <div><label className="label" htmlFor="snip-title">Title</label>
              <input id="snip-title" className="input" value={form.title} maxLength={160}
                onChange={(e) => setForm({ ...form, title: e.target.value })} /></div>
            <div><label className="label" htmlFor="snip-lang">Language</label>
              <select id="snip-lang" className="input" value={form.language}
                onChange={(e) => setForm({ ...form, language: e.target.value })}>
                {LANGUAGES.map((l) => <option key={l} value={l}>{l}</option>)}
              </select></div>
          </div>
          <div><label className="label" htmlFor="snip-desc">Description (optional)</label>
            <input id="snip-desc" className="input" value={form.description} maxLength={500}
              onChange={(e) => setForm({ ...form, description: e.target.value })} /></div>
          <div><label className="label" htmlFor="snip-code">Code</label>
            <textarea id="snip-code" className="input min-h-56 font-mono text-[13px] leading-relaxed" spellCheck={false}
              value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value })} /></div>
          <div className="grid gap-4 sm:grid-cols-2">
            <div><label className="label" htmlFor="snip-tags">Tags (comma separated, max 10)</label>
              <input id="snip-tags" className="input" value={form.tags} placeholder="spring, redis"
                onChange={(e) => setForm({ ...form, tags: e.target.value })} /></div>
            <div><span className="label">Visibility</span>
              <div className="flex gap-2">
                {(["PRIVATE","PUBLIC"] as const).map((v) => (
                  <button key={v} type="button" aria-pressed={form.visibility === v}
                    onClick={() => setForm({ ...form, visibility: v })}
                    className={form.visibility === v ? "btn-primary px-3 py-2 text-sm" : "btn-ghost px-3 py-2 text-sm"}>
                    {v === "PUBLIC" ? <Globe size={14} aria-hidden /> : <Lock size={14} aria-hidden />} {v === "PUBLIC" ? "Public — share link works" : "Private — only you"}
                  </button>
                ))}
              </div></div>
          </div>
          <div className="flex gap-2">
            <button type="button" className="btn-primary px-4 py-2" disabled={busy} onClick={() => void save()}>{busy ? "Saving…" : "Save snippet"}</button>
            <button type="button" className="btn-ghost px-4 py-2" onClick={() => setEditing(null)}>Cancel</button>
          </div>
        </section>
      )}
      {visible.length === 0 && !editing ? (
        <div className="card p-8 text-center text-sm text-muted">
          {(items ?? []).length === 0 ? "No snippets yet. Save your first reusable code snippet — private by default, public only when you choose." : "No snippets match this search/filter."}
        </div>
      ) : (
        <ul className="space-y-4">
          {visible.map((s) => (
            <li key={s.id} className="card p-5">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <h3 className="font-heading font-semibold">{s.title}</h3>
                  <p className="mt-0.5 flex flex-wrap items-center gap-2 text-xs text-faint">
                    <span className="badge">{s.language}</span>
                    <span className="badge">{s.visibility === "PUBLIC" ? "Public" : "Private"}</span>
                    {(s.tags ?? []).map((t) => <span key={t}>#{t}</span>)}
                  </p>
                  {s.description && <p className="mt-2 text-sm text-muted">{s.description}</p>}
                </div>
                <div className="flex flex-wrap gap-2">
                  <button type="button" className="btn-ghost px-3 py-1.5 text-sm" onClick={() => void copy(s.code, `code-${s.id}`)}>
                    {copied === `code-${s.id}` ? <Check size={14} aria-hidden /> : <Copy size={14} aria-hidden />} Copy code</button>
                  {s.visibility === "PUBLIC" && (
                    <button type="button" className="btn-ghost px-3 py-1.5 text-sm"
                      onClick={() => void copy(`${window.location.origin}/s/${s.shareSlug}`, `link-${s.id}`)}>
                      {copied === `link-${s.id}` ? <Check size={14} aria-hidden /> : <Link2 size={14} aria-hidden />} Copy share link</button>
                  )}
                  <button type="button" className="btn-ghost px-3 py-1.5 text-sm" onClick={() => startEdit(s)}><Pencil size={14} aria-hidden /> Edit</button>
                  {confirmDelete === s.id ? (
                    <>
                      <button type="button" className="btn-danger px-3 py-1.5 text-sm" disabled={busy} onClick={() => void remove(s)}>Confirm delete</button>
                      <button type="button" className="btn-ghost px-3 py-1.5 text-sm" onClick={() => setConfirmDelete(null)}>Keep</button>
                    </>
                  ) : (
                    <button type="button" className="btn-ghost px-3 py-1.5 text-sm" onClick={() => setConfirmDelete(s.id)}><Trash2 size={14} aria-hidden /> Delete</button>
                  )}
                </div>
              </div>
              <pre className="mt-4 max-h-72 overflow-auto rounded-lg border border-line bg-raised/40 p-4 font-mono text-[13px] leading-relaxed"><code>{s.code}</code></pre>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
