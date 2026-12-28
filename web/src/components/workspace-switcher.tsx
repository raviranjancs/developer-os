"use client";

/**
 * VEYRA Phase 2 workspace switcher (basic, honest scope): lets the user
 * pick Personal or one of their organizations and remembers the choice
 * in localStorage. It does NOT switch tenant data — every dashboard
 * page still reads/writes the personal account in this phase; the
 * selection only links to the organization's public page / management
 * screen. Full tenant switching arrives with org-scoped modules.
 */
import { useEffect, useState } from "react";
import Link from "next/link";
import { Building2, ExternalLink } from "lucide-react";
import { organizationsApi, type Organization } from "@/lib/api";

const STORAGE_KEY = "veyra_workspace";
const PERSONAL = "personal";

export function WorkspaceSwitcher({ username }: { username: string }) {
  const [orgs, setOrgs] = useState<Organization[]>([]);
  const [selected, setSelected] = useState<string>(PERSONAL);
  const [loaded, setLoaded] = useState(false);

  useEffect(() => {
    let cancelled = false;
    let stored: string | null = null;
    try {
      stored = window.localStorage.getItem(STORAGE_KEY);
    } catch {
      /* storage unavailable */
    }
    organizationsApi
      .list()
      .then((list) => {
        if (cancelled) return;
        const safe = Array.isArray(list) ? list : [];
        setOrgs(safe);
        // A stored org the user no longer belongs to falls back to Personal.
        if (stored && safe.some((o) => o.id === stored)) setSelected(stored);
        else if (stored && stored !== PERSONAL) {
          try {
            window.localStorage.setItem(STORAGE_KEY, PERSONAL);
          } catch {
            /* ignore */
          }
        }
      })
      .catch(() => undefined)
      .finally(() => {
        if (!cancelled) setLoaded(true);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  function choose(value: string) {
    setSelected(value);
    try {
      window.localStorage.setItem(STORAGE_KEY, value);
    } catch {
      /* ignore */
    }
  }

  const org = orgs.find((o) => o.id === selected) ?? null;

  return (
    <div className="border-b border-line px-5 py-3">
      <label
        htmlFor="workspace-switcher"
        className="mb-1.5 block text-[11px] font-semibold uppercase tracking-[0.14em] text-faint"
      >
        Workspace
      </label>
      <div className="flex items-center gap-2">
        <Building2 size={16} aria-hidden className="shrink-0 text-[#007A74]" />
        <select
          id="workspace-switcher"
          value={selected}
          onChange={(e) => choose(e.target.value)}
          className="min-w-0 flex-1 rounded-lg border border-line bg-raised px-2 py-1.5 text-[13px] font-medium text-ink"
        >
          <option value={PERSONAL}>Personal (@{username})</option>
          {orgs.map((o) => (
            <option key={o.id} value={o.id}>
              {o.name} ({o.myRole.toLowerCase()})
            </option>
          ))}
        </select>
      </div>
      <div className="mt-1.5 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs">
        {org ? (
          <>
            {org.visibility === "PUBLIC" ? (
              <Link
                href={`/org/${org.slug}`}
                className="inline-flex items-center gap-1 font-medium text-[#007A74] hover:underline"
              >
                Open org page <ExternalLink size={12} aria-hidden />
              </Link>
            ) : (
              <span className="text-faint">Private — no public page</span>
            )}
            <Link href="/dashboard/organizations" className="font-medium text-muted hover:text-ink">
              Manage
            </Link>
          </>
        ) : (
          <Link href="/dashboard/organizations" className="font-medium text-muted hover:text-ink">
            {loaded && orgs.length === 0 ? "Create an organization" : "Organizations"}
          </Link>
        )}
      </div>
      <p className="mt-1 text-[11px] leading-relaxed text-faint">
        Selection is remembered on this device only — dashboard data stays
        personal in this phase.
      </p>
    </div>
  );
}
