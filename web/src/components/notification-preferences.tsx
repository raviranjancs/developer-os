"use client";

/**
 * VEYRA Phase 5 — notification preferences
 * (GET/PUT /api/v1/me/notification-preferences).
 *
 * The payload round-trips opaquely: every boolean leaf the backend
 * returns becomes a switch, unknown fields are preserved untouched,
 * and Save PUTs the whole record. If nothing is stored yet the API
 * layer supplies defaults, which only persist once the user saves.
 */
import { useCallback, useEffect, useMemo, useState } from "react";
import { BellRing, Loader2 } from "lucide-react";
import {
  collectPreferenceToggles,
  notificationPreferencesApi,
  setPreferenceValue,
  type NotificationPreferences,
  type PreferenceToggle,
} from "@/lib/api";
import { Alert, Spinner } from "@/components/ui";

function Toggle({
  toggle,
  disabled,
  onChange,
}: {
  toggle: PreferenceToggle;
  disabled: boolean;
  onChange: (value: boolean) => void;
}) {
  const id = `notif-pref-${toggle.path.join("-")}`;
  return (
    <div className="flex items-start justify-between gap-4 py-3">
      <div className="min-w-0">
        <label htmlFor={id} className="block text-sm font-medium text-ink">
          {toggle.label}
        </label>
        {toggle.description && (
          <p className="mt-0.5 text-sm leading-relaxed text-muted">
            {toggle.description}
          </p>
        )}
      </div>
      <button
        type="button"
        id={id}
        role="switch"
        aria-checked={toggle.value}
        aria-label={toggle.label}
        disabled={disabled}
        onClick={() => onChange(!toggle.value)}
        className={`relative h-6 w-11 shrink-0 rounded-full transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent disabled:opacity-50 ${
          toggle.value ? "bg-accent" : "bg-raised"
        }`}
      >
        <span
          aria-hidden
          className={`absolute top-0.5 h-5 w-5 rounded-full bg-white shadow transition-all ${
            toggle.value ? "left-[22px]" : "left-0.5"
          }`}
        />
      </button>
    </div>
  );
}

export function NotificationPreferencesPanel() {
  const [prefs, setPrefs] = useState<NotificationPreferences | null>(null);
  const [savedPrefs, setSavedPrefs] = useState<NotificationPreferences | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoadError(null);
    try {
      const data = await notificationPreferencesApi.get();
      setPrefs(data);
      setSavedPrefs(data);
    } catch (e) {
      setLoadError(
        e instanceof Error ? e.message : "Could not load notification preferences.",
      );
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const toggles = useMemo(
    () => (prefs ? collectPreferenceToggles(prefs) : []),
    [prefs],
  );
  const dirty =
    prefs !== null &&
    savedPrefs !== null &&
    JSON.stringify(prefs) !== JSON.stringify(savedPrefs);

  const groups = useMemo(() => {
    const map = new Map<string, PreferenceToggle[]>();
    for (const toggle of toggles) {
      const group = toggle.group ?? "";
      map.set(group, [...(map.get(group) ?? []), toggle]);
    }
    return [...map.entries()];
  }, [toggles]);

  async function onSave() {
    if (!prefs) return;
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const saved = await notificationPreferencesApi.put(prefs);
      setPrefs(saved);
      setSavedPrefs(saved);
      setNotice("Notification preferences saved.");
    } catch (e) {
      setError(
        e instanceof Error ? e.message : "Could not save notification preferences.",
      );
    } finally {
      setSaving(false);
    }
  }

  return (
    <section
      id="notifications"
      aria-label="Notification preferences"
      className="card scroll-mt-24 p-5 sm:p-6"
    >
      <h2 className="flex items-center gap-2 text-base font-semibold text-ink">
        <BellRing size={17} aria-hidden className="text-accent" />
        Notification preferences
      </h2>
      <p className="mt-1 text-sm leading-relaxed text-muted">
        Choose which notifications you receive and where they are sent.
      </p>

      <div className="mt-4">
        {loadError ? (
          <div className="space-y-3">
            <Alert kind="error">{loadError}</Alert>
            <button
              type="button"
              onClick={() => void load()}
              className="btn-ghost px-4 py-2 text-sm"
            >
              Retry
            </button>
          </div>
        ) : !prefs ? (
          <Spinner label="Loading notification preferences…" />
        ) : (
          <>
            {error && (
              <div className="mb-3">
                <Alert kind="error">{error}</Alert>
              </div>
            )}
            {notice && (
              <div className="mb-3">
                <Alert kind="success">{notice}</Alert>
              </div>
            )}
            {prefs.emailDeliveryConfigured === false && (
              <div className="mb-3 rounded-xl border border-amber-500/30 bg-amber-500/10 px-4 py-3 text-sm text-amber-600 dark:text-amber-300">
                Email delivery is not configured yet — email notifications
                are saved as preferences but will only be sent once a mail
                provider is set up. In-app notifications work now.
              </div>
            )}
            {toggles.length === 0 ? (
              <p className="text-sm text-muted">
                No notification options are available for your account yet.
              </p>
            ) : (
              groups.map(([group, rows]) => (
                <div key={group || "general"}>
                  {group && (
                    <h3 className="mt-4 font-mono text-[11px] font-medium uppercase tracking-[0.18em] text-faint first:mt-0">
                      {group}
                    </h3>
                  )}
                  <div className="divide-y divide-line">
                    {rows.map((toggle) => (
                      <Toggle
                        key={toggle.path.join(".")}
                        toggle={toggle}
                        disabled={saving}
                        onChange={(value) => {
                          setNotice(null);
                          setPrefs((prev) =>
                            prev ? setPreferenceValue(prev, toggle.path, value) : prev,
                          );
                        }}
                      />
                    ))}
                  </div>
                </div>
              ))
            )}
            <div className="mt-5 flex flex-wrap items-center gap-3">
              <button
                type="button"
                onClick={() => void onSave()}
                disabled={saving || !dirty}
                className="btn-primary flex items-center gap-2 px-4 py-2 text-sm disabled:cursor-not-allowed disabled:opacity-50"
              >
                {saving && <Loader2 size={15} className="animate-spin" aria-hidden />}
                {saving ? "Saving…" : "Save preferences"}
              </button>
              {dirty && !saving && (
                <>
                  <span className="text-sm text-muted">Unsaved changes</span>
                  <button
                    type="button"
                    onClick={() => {
                      setPrefs(savedPrefs);
                      setError(null);
                    }}
                    className="text-sm font-medium text-muted hover:text-ink"
                  >
                    Discard
                  </button>
                </>
              )}
            </div>
          </>
        )}
      </div>
    </section>
  );
}
