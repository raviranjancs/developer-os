"use client";
import { useCallback, useEffect, useState } from "react";
import { socialSafetyApi, type SocialReport } from "@/lib/social";

/** Super-admin social moderation queue (Phase D). The server decides
 *  access; a 403 renders an honest no-access note. Actions: dismiss,
 *  remove content (soft-delete), suspend the reported user. */
export function ModerationQueue() {
  const [reports, setReports] = useState<SocialReport[]>([]);
  const [state, setState] = useState<"loading" | "ready" | "forbidden" | "error">("loading");
  const [err, setErr] = useState("");
  const [busyId, setBusyId] = useState<string | number | null>(null);

  const load = useCallback(async () => {
    setState("loading"); setErr("");
    try {
      setReports(await socialSafetyApi.adminReports("OPEN"));
      setState("ready");
    } catch (e) {
      const status = (e as { status?: number })?.status;
      if (status === 403 || status === 401) setState("forbidden");
      else { setState("error"); setErr(e instanceof Error ? e.message : "Could not load reports"); }
    }
  }, []);
  useEffect(() => { void load(); }, [load]);

  async function act(r: SocialReport, action: "DISMISS" | "REMOVE_CONTENT" | "SUSPEND_USER") {
    const label = action === "DISMISS" ? "Dismiss this report?"
      : action === "REMOVE_CONTENT" ? "Remove the reported content?"
      : `Suspend @${r.reportedUsername ?? "this user"}? They will not be able to post or interact.`;
    if (!confirm(label)) return;
    setBusyId(r.id); setErr("");
    try {
      await socialSafetyApi.adminAction(r.id, action);
      setReports((x) => x.filter((y) => y.id !== r.id));
    } catch (e) {
      setErr(e instanceof Error ? e.message : "Action failed");
    } finally { setBusyId(null); }
  }

  return (
    <section className="card mt-8 p-5" aria-label="Social moderation queue">
      <h2 className="font-serif text-2xl tracking-tight">Social moderation</h2>
      <p className="mt-1 text-sm text-muted">Open reports from users. Removing content soft-deletes it; suspending stops the account posting or interacting.</p>
      {err && <p className="mt-3 text-sm text-danger">{err}</p>}
      {state === "loading" ? <p className="mt-4 text-sm text-muted">Loading reports…</p>
        : state === "forbidden" ? <p className="mt-4 text-sm text-muted">The server refused moderation access for this account.</p>
        : state === "error" ? <button className="btn-ghost mt-4" onClick={() => void load()}>Try again</button>
        : reports.length === 0 ? <p className="mt-4 text-sm text-muted">No open reports. Queue is clear.</p>
        : <ul className="mt-4 space-y-4">{reports.map((r) => (
          <li key={r.id} className="rounded-xl border border-line p-4">
            <p className="flex flex-wrap items-center gap-2 text-sm">
              <span className="badge">{r.targetType}</span><span className="badge">{r.reason}</span>
              <span className="text-muted">reported by @{r.reporterUsername ?? "unknown"}</span>
              {r.reportedUsername && <span className="text-muted">· about @{r.reportedUsername}</span>}
              <time className="text-xs text-faint">{new Date(r.createdAt).toLocaleString()}</time>
            </p>
            {r.preview && <p className="mt-2 whitespace-pre-wrap break-words rounded-lg bg-bg p-3 text-sm text-ink">{r.preview}</p>}
            {r.details && <p className="mt-2 text-sm text-muted">{r.details}</p>}
            <div className="mt-3 flex flex-wrap gap-2">
              <button disabled={busyId === r.id} className="btn-ghost !min-h-9" onClick={() => void act(r, "DISMISS")}>Dismiss</button>
              {r.targetType !== "USER" && <button disabled={busyId === r.id} className="btn-ghost !min-h-9 !text-danger" onClick={() => void act(r, "REMOVE_CONTENT")}>Remove content</button>}
              <button disabled={busyId === r.id} className="btn-ghost !min-h-9 !text-danger" onClick={() => void act(r, "SUSPEND_USER")}>Suspend user</button>
            </div>
          </li>))}</ul>}
    </section>
  );
}
