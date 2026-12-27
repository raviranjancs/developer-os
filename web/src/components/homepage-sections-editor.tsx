"use client";

import { useCallback, useEffect, useState } from "react";
import { ArrowDown, ArrowUp, Eye, EyeOff } from "lucide-react";
import { homepageSectionsApi, type HomepageSection } from "@/lib/api";
import { Alert, Spinner } from "@/components/ui";

/**
 * Phase 13 — legacy Homepage Builder section editor: reorder public
 * page sections (up/down), toggle visibility, edit title/subtitle,
 * and save the full ordered list via PUT /me/homepage-sections.
 * Changes go public on the next publish (snapshot).
 */
export function HomepageSectionsEditor() {
  const [sections, setSections] = useState<HomepageSection[] | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [dirty, setDirty] = useState(false);

  const load = useCallback(async () => {
    try {
      const data = await homepageSectionsApi.list();
      const rows = (Array.isArray(data) ? [...data] : []).sort(
        (a, b) => a.displayOrder - b.displayOrder,
      );
      setSections(rows);
      setLoadError(null);
      setDirty(false);
    } catch (e) {
      setSections([]);
      setLoadError(
        e instanceof Error ? e.message : "Could not load homepage sections.",
      );
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  function update(next: HomepageSection[]) {
    setSections(next.map((s, i) => ({ ...s, displayOrder: i + 1 })));
    setDirty(true);
    setNotice(null);
  }

  function move(index: number, delta: -1 | 1) {
    if (!sections) return;
    const target = index + delta;
    if (target < 0 || target >= sections.length) return;
    const next = [...sections];
    [next[index], next[target]] = [next[target], next[index]];
    update(next);
  }

  async function onSave() {
    if (!sections) return;
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const saved = await homepageSectionsApi.save(
        sections.map((s, i) => ({
          sectionKey: s.sectionKey,
          title: s.title ?? null,
          subtitle: s.subtitle ?? null,
          displayOrder: i + 1,
          visible: s.visible,
        })),
      );
      if (Array.isArray(saved) && saved.length > 0) {
        setSections([...saved].sort((a, b) => a.displayOrder - b.displayOrder));
      }
      setDirty(false);
      setNotice("Homepage sections saved. Publish below to apply the new order publicly.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not save homepage sections.");
    } finally {
      setSaving(false);
    }
  }

  return (
    <section aria-label="Homepage sections" className="card p-5 sm:p-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="eyebrow">Homepage Builder</p>
          <h2 className="mt-2 font-serif text-2xl tracking-tight">Homepage sections</h2>
          <p className="mt-1 max-w-xl text-sm leading-relaxed text-muted">
            Order and visibility of the sections on your public page. Hidden
            sections stay in your draft data — they just do not render.
          </p>
        </div>
        <button
          type="button"
          onClick={() => void onSave()}
          disabled={saving || !dirty || !sections?.length}
          className="btn-primary px-4 py-2"
        >
          {saving ? "Saving…" : "Save section order"}
        </button>
      </div>

      <div className="mt-5 space-y-3">
        {loadError && <Alert kind="error">{loadError}</Alert>}
        {error && <Alert kind="error">{error}</Alert>}
        {notice && <Alert kind="success">{notice}</Alert>}
        {sections === null ? (
          <Spinner label="Loading homepage sections…" />
        ) : sections.length === 0 ? (
          !loadError && (
            <p className="text-sm text-muted">
              No homepage sections returned yet — your public page uses the
              default legacy order until sections are saved.
            </p>
          )
        ) : (
          <ol className="space-y-2">
            {sections.map((section, index) => (
              <li
                key={section.sectionKey}
                className={`rounded-lg border p-3 ${
                  section.visible ? "border-line bg-surface" : "border-line bg-bg opacity-70"
                }`}
              >
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-mono text-xs text-faint">
                    {String(index + 1).padStart(2, "0")}
                  </span>
                  <span className="badge font-mono">{section.sectionKey}</span>
                  <div className="ml-auto flex items-center gap-1.5">
                    <button
                      type="button"
                      onClick={() => move(index, -1)}
                      disabled={index === 0}
                      aria-label={`Move ${section.sectionKey} up`}
                      className="btn-ghost px-2 py-1.5 disabled:opacity-40"
                    >
                      <ArrowUp size={14} aria-hidden />
                    </button>
                    <button
                      type="button"
                      onClick={() => move(index, 1)}
                      disabled={index === sections.length - 1}
                      aria-label={`Move ${section.sectionKey} down`}
                      className="btn-ghost px-2 py-1.5 disabled:opacity-40"
                    >
                      <ArrowDown size={14} aria-hidden />
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        update(
                          sections.map((s, i) =>
                            i === index ? { ...s, visible: !s.visible } : s,
                          ),
                        )
                      }
                      aria-pressed={section.visible}
                      aria-label={`${section.visible ? "Hide" : "Show"} ${section.sectionKey} section`}
                      className="btn-ghost px-2.5 py-1.5 text-xs"
                    >
                      {section.visible ? (
                        <>
                          <Eye size={14} aria-hidden /> Visible
                        </>
                      ) : (
                        <>
                          <EyeOff size={14} aria-hidden /> Hidden
                        </>
                      )}
                    </button>
                  </div>
                </div>
                <div className="mt-3 grid gap-3 sm:grid-cols-2">
                  <div>
                    <label className="label" htmlFor={`section-title-${section.sectionKey}`}>
                      Title
                    </label>
                    <input
                      id={`section-title-${section.sectionKey}`}
                      value={section.title ?? ""}
                      onChange={(e) =>
                        update(
                          sections.map((s, i) =>
                            i === index ? { ...s, title: e.target.value } : s,
                          ),
                        )
                      }
                      className="input"
                      placeholder={section.sectionKey}
                    />
                  </div>
                  <div>
                    <label className="label" htmlFor={`section-subtitle-${section.sectionKey}`}>
                      Subtitle
                    </label>
                    <input
                      id={`section-subtitle-${section.sectionKey}`}
                      value={section.subtitle ?? ""}
                      onChange={(e) =>
                        update(
                          sections.map((s, i) =>
                            i === index ? { ...s, subtitle: e.target.value } : s,
                          ),
                        )
                      }
                      className="input"
                    />
                  </div>
                </div>
              </li>
            ))}
          </ol>
        )}
        {dirty && (
          <p className="text-xs text-muted" role="status">
            Unsaved changes — save the section order, then publish to apply it publicly.
          </p>
        )}
      </div>
    </section>
  );
}
