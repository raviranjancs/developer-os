"use client";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Check, Copy, Globe, Link2, Lock, Play, Plus, Save, Trash2 } from "lucide-react";
import {
  playgroundsApi, type CodePlayground, type PlaygroundLanguage, type PlaygroundRunResult,
} from "@/lib/api";
import { Alert, Spinner } from "@/components/ui";

const FALLBACK_LANGUAGES: PlaygroundLanguage[] = [
  { id: "java", name: "Java", starterCode: "public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Hello, VEYRA!\");\n    }\n}\n" },
  { id: "python", name: "Python", starterCode: "print(\"Hello, VEYRA!\")\n" },
  { id: "javascript", name: "JavaScript", starterCode: "console.log(\"Hello, VEYRA!\");\n" },
  { id: "typescript", name: "TypeScript", starterCode: "const msg: string = \"Hello, VEYRA!\";\nconsole.log(msg);\n" },
  { id: "rust", name: "Rust", starterCode: "fn main() {\n    println!(\"Hello, VEYRA!\");\n}\n" },
  { id: "go", name: "Go", starterCode: "package main\n\nimport \"fmt\"\n\nfunc main() {\n    fmt.Println(\"Hello, VEYRA!\")\n}\n" },
  { id: "cpp", name: "C++", starterCode: "#include <bits/stdc++.h>\nusing namespace std;\n\nint main() {\n    cout << \"Hello, VEYRA!\" << endl;\n    return 0;\n}\n" },
  { id: "c", name: "C", starterCode: "#include <stdio.h>\n\nint main(void) {\n    printf(\"Hello, VEYRA!\\n\");\n    return 0;\n}\n" },
];

type Form = { title: string; language: string; code: string; stdin: string; visibility: "PUBLIC" | "PRIVATE" };

export function PlaygroundStudio() {
  const [items, setItems] = useState<CodePlayground[] | null>(null);
  const [languages, setLanguages] = useState<PlaygroundLanguage[]>(FALLBACK_LANGUAGES);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [query, setQuery] = useState("");
  const [selectedId, setSelectedId] = useState<string | number | "new" | null>(null);
  const [form, setForm] = useState<Form | null>(null);
  const [dirty, setDirty] = useState(false);
  const [busy, setBusy] = useState(false);
  const [running, setRunning] = useState(false);
  const [result, setResult] = useState<PlaygroundRunResult | null>(null);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [copied, setCopied] = useState<string | null>(null);
  const codeRef = useRef<HTMLTextAreaElement>(null);

  const load = useCallback(async () => {
    try {
      const [list, langs] = await Promise.all([
        playgroundsApi.list(),
        playgroundsApi.languages().catch(() => FALLBACK_LANGUAGES),
      ]);
      setItems(list);
      if (langs.length) setLanguages(langs);
      return list;
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not load playgrounds.");
      return [];
    }
  }, []);
  useEffect(() => { void load(); }, [load]);

  const visible = useMemo(() => (items ?? []).filter((p) =>
    !query.trim() || `${p.title} ${p.language}`.toLowerCase().includes(query.trim().toLowerCase())),
  [items, query]);
  const selected = useMemo(
    () => (items ?? []).find((p) => p.id === selectedId) ?? null, [items, selectedId]);

  function open(p: CodePlayground) {
    setSelectedId(p.id);
    setForm({ title: p.title, language: p.language, code: p.code, stdin: p.stdin ?? "",
      visibility: p.visibility === "PUBLIC" ? "PUBLIC" : "PRIVATE" });
    setDirty(false); setResult(null); setConfirmDelete(false); setError(null);
  }
  function startNew() {
    const lang = languages[0] ?? FALLBACK_LANGUAGES[0];
    setSelectedId("new");
    setForm({ title: "Untitled playground", language: lang.id, code: lang.starterCode,
      stdin: "", visibility: "PRIVATE" });
    setDirty(true); setResult(null); setConfirmDelete(false); setError(null);
  }
  function patch(next: Partial<Form>) {
    setForm((f) => (f ? { ...f, ...next } : f));
    setDirty(true);
  }
  function changeLanguage(id: string) {
    if (!form) return;
    const starter = languages.find((l) => l.id === id)?.starterCode ?? "";
    const currentStarter = languages.find((l) => l.id === form.language)?.starterCode ?? "";
    // Only swap in the starter when the editor still holds a starter/empty.
    patch({ language: id, code: !form.code.trim() || form.code === currentStarter ? starter : form.code });
  }

  const save = useCallback(async (): Promise<CodePlayground | null> => {
    if (!form) return null;
    if (!form.title.trim() || !form.code.trim()) {
      setError("Title and code are required."); return null;
    }
    setBusy(true); setError(null);
    const body = { title: form.title.trim(), language: form.language, code: form.code,
      stdin: form.stdin || null, visibility: form.visibility };
    try {
      const saved = selectedId === "new" || selectedId === null
        ? await playgroundsApi.create(body)
        : await playgroundsApi.update(selectedId, body);
      setSelectedId(saved.id); setDirty(false); setNotice("Playground saved.");
      await load();
      return saved;
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not save playground.");
      return null;
    } finally { setBusy(false); }
  }, [form, selectedId, load]);

  async function run() {
    setRunning(true); setError(null); setResult(null);
    try {
      const saved = dirty || selectedId === "new" ? await save() : selected;
      if (!saved) return;
      setResult(await playgroundsApi.run(saved.id));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Run failed.");
    } finally { setRunning(false); }
  }

  async function remove() {
    if (!selected) return;
    setBusy(true);
    try {
      await playgroundsApi.remove(selected.id);
      setSelectedId(null); setForm(null); setResult(null);
      setNotice("Playground deleted."); await load();
    } catch (e) { setError(e instanceof Error ? e.message : "Could not delete playground."); }
    finally { setBusy(false); setConfirmDelete(false); }
  }

  async function copy(text: string, key: string) {
    try { await navigator.clipboard.writeText(text); setCopied(key); setTimeout(() => setCopied(null), 2000); }
    catch { setError("Copy failed — select and copy manually."); }
  }

  function onCodeKeyDown(e: React.KeyboardEvent<HTMLTextAreaElement>) {
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "s") {
      e.preventDefault(); void save(); return;
    }
    if ((e.ctrlKey || e.metaKey) && e.key === "Enter") {
      e.preventDefault(); void run(); return;
    }
    if (e.key === "Tab") {
      e.preventDefault();
      const el = codeRef.current; if (!el || !form) return;
      const { selectionStart: s, selectionEnd: en } = el;
      const next = `${form.code.slice(0, s)}    ${form.code.slice(en)}`;
      patch({ code: next });
      requestAnimationFrame(() => { el.selectionStart = el.selectionEnd = s + 4; });
    }
  }

  if (items === null && !error) return <Spinner label="Loading playgrounds…" />;
  const lineCount = form ? form.code.split("\n").length : 0;

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center gap-3">
        <input aria-label="Search playgrounds" placeholder="Search title, language…" value={query}
          onChange={(e) => setQuery(e.target.value)} className="input max-w-xs" />
        <button type="button" onClick={startNew} className="btn-primary ml-auto px-4 py-2">
          <Plus size={15} aria-hidden /> New playground</button>
      </div>
      {error && <Alert kind="error">{error}</Alert>}
      {notice && !error && <Alert kind="success">{notice}</Alert>}

      <div className="grid gap-5 lg:grid-cols-[280px_minmax(0,1fr)]">
        <section aria-label="Your playgrounds" className="card h-fit p-3">
          {visible.length === 0 ? (
            <p className="p-3 text-sm text-muted">
              {(items ?? []).length === 0
                ? "No playgrounds yet. Create one — private by default, shareable when you choose."
                : "No playgrounds match this search."}
            </p>
          ) : (
            <ul className="space-y-1">
              {visible.map((p) => (
                <li key={p.id}>
                  <button type="button" onClick={() => open(p)} aria-current={selectedId === p.id}
                    className={`w-full rounded-lg px-3 py-2 text-left ${selectedId === p.id ? "bg-raised" : "hover:bg-raised/60"}`}>
                    <span className="block truncate text-sm font-medium text-ink">{p.title}</span>
                    <span className="mt-0.5 flex gap-2 text-xs text-faint">
                      <span className="badge">{p.language}</span>
                      <span>{p.visibility === "PUBLIC" ? "Public" : "Private"}</span>
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>

        {form ? (
          <section aria-label="Playground editor" className="card space-y-4 p-5">
            <div className="grid gap-4 sm:grid-cols-[minmax(0,1fr)_180px]">
              <div><label className="label" htmlFor="pg-title">Title</label>
                <input id="pg-title" className="input" value={form.title} maxLength={160}
                  onChange={(e) => patch({ title: e.target.value })} /></div>
              <div><label className="label" htmlFor="pg-lang">Language</label>
                <select id="pg-lang" className="input" value={form.language}
                  onChange={(e) => changeLanguage(e.target.value)}>
                  {languages.map((l) => <option key={l.id} value={l.id}>{l.name}</option>)}
                </select></div>
            </div>

            <div>
              <label className="label" htmlFor="pg-code">
                Code <span className="text-faint">({lineCount} lines{dirty ? " · unsaved" : ""})</span>
              </label>
              <textarea id="pg-code" ref={codeRef} spellCheck={false} value={form.code}
                onChange={(e) => patch({ code: e.target.value })} onKeyDown={onCodeKeyDown}
                className="input min-h-80 font-mono text-[13px] leading-relaxed" />
              <p className="mt-1 text-xs text-faint">Tab indents · Ctrl/Cmd+S saves · Ctrl/Cmd+Enter runs</p>
            </div>

            <div><label className="label" htmlFor="pg-stdin">Input (stdin, optional)</label>
              <textarea id="pg-stdin" spellCheck={false} value={form.stdin} maxLength={10000}
                onChange={(e) => patch({ stdin: e.target.value })}
                className="input min-h-20 font-mono text-[13px]" /></div>

            <div className="flex flex-wrap items-center gap-2">
              <div className="flex gap-2" role="group" aria-label="Visibility">
                {(["PRIVATE", "PUBLIC"] as const).map((v) => (
                  <button key={v} type="button" aria-pressed={form.visibility === v}
                    onClick={() => patch({ visibility: v })}
                    className={form.visibility === v ? "btn-primary px-3 py-2 text-sm" : "btn-ghost px-3 py-2 text-sm"}>
                    {v === "PUBLIC" ? <Globe size={14} aria-hidden /> : <Lock size={14} aria-hidden />}
                    {v === "PUBLIC" ? "Public — share link works" : "Private — only you"}
                  </button>
                ))}
              </div>
              <div className="ml-auto flex flex-wrap gap-2">
                <button type="button" className="btn-ghost px-3 py-2 text-sm"
                  onClick={() => void copy(form.code, "code")}>
                  {copied === "code" ? <Check size={14} aria-hidden /> : <Copy size={14} aria-hidden />} Copy code</button>
                {selected && form.visibility === "PUBLIC" && !dirty && (
                  <button type="button" className="btn-ghost px-3 py-2 text-sm"
                    onClick={() => void copy(`${window.location.origin}/play/${selected.shareSlug}`, "link")}>
                    {copied === "link" ? <Check size={14} aria-hidden /> : <Link2 size={14} aria-hidden />} Copy share link</button>
                )}
                <button type="button" className="btn-ghost px-4 py-2" disabled={busy || running}
                  onClick={() => void save()}>
                  <Save size={15} aria-hidden /> {busy ? "Saving…" : "Save"}</button>
                <button type="button" className="btn-primary px-4 py-2" disabled={busy || running}
                  onClick={() => void run()}>
                  <Play size={15} aria-hidden /> {running ? "Running…" : "Run"}</button>
              </div>
            </div>

            {result && (
              <section aria-label="Run output" className="rounded-lg border border-line bg-raised/40 p-4">
                {!result.configured ? (
                  <>
                    <h3 className="font-heading font-semibold">Run — Coming soon</h3>
                    <p className="mt-1 text-sm text-muted">{result.message ??
                      "Running code is coming soon. Your playground is saved; copy the code to run it locally."}</p>
                  </>
                ) : (
                  <>
                    <p className="flex flex-wrap gap-2 text-xs text-faint">
                      <span className="badge">{result.status}</span>
                      {result.exitCode != null && <span>exit {result.exitCode}</span>}
                      {result.durationMs != null && <span>{result.durationMs} ms</span>}
                    </p>
                    {result.message && <p className="mt-2 text-sm text-muted">{result.message}</p>}
                    {result.stdout && (
                      <><h4 className="label mt-3">Output</h4>
                      <pre className="overflow-auto rounded-lg border border-line bg-surface p-3 font-mono text-[13px]"><code>{result.stdout}</code></pre></>
                    )}
                    {result.stderr && (
                      <><h4 className="label mt-3">Errors</h4>
                      <pre className="overflow-auto rounded-lg border border-line bg-surface p-3 font-mono text-[13px]"><code>{result.stderr}</code></pre></>
                    )}
                    {!result.stdout && !result.stderr && (
                      <p className="mt-2 text-sm text-muted">No output.</p>)}
                  </>
                )}
              </section>
            )}

            {selected && (
              <div className="flex gap-2 border-t border-line pt-4">
                {confirmDelete ? (
                  <>
                    <button type="button" className="btn-danger px-3 py-1.5 text-sm" disabled={busy}
                      onClick={() => void remove()}>Confirm delete</button>
                    <button type="button" className="btn-ghost px-3 py-1.5 text-sm"
                      onClick={() => setConfirmDelete(false)}>Keep</button>
                  </>
                ) : (
                  <button type="button" className="btn-ghost px-3 py-1.5 text-sm"
                    onClick={() => setConfirmDelete(true)}>
                    <Trash2 size={14} aria-hidden /> Delete playground</button>
                )}
              </div>
            )}
          </section>
        ) : (
          <section className="card p-8 text-center text-sm text-muted">
            Pick a playground on the left, or create a new one to start coding.
          </section>
        )}
      </div>
    </div>
  );
}
