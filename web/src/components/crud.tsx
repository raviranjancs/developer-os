"use client";

import { useCallback, useEffect, useState, type FormEvent } from "react";
import { Pencil, Plus, Trash2, X } from "lucide-react";
import { collectionApi, compact, type Entity } from "@/lib/api";
import { Alert, Spinner } from "./ui";
import { useDialog } from "@/lib/use-dialog";

export interface FieldDef {
  key: string;
  label: string;
  type?: "text" | "textarea" | "url" | "date" | "number" | "checkbox" | "select";
  /** Plain values, or {value,label} pairs (e.g. a problem picker). */
  options?: (string | { value: string; label: string })[];
  placeholder?: string;
  required?: boolean;
  hint?: string;
  /** Render at half width on wider screens. */
  half?: boolean;
  /** Preselected value when adding a new entry (e.g. status DRAFT). */
  defaultValue?: string;
  /** Textarea height in rows (default 4). */
  rows?: number;
  /** Monospace textarea/input — for code and complexity notation. */
  mono?: boolean;
  /** Send select/text values as numbers (e.g. a foreign-key id). */
  valueType?: "number";
}

interface Props {
  segment: string;
  title: string;
  description: string;
  fields: FieldDef[];
  /** Field shown as the item heading, with optional fallbacks. */
  titleKeys: string[];
  subtitleKeys?: string[];
  addLabel: string;
  emptyText: string;
  /** Called after the list loads or changes (e.g. to refresh a picker). */
  onChanged?: () => void;
  /** Status-view filter (sub-tabs): only matching entries are listed. */
  filter?: (item: Entity) => boolean;
}

type Draft = Record<string, string | boolean>;

function toDraft(item: Entity | null, fields: FieldDef[]): Draft {
  const draft: Draft = {};
  for (const f of fields) {
    const v = item?.[f.key];
    draft[f.key] =
      f.type === "checkbox"
        ? Boolean(v)
        : v === null || v === undefined
          ? (item === null ? (f.defaultValue ?? "") : "")
          : String(v).slice(0, f.type === "date" ? 10 : undefined);
  }
  return draft;
}

function toBody(
  draft: Draft,
  fields: FieldDef[],
  existing?: Entity | null,
): Record<string, unknown> {
  const body: Record<string, unknown> = {};
  for (const f of fields) {
    const v = draft[f.key];
    if (f.type === "checkbox") body[f.key] = Boolean(v);
    else if (f.type === "number" || f.valueType === "number")
      body[f.key] = v === "" ? null : Number(v);
    else {
      const text = typeof v === "string" ? v.trim() : v;
      // Explicit null clears the field server-side (full-replacement PUT);
      // omitting it would silently keep the old value.
      body[f.key] = text === "" ? null : text;
    }
  }
  if (!existing) return compact(body); // create: send only filled fields
  // Phase 17 QA fix: PUT is full replacement, so round-trip the loaded
  // entity under the form values — fields the form does not show
  // (e.g. experience technologies/responsibilities, skill icon/featured)
  // must not be wiped by an unrelated edit.
  const { id: _id, ownerId: _ownerId, createdAt: _c, updatedAt: _u, ...rest } = existing;
  return { ...rest, ...body };
}

function pick(item: Entity, keys: string[]): string {
  for (const k of keys) {
    const v = item[k];
    if (typeof v === "string" && v.trim()) return v;
    if (typeof v === "number") return String(v);
  }
  return "Untitled";
}

export function CrudSection({
  segment,
  title,
  description,
  fields,
  titleKeys,
  subtitleKeys = [],
  addLabel,
  emptyText,
  onChanged,
  filter,
}: Props) {
  const api = collectionApi<Entity>(segment);
  const [items, setItems] = useState<Entity[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [editing, setEditing] = useState<Entity | "new" | null>(null);
  const [draft, setDraft] = useState<Draft>({});
  const [saving, setSaving] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState<Entity | null>(null);
  const [deleting, setDeleting] = useState(false);

  const load = useCallback(async () => {
    try {
      const data = await api.list();
      setItems(Array.isArray(data) ? data : []);
      setError(null);
      onChanged?.();
    } catch (e) {
      setItems([]);
      setError(e instanceof Error ? e.message : "Could not load this section.");
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [segment]);

  useEffect(() => {
    void load();
  }, [load]);

  function openEditor(item: Entity | "new") {
    setEditing(item);
    setDraft(toDraft(item === "new" ? null : item, fields));
    setNotice(null);
    setError(null);
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const body = toBody(draft, fields, editing === "new" ? null : editing);
      if (editing === "new") await api.create(body);
      else if (editing?.id !== undefined) await api.update(editing.id, body);
      setEditing(null);
      setNotice(editing === "new" ? "Added." : "Changes saved.");
      await load();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not save. Please try again.");
    } finally {
      setSaving(false);
    }
  }

  async function onDelete() {
    if (!confirmDelete || confirmDelete.id === undefined) return;
    setDeleting(true);
    setError(null);
    try {
      await api.remove(confirmDelete.id);
      setConfirmDelete(null);
      setNotice("Deleted.");
      await load();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not delete. Please try again.");
    } finally {
      setDeleting(false);
    }
  }

  const visibleItems = items === null ? null : filter ? items.filter(filter) : items;

  return (
    <section aria-label={title}>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 className="font-serif text-2xl tracking-tight">{title}</h2>
          <p className="mt-1 max-w-lg text-sm leading-relaxed text-muted">{description}</p>
        </div>
        {editing === null && (
          <button type="button" className="btn-primary px-4 py-2" onClick={() => openEditor("new")}>
            <Plus size={16} aria-hidden /> {addLabel}
          </button>
        )}
      </div>

      <div className="mt-4 space-y-3">
        {error && <Alert kind="error">{error}</Alert>}
        {notice && !error && <Alert kind="success">{notice}</Alert>}
      </div>

      {editing !== null && (
        <form onSubmit={onSubmit} className="card mt-5 p-5">
          <div className="flex items-center justify-between">
            <h3 className="font-serif text-xl">
              {editing === "new" ? addLabel : `Edit ${pick(editing, titleKeys)}`}
            </h3>
            <button
              type="button"
              onClick={() => setEditing(null)}
              aria-label="Close form"
              className="rounded p-1.5 text-muted transition hover:text-ink"
            >
              <X size={18} aria-hidden />
            </button>
          </div>
          <div className="mt-5 grid gap-4 sm:grid-cols-2">
            {fields.map((f) => {
              const id = `${segment}-${f.key}`;
              const value = draft[f.key];
              return (
                <div key={f.key} className={f.half ? "" : "sm:col-span-2"}>
                  {f.type === "checkbox" ? (
                    <label htmlFor={id} className="flex cursor-pointer items-center gap-2.5 pt-6 text-sm font-medium">
                      <input
                        id={id}
                        type="checkbox"
                        checked={Boolean(value)}
                        onChange={(e) => setDraft((d) => ({ ...d, [f.key]: e.target.checked }))}
                        className="h-4 w-4 accent-[rgb(var(--accent))]"
                      />
                      {f.label}
                    </label>
                  ) : (
                    <>
                      <label className="label" htmlFor={id}>
                        {f.label}
                        {f.required && <span aria-hidden className="text-accent"> *</span>}
                      </label>
                      {f.type === "textarea" ? (
                        <textarea
                          id={id}
                          aria-describedby={f.hint ? `${id}-hint` : undefined}
                          rows={f.rows ?? 4}
                          required={f.required}
                          placeholder={f.placeholder}
                          value={String(value ?? "")}
                          onChange={(e) => setDraft((d) => ({ ...d, [f.key]: e.target.value }))}
                          className={`input resize-y ${f.mono ? "font-mono text-[13px] leading-relaxed" : ""}`}
                        />
                      ) : f.type === "select" ? (
                        <select
                          id={id}
                          aria-describedby={f.hint ? `${id}-hint` : undefined}
                          required={f.required}
                          value={String(value ?? "")}
                          onChange={(e) => setDraft((d) => ({ ...d, [f.key]: e.target.value }))}
                          className="input"
                        >
                          <option value="">Select…</option>
                          {f.options?.map((o) =>
                            typeof o === "string" ? (
                              <option key={o} value={o}>{o}</option>
                            ) : (
                              <option key={o.value} value={o.value}>{o.label}</option>
                            ),
                          )}
                        </select>
                      ) : (
                        <input
                          id={id}
                          aria-describedby={f.hint ? `${id}-hint` : undefined}
                          type={f.type ?? "text"}
                          required={f.required}
                          placeholder={f.placeholder}
                          value={String(value ?? "")}
                          onChange={(e) => setDraft((d) => ({ ...d, [f.key]: e.target.value }))}
                          className={`input ${f.mono ? "font-mono text-[13px]" : ""}`}
                        />
                      )}
                      {f.hint && (
                        <p id={`${id}-hint`} className="mt-1.5 text-xs text-faint">
                          {f.hint}
                        </p>
                      )}
                    </>
                  )}
                </div>
              );
            })}
          </div>
          <div className="mt-6 flex gap-2.5">
            <button type="submit" className="btn-primary" disabled={saving}>
              {saving ? "Saving…" : editing === "new" ? addLabel : "Save changes"}
            </button>
            <button type="button" className="btn-ghost" onClick={() => setEditing(null)} disabled={saving}>
              Cancel
            </button>
          </div>
        </form>
      )}

      <div className="mt-5">
        {visibleItems === null ? (
          <Spinner label={`Loading ${title.toLowerCase()}…`} />
        ) : visibleItems.length === 0 ? (
          <div className="rounded-xl border border-dashed border-line px-5 py-8 text-center text-sm text-muted">
            {emptyText}
          </div>
        ) : (
          <ul className="divide-y divide-line rounded-xl border border-line bg-surface">
            {visibleItems.map((item, i) => {
              const subtitle = subtitleKeys
                .map((k) => item[k])
                .filter(
                  (v): v is string | number =>
                    (typeof v === "string" && v.trim().length > 0) || typeof v === "number",
                )
                .join(" · ");
              return (
                <li key={String(item.id ?? i)} className="flex items-start justify-between gap-4 px-5 py-4">
                  <div className="min-w-0">
                    <p className="truncate font-medium">{pick(item, titleKeys)}</p>
                    {subtitle && <p className="mt-0.5 truncate text-sm text-muted">{subtitle}</p>}
                    {typeof item.displayOrder === "number" && (
                      <p className="mt-1 font-mono text-[11px] uppercase tracking-wider text-faint">
                        Order {item.displayOrder}
                      </p>
                    )}
                  </div>
                  <div className="flex shrink-0 gap-1.5">
                    <button
                      type="button"
                      onClick={() => openEditor(item)}
                      aria-label={`Edit ${pick(item, titleKeys)}`}
                      className="inline-flex items-center gap-1.5 rounded border border-line px-3 py-1.5 text-[13px] font-medium transition hover:border-faint"
                    >
                      <Pencil size={13} aria-hidden /> Edit
                    </button>
                    <button
                      type="button"
                      onClick={() => setConfirmDelete(item)}
                      aria-label={`Delete ${pick(item, titleKeys)}`}
                      className="inline-flex items-center gap-1.5 rounded border border-line px-3 py-1.5 text-[13px] font-medium text-danger transition hover:border-danger/50"
                    >
                      <Trash2 size={13} aria-hidden /> Delete
                    </button>
                  </div>
                </li>
              );
            })}
          </ul>
        )}
      </div>

      {confirmDelete && (
        <DeleteDialog
          title={pick(confirmDelete, titleKeys)}
          deleting={deleting}
          onCancel={() => setConfirmDelete(null)}
          onDelete={onDelete}
        />
      )}
    </section>
  );
}

function DeleteDialog({
  title,
  deleting,
  onCancel,
  onDelete,
}: {
  title: string;
  deleting: boolean;
  onCancel: () => void;
  onDelete: () => void;
}) {
  const dialogRef = useDialog<HTMLDivElement>({
    onClose: onCancel,
    closeDisabled: deleting,
  });
  return (
    <div
      className="fixed inset-0 z-50 flex items-end justify-center bg-ink/50 p-4 sm:items-center"
    >
      <div
        ref={dialogRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="delete-title"
        aria-describedby="delete-description"
        className="card w-full max-w-sm p-6"
      >
        <h3 id="delete-title" className="font-serif text-xl">Delete this entry?</h3>
        <p id="delete-description" className="mt-2 text-sm leading-relaxed text-muted">
          “{title}” will be permanently removed. This cannot be undone.
        </p>
        <div className="mt-6 flex justify-end gap-2.5">
          <button type="button" className="btn-ghost" onClick={onCancel} disabled={deleting}>
            Keep it
          </button>
          <button type="button" className="btn-danger" onClick={onDelete} disabled={deleting}>
            {deleting ? "Deleting…" : "Delete"}
          </button>
        </div>
      </div>
    </div>
  );
}
