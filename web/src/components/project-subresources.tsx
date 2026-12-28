"use client";

import { useCallback, useEffect, useState, type FormEvent } from "react";
import { Pencil, Trash2, X } from "lucide-react";
import { projectSubresourcesApi, projectsApi, type ProjectSubresource } from "@/lib/api";
import { Alert, Field, Spinner } from "@/components/ui";

/**
 * Legacy Project Editor sub-resources (Phase 13): milestones, tasks,
 * decisions and changelog for one of the owner's projects, backed by
 * /api/v1/me/projects/{id}/milestones|tasks|decisions|changelog.
 */

type Kind = "milestones" | "tasks" | "decisions" | "changelog";

const KINDS: { id: Kind; label: string; titleKey: string; fields: { key: string; label: string; required?: boolean; textarea?: boolean; options?: string[] }[] }[] = [
  {
    id: "milestones", label: "Milestones", titleKey: "title",
    fields: [
      { key: "title", label: "Title", required: true },
      { key: "versionTag", label: "Version tag" },
      { key: "description", label: "Description", textarea: true },
      { key: "status", label: "Status", options: ["PENDING", "IN_PROGRESS", "COMPLETED", "CANCELLED"] },
    ],
  },
  {
    id: "tasks", label: "Tasks", titleKey: "title",
    fields: [
      { key: "title", label: "Title", required: true },
      { key: "description", label: "Description", textarea: true },
      { key: "status", label: "Status", options: ["TODO", "IN_PROGRESS", "DONE"] },
      { key: "priority", label: "Priority", options: ["LOW", "MEDIUM", "HIGH", "URGENT"] },
    ],
  },
  {
    id: "decisions", label: "Decisions", titleKey: "decisionTitle",
    fields: [
      { key: "decisionTitle", label: "Decision", required: true },
      { key: "problemContext", label: "Problem context", textarea: true },
      { key: "decisionTaken", label: "Decision taken", textarea: true },
      { key: "tradeOffsConsidered", label: "Trade-offs considered", textarea: true },
      { key: "consequences", label: "Consequences", textarea: true },
      { key: "status", label: "Status", options: ["PROPOSED", "ACCEPTED", "SUPERSEDED", "REJECTED"] },
    ],
  },
  {
    id: "changelog", label: "Changelog", titleKey: "versionTag",
    fields: [
      { key: "versionTag", label: "Version tag", required: true },
      { key: "releaseSummary", label: "Release summary", textarea: true },
      { key: "commitHash", label: "Commit hash" },
    ],
  },
];

function singular(label: string): string {
  return label === "Changelog" ? "Changelog entry" : label.replace(/s$/, "");
}

export function ProjectSubresources() {
  const [projects, setProjects] = useState<{ id: string; title: string }[]>([]);
  const [projectId, setProjectId] = useState("");
  const [kind, setKind] = useState<Kind>("milestones");
  const [items, setItems] = useState<ProjectSubresource[]>([]);
  const [form, setForm] = useState<Record<string, string>>({});
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [editingId, setEditingId] = useState<string | null>(null);

  const active = KINDS.find((k) => k.id === kind) ?? KINDS[0];

  useEffect(() => {
    projectsApi.list()
      .then((list) => {
        const mapped = list.filter((p) => p.id != null)
          .map((p) => ({ id: String(p.id), title: p.title }));
        setProjects(mapped);
        if (mapped.length) setProjectId(mapped[0].id);
      })
      .catch((e: unknown) => setError(e instanceof Error ? e.message : "Could not load projects."))
      .finally(() => setLoading(false));
  }, []);

  const load = useCallback(async () => {
    if (!projectId) { setItems([]); return; }
    try {
      setItems(await projectSubresourcesApi.list(projectId, kind));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not load items.");
    }
  }, [projectId, kind]);

  useEffect(() => { void load(); }, [load]);

  async function add(e: FormEvent) {
    e.preventDefault();
    setBusy(true); setError(null); setNotice(null);
    try {
      const body: Record<string, unknown> = {};
      for (const f of active.fields) {
        const v = form[f.key]?.trim();
        if (v) body[f.key] = v;
      }
      if (editingId) {
        await projectSubresourcesApi.update(projectId, kind, editingId, body);
        setNotice(`${singular(active.label)} updated.`);
      } else {
        await projectSubresourcesApi.create(projectId, kind, body);
        setNotice(`${singular(active.label)} added.`);
      }
      setForm({}); setEditingId(null);
      await load();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not add item.");
    } finally { setBusy(false); }
  }

  async function remove(id: string) {
    if (!window.confirm("Delete this item? This cannot be undone.")) return;
    setBusy(true); setError(null);
    try {
      await projectSubresourcesApi.remove(projectId, kind, id);
      await load();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not delete item.");
    } finally { setBusy(false); }
  }

  if (loading) return <Spinner label="Loading project editor…" />;

  return (
    <section className="card space-y-5 p-5 sm:p-6" aria-label="Project editor">
      <div>
        <h2 className="font-serif text-2xl tracking-tight">Project Editor</h2>
        <p className="mt-1 text-sm text-muted">
          Milestones, tasks, decisions and changelog for a project — the legacy admin editor, per user.
        </p>
      </div>
      {error && <Alert kind="error">{error}</Alert>}
      {notice && <Alert kind="success">{notice}</Alert>}
      {projects.length === 0 ? (
        <p className="text-sm text-muted">Add a project above first, then manage its milestones, tasks, decisions and changelog here.</p>
      ) : (
        <>
          <Field label="Project" htmlFor="subresource-project">
            <select id="subresource-project" className="input" value={projectId}
              onChange={(e) => { setProjectId(e.target.value); setForm({}); setEditingId(null); }}>
              {projects.map((p) => <option key={p.id} value={p.id}>{p.title}</option>)}
            </select>
          </Field>
          <div className="flex flex-wrap gap-1" role="tablist" aria-label="Project sub-resources">
            {KINDS.map((k) => (
              <button key={k.id} type="button" role="tab" aria-selected={kind === k.id}
                onClick={() => { setKind(k.id); setForm({}); setEditingId(null); }}
                className={`rounded-lg px-3 py-1.5 text-xs font-medium ${kind === k.id ? "bg-accent/15 text-accent border border-accent/30" : "text-muted hover:text-fg"}`}>
                {k.label}
              </button>
            ))}
          </div>
          <ul className="space-y-2">
            {items.length === 0 && <li className="text-sm text-muted">No {active.label.toLowerCase()} yet.</li>}
            {items.map((item) => (
              <li key={String(item.id)} className="flex items-start justify-between gap-3 rounded-lg border border-line p-3 text-sm">
                <span>
                  <span className="font-medium">{String(item[active.titleKey] ?? item.title ?? item.id)}</span>
                  {typeof item.status === "string" && <span className="badge ml-2">{item.status}</span>}
                  {typeof item.description === "string" && item.description && (
                    <span className="block text-muted">{item.description}</span>
                  )}
                  {typeof item.releaseSummary === "string" && item.releaseSummary && (
                    <span className="block text-muted">{item.releaseSummary}</span>
                  )}
                </span>
                <span className="flex shrink-0 gap-2">
                  <button type="button" aria-label="Edit item" disabled={busy}
                    onClick={() => { setEditingId(String(item.id));
                      setForm(Object.fromEntries(active.fields.map((f) => [f.key, item[f.key] == null ? "" : String(item[f.key])]))); }}
                    className="text-muted hover:text-ink">
                    <Pencil size={16} aria-hidden />
                  </button>
                  <button type="button" aria-label="Delete item" disabled={busy}
                    onClick={() => void remove(String(item.id))}
                    className="text-muted hover:text-danger">
                    <Trash2 size={16} aria-hidden />
                  </button>
                </span>
              </li>
            ))}
          </ul>
          <form onSubmit={add} className="space-y-4 border-t border-line pt-4">
            {active.fields.map((f) => (
              <Field key={f.key} label={f.label} htmlFor={`sub-${f.key}`}>
                {f.options ? (
                  <select id={`sub-${f.key}`} className="input" value={form[f.key] ?? ""}
                    onChange={(e) => setForm((s) => ({ ...s, [f.key]: e.target.value }))}>
                    <option value="">Select…</option>
                    {f.options.map((o) => <option key={o} value={o}>{o}</option>)}
                  </select>
                ) : f.textarea ? (
                  <textarea id={`sub-${f.key}`} className="input" rows={3} required={f.required}
                    value={form[f.key] ?? ""}
                    onChange={(e) => setForm((s) => ({ ...s, [f.key]: e.target.value }))} />
                ) : (
                  <input id={`sub-${f.key}`} className="input" required={f.required}
                    value={form[f.key] ?? ""}
                    onChange={(e) => setForm((s) => ({ ...s, [f.key]: e.target.value }))} />
                )}
              </Field>
            ))}
            <div className="flex flex-wrap gap-2">
              <button type="submit" disabled={busy || !projectId} className="btn-primary px-4 py-2">
                {busy ? "Saving…" : editingId ? "Save changes" : `Add ${singular(active.label).toLowerCase()}`}
              </button>
              {editingId && (
                <button type="button" disabled={busy} className="btn-ghost inline-flex items-center gap-1 px-4 py-2"
                  onClick={() => { setEditingId(null); setForm({}); }}>
                  <X size={15} aria-hidden /> Cancel edit
                </button>)}
            </div>
          </form>
        </>
      )}
    </section>
  );
}
