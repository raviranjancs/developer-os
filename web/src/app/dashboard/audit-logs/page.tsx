"use client";

import { useCallback, useEffect, useState } from "react";
import { RefreshCw } from "lucide-react";
import { auditLogsApi, type AuditLogEntry } from "@/lib/api";
import { Alert, PageHeading, Spinner } from "@/components/ui";

/**
 * Phase 13 — legacy Audit Logs: the owner's recent account activity
 * from GET /api/v1/me/audit-logs, newest first as returned.
 */
function formatWhen(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: "medium",
    timeStyle: "short",
  }).format(date);
}

export default function AuditLogsPage() {
  const [entries, setEntries] = useState<AuditLogEntry[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(async () => {
    setRefreshing(true);
    try {
      const data = await auditLogsApi.list();
      setEntries(Array.isArray(data) ? data : []);
      setError(null);
    } catch (e) {
      setEntries([]);
      setError(e instanceof Error ? e.message : "Could not load audit logs.");
    } finally {
      setRefreshing(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <div className="space-y-8">
      <PageHeading
        eyebrow="Admin Panel"
        title="Audit Logs"
        description="Recent activity on your account — who did what, and when."
        action={
          <button
            type="button"
            onClick={() => void load()}
            disabled={refreshing}
            className="btn-ghost px-3.5 py-2"
          >
            <RefreshCw size={15} aria-hidden className={refreshing ? "animate-spin" : ""} />
            Refresh
          </button>
        }
      />

      {error && <Alert kind="error">{error}</Alert>}
      {entries === null ? (
        <Spinner label="Loading audit logs…" />
      ) : entries.length === 0 ? (
        <div className="card p-6 text-sm text-muted">
          No audit entries yet. Actions on your account will appear here.
        </div>
      ) : (
        <div className="card overflow-x-auto">
          <table className="w-full min-w-[640px] text-left text-sm">
            <thead>
              <tr className="border-b border-line font-mono text-[11px] uppercase tracking-wider text-faint">
                <th scope="col" className="px-5 py-3.5 font-medium">When</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Principal</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Action</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Entity</th>
              </tr>
            </thead>
            <tbody>
              {entries.map((entry) => (
                <tr key={String(entry.id)} className="border-b border-line last:border-0">
                  <td className="whitespace-nowrap px-5 py-3.5 text-muted">
                    {formatWhen(entry.createdAt)}
                  </td>
                  <td className="px-5 py-3.5 font-mono text-[13px]">
                    {entry.principal ?? "—"}
                  </td>
                  <td className="px-5 py-3.5">
                    <span className="badge">{entry.action}</span>
                  </td>
                  <td className="px-5 py-3.5 text-muted">
                    {entry.entityName
                      ? `${entry.entityName}${entry.entityId != null ? ` #${entry.entityId}` : ""}`
                      : "—"}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
