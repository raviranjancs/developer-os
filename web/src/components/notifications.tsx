"use client";

import { useCallback, useEffect, useState } from "react";
import { createPortal } from "react-dom";
import Link from "next/link";
import { Bell, CheckCheck, Trash2, X } from "lucide-react";
import { notificationsApi, type NotificationItem } from "@/lib/api";
import { Alert, Spinner } from "@/components/ui";

/**
 * Phase 13 — legacy admin-panel notification bell + drawer
 * (toggleNotificationDrawer in admin_cms.html): unread badge in the
 * dashboard header, right slide-over listing notifications with
 * mark-read / mark-all-read / delete and actionUrl links. All state
 * comes from /api/v1/me/notifications; errors show the server message.
 */

function formatWhen(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: "medium",
    timeStyle: "short",
  }).format(date);
}

function levelClass(level?: string | null): string {
  switch ((level ?? "").toUpperCase()) {
    case "ERROR":
    case "CRITICAL":
      return "border-rose-500/30 bg-rose-500/10 text-rose-400";
    case "WARNING":
    case "WARN":
      return "border-amber-500/30 bg-amber-500/10 text-amber-400";
    case "SUCCESS":
      return "border-emerald-500/30 bg-emerald-500/10 text-emerald-400";
    default:
      return "border-indigo-500/30 bg-indigo-500/10 text-indigo-400";
  }
}

export function NotificationBell({ rail = false }: { rail?: boolean } = {}) {
  const [open, setOpen] = useState(false);
  const [unread, setUnread] = useState(0);
  const [items, setItems] = useState<NotificationItem[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [busyAll, setBusyAll] = useState(false);

  const refreshCount = useCallback(async () => {
    try {
      const { unreadCount } = await notificationsApi.unreadCount();
      setUnread(Number.isFinite(unreadCount) ? unreadCount : 0);
    } catch {
      // Badge only — the drawer itself surfaces the server error on open.
    }
  }, []);

  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") setOpen(false);
    };
    document.addEventListener("keydown", onKey);
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      document.removeEventListener("keydown", onKey);
      document.body.style.overflow = prevOverflow;
    };
  }, [open]);

  useEffect(() => {
    void refreshCount();
    const timer = window.setInterval(() => void refreshCount(), 60_000);
    return () => window.clearInterval(timer);
  }, [refreshCount]);

  const load = useCallback(async () => {
    setError(null);
    try {
      const data = await notificationsApi.list();
      setItems(Array.isArray(data) ? data : []);
      void refreshCount();
    } catch (e) {
      setItems([]);
      setError(e instanceof Error ? e.message : "Could not load notifications.");
    }
  }, [refreshCount]);

  function toggle() {
    const next = !open;
    setOpen(next);
    if (next) {
      setItems(null);
      void load();
    }
  }

  async function markRead(item: NotificationItem) {
    if (item.read) return;
    setBusyId(String(item.id));
    setError(null);
    try {
      await notificationsApi.markRead(item.id);
      setItems((prev) =>
        (prev ?? []).map((n) => (n.id === item.id ? { ...n, read: true } : n)),
      );
      void refreshCount();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not mark as read.");
    } finally {
      setBusyId(null);
    }
  }

  async function markAllRead() {
    setBusyAll(true);
    setError(null);
    try {
      await notificationsApi.markAllRead();
      setItems((prev) => (prev ?? []).map((n) => ({ ...n, read: true })));
      setUnread(0);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not mark all as read.");
    } finally {
      setBusyAll(false);
    }
  }

  async function remove(item: NotificationItem) {
    setBusyId(String(item.id));
    setError(null);
    try {
      await notificationsApi.remove(item.id);
      setItems((prev) => (prev ?? []).filter((n) => n.id !== item.id));
      void refreshCount();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not delete the notification.");
    } finally {
      setBusyId(null);
    }
  }

  return (
    <>
      <button
        type="button"
        onClick={toggle}
        aria-label={unread > 0 ? `Notifications, ${unread} unread` : "Notifications"}
        aria-expanded={open}
        title="Notifications"
        className={
          rail
            ? "relative flex h-10 w-10 items-center justify-center rounded-xl text-slate-400 transition-colors hover:bg-[#161924] hover:text-slate-100"
            : "relative rounded-lg border border-[#232938] bg-[#161924] p-2 text-slate-300 transition-colors hover:border-indigo-500/40 hover:text-slate-100"
        }
      >
        <Bell size={rail ? 20 : 16} aria-hidden />
        {unread > 0 && (
          <span className="absolute -right-1.5 -top-1.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-rose-500 px-1 text-[10px] font-bold text-white">
            {unread > 99 ? "99+" : unread}
          </span>
        )}
      </button>

      {open &&
        createPortal(
          <>
            <button
              type="button"
              aria-label="Close notifications"
              onClick={() => setOpen(false)}
              className="fixed inset-0 z-[70] cursor-default bg-black/60 backdrop-blur-sm"
            />
            <aside
              role="dialog"
              aria-modal="true"
              aria-label="Notifications"
              className="fixed inset-y-0 right-0 z-[80] flex w-full max-w-sm flex-col border-l border-[#232938] bg-[#0f0f1a] text-slate-100 shadow-2xl"
            >
              <div className="flex min-h-16 shrink-0 items-center justify-between gap-3 border-b border-[#232938] bg-[#0f0f1a] px-5 py-3">
              <div>
                <h2 className="text-sm font-semibold text-slate-100">Notifications</h2>
                <p className="text-xs text-slate-500">
                  {unread > 0 ? `${unread} unread` : "All caught up"}
                </p>
              </div>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => void markAllRead()}
                  disabled={busyAll || unread === 0}
                  className="flex items-center gap-1 rounded-lg border border-[#232938] bg-[#1f2430] px-2 py-1 text-xs text-slate-300 transition-colors hover:border-indigo-500/40 hover:text-slate-100 disabled:opacity-50"
                >
                  <CheckCheck size={13} aria-hidden />
                  {busyAll ? "Marking…" : "Mark all read"}
                </button>
                <button
                  type="button"
                  onClick={() => setOpen(false)}
                  aria-label="Close notifications"
                  className="rounded-lg bg-[#1f2430] p-1.5 text-slate-400 hover:text-slate-100"
                >
                  <X size={16} aria-hidden />
                </button>
              </div>
            </div>

            <div className="flex-1 overflow-y-auto p-3">
              {error && (
                <div className="mb-3">
                  <Alert kind="error">{error}</Alert>
                </div>
              )}
              {items === null ? (
                <Spinner label="Loading notifications…" />
              ) : items.length === 0 ? (
                <p className="px-2 py-8 text-center text-sm text-slate-500">
                  No notifications yet.
                </p>
              ) : (
                <ul className="space-y-2">
                  {items.map((item) => {
                    const actionUrl = item.actionUrl?.trim();
                    const internal = actionUrl?.startsWith("/");
                    return (
                      <li
                        key={String(item.id)}
                        className={`rounded-lg border p-3 ${
                          item.read
                            ? "border-[#232938] bg-[#12121f]"
                            : "border-indigo-500/30 bg-indigo-500/5"
                        }`}
                      >
                        <div className="flex items-start justify-between gap-2">
                          <p className="flex items-center gap-2 text-sm font-medium text-slate-100">
                            {!item.read && (
                              <span
                                aria-hidden
                                className="h-2 w-2 shrink-0 rounded-full bg-indigo-400"
                              />
                            )}
                            {item.title}
                          </p>
                          <button
                            type="button"
                            onClick={() => void remove(item)}
                            disabled={busyId === String(item.id)}
                            aria-label={`Delete notification: ${item.title}`}
                            className="shrink-0 rounded p-1 text-slate-500 transition-colors hover:text-rose-400 disabled:opacity-50"
                          >
                            <Trash2 size={14} aria-hidden />
                          </button>
                        </div>
                        {item.message && (
                          <p className="mt-1 whitespace-pre-line text-sm leading-relaxed text-slate-400">
                            {item.message}
                          </p>
                        )}
                        <div className="mt-2 flex flex-wrap items-center gap-1.5 text-[10px]">
                          {item.level && (
                            <span
                              className={`rounded border px-1.5 py-0.5 font-medium uppercase tracking-wider ${levelClass(item.level)}`}
                            >
                              {item.level}
                            </span>
                          )}
                          {item.priority && (
                            <span className="rounded border border-[#232938] bg-[#1f2430] px-1.5 py-0.5 font-medium uppercase tracking-wider text-slate-400">
                              {item.priority}
                            </span>
                          )}
                          {item.type && (
                            <span className="rounded border border-[#232938] bg-[#1f2430] px-1.5 py-0.5 font-medium uppercase tracking-wider text-slate-400">
                              {item.type}
                            </span>
                          )}
                          <span className="ml-auto text-slate-500">
                            {formatWhen(item.createdAt)}
                          </span>
                        </div>
                        <div className="mt-2.5 flex flex-wrap items-center gap-3 text-xs">
                          {actionUrl &&
                            (internal ? (
                              <Link
                                href={actionUrl}
                                onClick={() => {
                                  void markRead(item);
                                  setOpen(false);
                                }}
                                className="font-medium text-indigo-400 hover:text-indigo-300"
                              >
                                Open →
                              </Link>
                            ) : /^https?:\/\//i.test(actionUrl) ? (
                              <a
                                href={actionUrl}
                                target="_blank"
                                rel="noopener noreferrer"
                                onClick={() => void markRead(item)}
                                className="font-medium text-indigo-400 hover:text-indigo-300"
                              >
                                Open ↗
                              </a>
                            ) : null)}
                          {!item.read && (
                            <button
                              type="button"
                              onClick={() => void markRead(item)}
                              disabled={busyId === String(item.id)}
                              className="font-medium text-slate-400 transition-colors hover:text-slate-100 disabled:opacity-50"
                            >
                              {busyId === String(item.id) ? "Marking…" : "Mark read"}
                            </button>
                          )}
                        </div>
                      </li>
                    );
                  })}
                </ul>
              )}
              </div>
            </aside>
          </>,
          document.body,
        )}
    </>
  );
}
