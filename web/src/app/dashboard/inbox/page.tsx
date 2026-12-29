"use client";

import { useCallback, useEffect, useState } from "react";
import {
  Building2,
  ChevronLeft,
  ChevronRight,
  Inbox as InboxIcon,
  Mail,
  ShieldAlert,
  Trash2,
} from "lucide-react";
import {
  INBOX_STATUSES,
  inboxApi,
  type InboxItem,
  type Page,
} from "@/lib/api";
import { Alert, PageHeading, Spinner } from "@/components/ui";

const PAGE_SIZE = 20;

const STATUS_LABELS: Record<string, string> = {
  NEW: "New",
  CONTACTED: "Contacted",
  CLOSED: "Closed",
  INTERVIEW: "Interview",
  NEGOTIATION: "Negotiation",
  COMPLETED: "Completed",
  REJECTED: "Rejected",
};

function statusLabel(status: string): string {
  return STATUS_LABELS[status] ?? status;
}

function formatDateTime(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: "medium",
    timeStyle: "short",
  }).format(date);
}

function InboxCard({
  item,
  onUpdated,
  onDeleted,
}: {
  item: InboxItem;
  onUpdated: (item: InboxItem) => void;
  onDeleted: (id: string) => void;
}) {
  const [notes, setNotes] = useState(item.notes ?? "");
  const [busy, setBusy] = useState<"status" | "notes" | "delete" | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);

  async function changeStatus(status: string) {
    setBusy("status");
    setError(null);
    try {
      onUpdated(await inboxApi.update(item.id, { status }));
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not update the status.");
    } finally {
      setBusy(null);
    }
  }

  async function saveNotes() {
    setBusy("notes");
    setError(null);
    setSaved(false);
    try {
      onUpdated(await inboxApi.update(item.id, { notes }));
      setSaved(true);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not save your notes.");
    } finally {
      setBusy(null);
    }
  }

  async function deleteItem() {
    if (!window.confirm(`Delete the message from ${item.name}? This cannot be undone.`)) return;
    setBusy("delete"); setError(null);
    try { await inboxApi.remove(item.id); onDeleted(item.id); }
    catch (err) { setError(err instanceof Error ? err.message : "Could not delete the message."); }
    finally { setBusy(null); }
  }

  const notesDirty = notes !== (item.notes ?? "");

  return (
    <li className="card p-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h2 className="font-serif text-2xl leading-tight tracking-tight">{item.name}</h2>
          <p className="mt-1 flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-muted">
            <a
              href={`mailto:${item.email}`}
              className="inline-flex items-center gap-1.5 transition hover:text-ink"
            >
              <Mail size={14} aria-hidden className="text-faint" />
              {item.email}
            </a>
            {item.company && (
              <span className="inline-flex items-center gap-1.5">
                <Building2 size={14} aria-hidden className="text-faint" />
                {item.company}
              </span>
            )}
          </p>
        </div>
        <div className="flex flex-col items-end gap-1.5">
          <time
            dateTime={item.createdAt}
            className="font-mono text-[11px] uppercase tracking-wider text-faint"
          >
            {formatDateTime(item.createdAt)}
          </time>
          {item.source === "BUSINESS" ? (
            <span className="inline-flex items-center rounded-full bg-[#007A74] px-2 py-0.5 font-mono text-[10px] uppercase tracking-wider text-white">
              Business enquiry
            </span>
          ) : (
            <span className="inline-flex items-center rounded-full border border-line px-2 py-0.5 font-mono text-[10px] uppercase tracking-wider text-muted">
              Portfolio contact
            </span>
          )}
          {item.spam && (
            <span className="inline-flex items-center gap-1 rounded-full border border-danger/40 bg-danger/10 px-2 py-0.5 font-mono text-[10px] uppercase tracking-wider text-danger">
              <ShieldAlert size={10} aria-hidden /> Flagged as spam
            </span>
          )}
        </div>
      </div>

      {item.subject && <p className="mt-4 text-sm font-semibold">{item.subject}</p>}
      <p className="mt-2 whitespace-pre-line text-sm leading-relaxed text-muted">
        {item.message}
      </p>

      {error && (
        <div className="mt-4">
          <Alert kind="error">{error}</Alert>
        </div>
      )}

      <div className="mt-5 flex flex-wrap items-end gap-4 border-t border-line pt-5">
        <div>
          <label className="label" htmlFor={`status-${item.id}`}>
            Status
          </label>
          <select
            id={`status-${item.id}`}
            value={item.status}
            disabled={busy !== null}
            onChange={(e) => void changeStatus(e.target.value)}
            className="input w-auto min-w-40"
          >
            {/* Keep an unknown legacy status selectable until it is changed. */}
            {!(INBOX_STATUSES as readonly string[]).includes(item.status) && (
              <option value={item.status}>{statusLabel(item.status)}</option>
            )}
            {INBOX_STATUSES.map((status) => (
              <option key={status} value={status}>
                {statusLabel(status)}
              </option>
            ))}
          </select>
        </div>
        <div className="min-w-56 flex-1">
          <label className="label" htmlFor={`notes-${item.id}`}>
            Private notes
          </label>
          <div className="flex gap-2">
            <input
              id={`notes-${item.id}`}
              value={notes}
              onChange={(e) => {
                setNotes(e.target.value);
                setSaved(false);
              }}
              className="input"
              placeholder="Only you see these…"
              maxLength={5000}
            />
            <button
              type="button"
              onClick={() => void saveNotes()}
              disabled={busy !== null || !notesDirty}
              className="btn-ghost shrink-0 px-3.5 py-2"
            >
              {busy === "notes" ? "Saving…" : saved ? "Saved" : "Save"}
            </button>
          </div>
        </div>
        <button type="button" onClick={() => void deleteItem()} disabled={busy !== null}
          className="btn-ghost inline-flex items-center gap-1.5 px-3.5 py-2 text-danger disabled:opacity-50">
          <Trash2 size={15} aria-hidden /> {busy === "delete" ? "Deleting…" : "Delete"}
        </button>
      </div>
    </li>
  );
}

export default function InboxPage() {
  const [page, setPage] = useState(0);
  const [filter, setFilter] = useState("");
  const [sourceFilter, setSourceFilter] = useState("");
  const [result, setResult] = useState<Page<InboxItem> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async (nextPage: number, status: string, source: string) => {
    setLoading(true);
    setError(null);
    try {
      setResult(
        await inboxApi.list(nextPage, PAGE_SIZE, status || undefined, source || undefined),
      );
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not load your inbox.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load(page, filter, sourceFilter);
  }, [load, page, filter, sourceFilter]);

  const items = result?.content ?? [];
  const totalPages = result?.totalPages ?? 0;

  function handleUpdated(updated: InboxItem) {
    setResult((prev) =>
      prev
        ? {
            ...prev,
            content: prev.content.map((item) =>
              item.id === updated.id ? updated : item,
            ),
          }
        : prev,
    );
  }

  return (
    <div className="space-y-10">
      <PageHeading
        eyebrow="Admin Panel"
        title="Contact & CRM"
        description="Portfolio contacts and business enquiries land here, labelled by source. Triage them, keep private notes, and reply from your own email."
        action={
          <div className="flex flex-wrap gap-4">
            <div>
              <label className="label" htmlFor="inbox-source-filter">
                Filter by source
              </label>
              <select
                id="inbox-source-filter"
                value={sourceFilter}
                onChange={(e) => {
                  setSourceFilter(e.target.value);
                  setPage(0);
                }}
                className="input w-auto min-w-40"
              >
                <option value="">All sources</option>
                <option value="BUSINESS">Business enquiry</option>
                <option value="PORTFOLIO">Portfolio contact</option>
              </select>
            </div>
            <div>
            <label className="label" htmlFor="inbox-filter">
              Filter by status
            </label>
            <select
              id="inbox-filter"
              value={filter}
              onChange={(e) => {
                setFilter(e.target.value);
                setPage(0);
              }}
              className="input w-auto min-w-40"
            >
              <option value="">All statuses</option>
              {INBOX_STATUSES.map((status) => (
                <option key={status} value={status}>
                  {statusLabel(status)}
                </option>
              ))}
            </select>
            </div>
          </div>
        }
      />

      {error ? (
        <div className="space-y-4">
          <Alert kind="error">{error}</Alert>
          <button type="button" onClick={() => void load(page, filter, sourceFilter)} className="btn-ghost">
            Try again
          </button>
        </div>
      ) : loading && !result ? (
        <Spinner label="Loading your inbox…" />
      ) : items.length === 0 ? (
        <div className="rounded-xl border border-dashed border-line px-6 py-14 text-center">
          <InboxIcon size={28} aria-hidden className="mx-auto text-faint" />
          <h2 className="mt-4 font-serif text-2xl tracking-tight">
            {filter || sourceFilter ? "Nothing matching these filters" : "No messages yet"}
          </h2>
          <p className="mx-auto mt-2 max-w-sm text-sm leading-relaxed text-muted">
            {filter || sourceFilter
              ? "No inquiries match these filters. Try another status or source, or view them all."
              : "When a visitor writes to you from your published Showcase, their message will appear here. Publish your page to start receiving inquiries."}
          </p>
        </div>
      ) : (
        <>
          <p className="font-mono text-[11px] uppercase tracking-wider text-faint" role="status">
            {result?.totalElements ?? items.length}{" "}
            {(result?.totalElements ?? items.length) === 1 ? "inquiry" : "inquiries"}
            {filter ? ` · ${statusLabel(filter)}` : ""}
            {sourceFilter ? ` · ${sourceFilter === "BUSINESS" ? "Business enquiry" : "Portfolio contact"}` : ""}
            {loading ? " · refreshing…" : ""}
          </p>
          <ul className="space-y-5">
            {items.map((item) => (
              <InboxCard key={item.id} item={item} onUpdated={handleUpdated} onDeleted={(id) => setResult((r) => r ? { ...r, content: r.content.filter((x) => x.id !== id), totalElements: Math.max(0, r.totalElements - 1) } : r)} />
            ))}
          </ul>
          {totalPages > 1 && (
            <nav aria-label="Inbox pages" className="flex items-center justify-between">
              <button
                type="button"
                disabled={page <= 0 || loading}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="btn-ghost px-3.5 py-2"
              >
                <ChevronLeft size={15} aria-hidden /> Newer
              </button>
              <p className="font-mono text-[11px] uppercase tracking-wider text-faint">
                Page {page + 1} of {totalPages}
              </p>
              <button
                type="button"
                disabled={page >= totalPages - 1 || loading}
                onClick={() => setPage((p) => p + 1)}
                className="btn-ghost px-3.5 py-2"
              >
                Older <ChevronRight size={15} aria-hidden />
              </button>
            </nav>
          )}
        </>
      )}
    </div>
  );
}
