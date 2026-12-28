"use client";

import { useEffect, useState, type FormEvent } from "react";
import { siteSettingsApi, type SiteSetting } from "@/lib/api";
import { Alert, Field, PageHeading, Spinner } from "@/components/ui";
import { NotificationPreferencesPanel } from "@/components/notification-preferences";

/**
 * Phase 13 — legacy Site Settings: the owner's site key-value
 * settings (theme, site title, site description, plus any other
 * rows the backend returns) via GET/PUT /api/v1/me/site-settings.
 * Account identity (username, email verification, password) moved
 * to the separate Account tab.
 */

const KNOWN: { key: string; label: string; hint: string; group: string }[] = [
  { key: "theme", label: "Theme", hint: "Public page theme, e.g. dark or light.", group: "appearance" },
  { key: "accent", label: "Accent color", hint: "Accent color for your public page, e.g. #38bdf8.", group: "appearance" },
  { key: "siteTitle", label: "Site title", hint: "Browser / search title for your public page.", group: "seo" },
  { key: "siteDescription", label: "Site description", hint: "Short description of your site.", group: "seo" },
];

function labelFor(key: string): string {
  return (
    KNOWN.find((k) => k.key === key)?.label ??
    key.replace(/([a-z])([A-Z])/g, "$1 $2").replace(/^./, (c) => c.toUpperCase())
  );
}

export default function SettingsPage() {
  const [settings, setSettings] = useState<SiteSetting[] | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    siteSettingsApi
      .list()
      .then((data) => {
        const rows = (Array.isArray(data) ? [...data] : []).filter(
          // Resume header overrides live in the Resume tab.
          (r) => !r.settingKey.startsWith("resume"),
        );
        // Always offer the legacy theme/title/description rows, even
        // before the backend has stored values for them.
        for (const known of KNOWN) {
          if (!rows.some((r) => r.settingKey === known.key)) {
            rows.push({ settingKey: known.key, settingValue: "", settingGroup: known.group });
          }
        }
        setSettings(rows);
      })
      .catch((e: unknown) =>
        setLoadError(e instanceof Error ? e.message : "Could not load site settings."),
      );
  }, []);

  async function onSave(e: FormEvent) {
    e.preventDefault();
    if (!settings) return;
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const saved = await siteSettingsApi.save(
        settings.map((s) => ({
          settingKey: s.settingKey,
          settingValue: s.settingValue ?? "",
          settingGroup: s.settingGroup ?? null,
        })),
      );
      if (Array.isArray(saved) && saved.length > 0) setSettings(saved);
      setNotice("Site settings saved.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not save site settings.");
    } finally {
      setSaving(false);
    }
  }

  const groups = new Map<string, SiteSetting[]>();
  for (const setting of settings ?? []) {
    const group = setting.settingGroup?.trim() || "general";
    groups.set(group, [...(groups.get(group) ?? []), setting]);
  }

  return (
    <div className="space-y-10">
      <PageHeading
        eyebrow="Admin Panel"
        title="Site Settings"
        description="Your saved site preferences and notification preferences. Username, email verification, and password live in the Account tab."
      />

      {loadError ? (
        <Alert kind="error">{loadError}</Alert>
      ) : !settings ? (
        <Spinner label="Loading site settings…" />
      ) : (
        <form onSubmit={onSave} className="space-y-8">
          {error && <Alert kind="error">{error}</Alert>}
          {notice && <Alert kind="success">{notice}</Alert>}
          {[...groups.entries()].map(([group, rows]) => (
            <section key={group} aria-label={`${group} settings`} className="card space-y-4 p-5 sm:p-6">
              <h2 className="font-mono text-[11px] font-medium uppercase tracking-[0.18em] text-faint">
                {group}
              </h2>
              {rows.map((row) => {
                const known = KNOWN.find((k) => k.key === row.settingKey);
                const id = `setting-${row.settingKey}`;
                const multiline = row.settingKey.toLowerCase().includes("description");
                return (
                  <Field key={row.settingKey} label={labelFor(row.settingKey)} htmlFor={id} hint={known?.hint}>
                    {multiline ? (
                      <textarea
                        id={id}
                        rows={3}
                        value={row.settingValue ?? ""}
                        onChange={(e) =>
                          setSettings((prev) =>
                            (prev ?? []).map((s) =>
                              s.settingKey === row.settingKey
                                ? { ...s, settingValue: e.target.value }
                                : s,
                            ),
                          )
                        }
                        className="input resize-y"
                      />
                    ) : (
                      <input
                        id={id}
                        value={row.settingValue ?? ""}
                        onChange={(e) =>
                          setSettings((prev) =>
                            (prev ?? []).map((s) =>
                              s.settingKey === row.settingKey
                                ? { ...s, settingValue: e.target.value }
                                : s,
                            ),
                          )
                        }
                        className="input"
                        autoComplete="off"
                      />
                    )}
                    <p className="mt-1 font-mono text-[11px] text-faint">{row.settingKey}</p>
                  </Field>
                );
              })}
            </section>
          ))}
          <button type="submit" className="btn-primary" disabled={saving}>
            {saving ? "Saving…" : "Save site settings"}
          </button>
        </form>
      )}
      <NotificationPreferencesPanel />
    </div>
  );
}
