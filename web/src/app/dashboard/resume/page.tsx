"use client";

import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from "react";
import Link from "next/link";
import { ArrowDown, ArrowUp, Check, ExternalLink, Printer } from "lucide-react";
import { Alert, Field, PageHeading, Spinner } from "@/components/ui";
import {
  DEFAULT_RESUME_ORDER,
  RESUME_SECTIONS,
  RESUME_TEMPLATES,
  ResumeSheet,
  resumeSectionCounts,
  type ResumeSectionKey,
  type ResumeTemplate,
} from "@/components/resume-sheet";
import {
  meApi,
  portfolioApi,
  resumePreferencesApi,
  siteSettingsApi,
  type PublicPortfolio,
  type ResumePreferences,
} from "@/lib/api";

/**
 * Phase 17 — Resume tab: auto-generated resume from the owner's real
 * data, like legacy raviranjan-os ("Interactive Resume Builder & Live
 * PDF Generator" in admin_cms.html + public Resume modal). Content is
 * pulled live from Profile & Bio, Skills, Internships & Career,
 * Projects, Education and Achievements & Certs via the draft preview
 * payload; nothing is typed twice and nothing is invented.
 *
 * Header overrides (resume name/headline/summary) are the legacy
 * resume-builder fields, stored as owner site settings (manual save).
 * Phase 8A: template + section order/hide persist per portfolio via
 * /me/resume-preferences with debounced autosave, apply to this
 * preview and print/PDF, and are captured into the published snapshot
 * (resumePreferences), so the public /u/{username}/resume honours them
 * after the next (re-)publish from Homepage Builder.
 */

interface Overrides {
  resumeFullName: string;
  resumeHeadline: string;
  resumeSummary: string;
  resumeShowEmail: string;
}

const EMPTY_OVERRIDES: Overrides = {
  resumeFullName: "",
  resumeHeadline: "",
  resumeSummary: "",
  resumeShowEmail: "false",
};

export default function ResumePage() {
  const [data, setData] = useState<PublicPortfolio | null>(null);
  const [published, setPublished] = useState<boolean | null>(null);
  const [accountEmail, setAccountEmail] = useState<string | null>(null);
  const [overrides, setOverrides] = useState<Overrides>(EMPTY_OVERRIDES);
  const [order, setOrder] = useState<ResumeSectionKey[]>(DEFAULT_RESUME_ORDER);
  const [hidden, setHidden] = useState<ReadonlySet<ResumeSectionKey>>(new Set());
  const [template, setTemplate] = useState<ResumeTemplate>("classic");
  const [prefsStatus, setPrefsStatus] = useState<
    "idle" | "saving" | "saved" | "error"
  >("idle");
  const [prefsLoadFailed, setPrefsLoadFailed] = useState(false);
  const saveTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const pendingPrefs = useRef<ResumePreferences | null>(null);
  const saveInFlight = useRef(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    let live = true;
    Promise.allSettled([
      portfolioApi.preview(),
      portfolioApi.status(),
      siteSettingsApi.list(),
      meApi.get(),
      resumePreferencesApi.get(),
    ]).then(([preview, status, settings, me, prefs]) => {
      if (me.status === "fulfilled") setAccountEmail(me.value.email);
      if (!live) return;
      if (preview.status === "fulfilled") {
        setData(preview.value);
      } else {
        setLoadError(
          preview.reason instanceof Error
            ? preview.reason.message
            : "Could not load your data for the resume.",
        );
      }
      if (status.status === "fulfilled") {
        setPublished(status.value.status === "PUBLISHED");
      }
      if (prefs.status === "fulfilled") {
        setTemplate(prefs.value.template);
        setOrder(prefs.value.sectionOrder);
        setHidden(new Set(prefs.value.hiddenSections));
      } else {
        setPrefsLoadFailed(true);
      }
      if (settings.status === "fulfilled") {
        const next = { ...EMPTY_OVERRIDES };
        for (const row of settings.value) {
          if (row.settingKey in next) {
            next[row.settingKey as keyof Overrides] = row.settingValue ?? "";
          }
        }
        setOverrides(next);
      }
    });
    return () => {
      live = false;
    };
  }, []);

  // Live-apply unsaved overrides to the sheet so the preview is exact.
  const sheetData = useMemo<PublicPortfolio | null>(() => {
    if (!data) return null;
    const resume = {
      fullName: overrides.resumeFullName.trim() || data.resume?.fullName || null,
      headline: overrides.resumeHeadline.trim() || data.resume?.headline || null,
      summary: overrides.resumeSummary.trim() || data.resume?.summary || null,
      email:
        overrides.resumeShowEmail === "true"
          ? data.profile.email || accountEmail
          : null,
    };
    return { ...data, resume };
  }, [data, overrides, accountEmail]);

  const counts = sheetData ? resumeSectionCounts(sheetData) : null;
  const externalResume =
    data?.profile.resumeUrl && /^https?:\/\//i.test(data.profile.resumeUrl.trim())
      ? data.profile.resumeUrl.trim()
      : null;

  /**
   * Debounced autosave of the whole preference object. Rapid edits
   * coalesce into one PUT; a PUT never races another (the latest
   * pending value is sent after the in-flight one settles). Failures
   * keep the local layout and surface a Retry — never a silent revert.
   */
  const flushPrefsSave = useCallback(async () => {
    if (saveInFlight.current) return;
    const prefs = pendingPrefs.current;
    if (!prefs) return;
    pendingPrefs.current = null;
    saveInFlight.current = true;
    setPrefsStatus("saving");
    let failed = false;
    try {
      await resumePreferencesApi.put(prefs);
      setPrefsStatus(pendingPrefs.current ? "saving" : "saved");
    } catch {
      failed = true;
      // Restore as pending so Retry (or the next edit) re-sends it,
      // unless a newer edit already superseded it.
      if (!pendingPrefs.current) pendingPrefs.current = prefs;
      setPrefsStatus("error");
    } finally {
      saveInFlight.current = false;
      // Drain a newer edit that arrived mid-flight; on failure wait
      // for Retry/next edit instead of looping against a down backend.
      if (!failed && pendingPrefs.current) void flushPrefsSave();
    }
  }, []);

  const schedulePrefsSave = useCallback(
    (prefs: ResumePreferences) => {
      pendingPrefs.current = prefs;
      setPrefsStatus("saving");
      if (saveTimer.current) clearTimeout(saveTimer.current);
      saveTimer.current = setTimeout(() => void flushPrefsSave(), 500);
    },
    [flushPrefsSave],
  );

  useEffect(
    () => () => {
      if (saveTimer.current) clearTimeout(saveTimer.current);
    },
    [],
  );

  function applyLayout(next: {
    template: ResumeTemplate;
    order: ResumeSectionKey[];
    hidden: ReadonlySet<ResumeSectionKey>;
  }) {
    setTemplate(next.template);
    setOrder(next.order);
    setHidden(next.hidden);
    schedulePrefsSave({
      template: next.template,
      sectionOrder: next.order,
      hiddenSections: [...next.hidden],
    });
  }

  function toggleSection(key: ResumeSectionKey) {
    const next = new Set(hidden);
    if (next.has(key)) next.delete(key);
    else next.add(key);
    applyLayout({ template, order, hidden: next });
  }

  function moveSection(key: ResumeSectionKey, delta: -1 | 1) {
    const index = order.indexOf(key);
    const target = index + delta;
    if (index < 0 || target < 0 || target >= order.length) return;
    const next = [...order];
    [next[index], next[target]] = [next[target], next[index]];
    applyLayout({ template, order: next, hidden });
  }

  function printResume() {
    // Browsers name the saved PDF after document.title.
    const name =
      sheetData?.resume?.fullName?.trim() ||
      sheetData?.profile.fullName?.trim() ||
      sheetData?.username ||
      "Resume";
    const previousTitle = document.title;
    document.title = `${name} - Resume`;
    const restore = () => {
      document.title = previousTitle;
      window.removeEventListener("afterprint", restore);
    };
    window.addEventListener("afterprint", restore);
    window.print();
  }

  async function onSaveOverrides(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      await siteSettingsApi.save(
        (Object.keys(EMPTY_OVERRIDES) as (keyof Overrides)[]).map((key) => ({
          settingKey: key,
          settingValue: overrides[key].trim(),
          settingGroup: "resume",
        })),
      );
      setNotice(
        "Resume header saved. Re-publish from Homepage Builder so visitors see it on your public resume.",
      );
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not save resume header.");
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="space-y-6">
      <PageHeading
        eyebrow="Operating system"
        title="Resume"
        description="Auto-generated from your own data — profile, skills, experience, projects, education and achievements are pulled live from their modules, exactly like the legacy resume builder. Edit those modules and this sheet updates itself."
      />

      {loadError && <Alert kind="error">{loadError}</Alert>}
      {error && <Alert kind="error">{error}</Alert>}
      {notice && <Alert kind="success">{notice}</Alert>}

      {!sheetData || !counts ? (
        !loadError && <Spinner label="Generating your resume from your data…" />
      ) : (
        <div className="grid items-start gap-6 xl:grid-cols-[320px_minmax(0,1fr)]">
          <div className="space-y-6">
            <section aria-label="Resume actions" className="card space-y-3 p-5">
              <h2 className="font-heading text-base font-semibold">Print / Download PDF</h2>
              <p className="text-sm leading-relaxed text-muted">
                Opens the print dialog with only the resume sheet on a clean A4
                page — choose “Save as PDF” there to download.
              </p>
              <button
                type="button"
                className="btn-primary w-full px-4 py-2"
                onClick={printResume}
              >
                <Printer size={16} aria-hidden /> Print / Save PDF
              </button>
              {published ? (
                <Link
                  href={`/u/${sheetData.username}/resume`}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="btn-ghost w-full px-4 py-2"
                >
                  <ExternalLink size={15} aria-hidden /> Public resume /u/
                  {sheetData.username}/resume
                </Link>
              ) : (
                <p className="text-sm leading-relaxed text-muted">
                  Your public resume link appears after you publish from{" "}
                  <Link href="/dashboard/preview" className="font-medium text-accent hover:underline">
                    Homepage Builder
                  </Link>
                  . Visitors then get this sheet generated from the
                  published snapshot, in your saved template and layout.
                </p>
              )}
              {externalResume && (
                <a
                  href={externalResume}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="block text-sm font-medium text-accent hover:underline"
                >
                  External resume PDF (from Profile &amp; Bio) ↗
                </a>
              )}
            </section>

            <section aria-label="Resume template" className="card p-5">
              <div className="flex items-baseline justify-between gap-2">
                <h2 className="font-heading text-base font-semibold">Template</h2>
                <p aria-live="polite" className="text-xs text-muted">
                  {prefsStatus === "saving" && "Saving…"}
                  {prefsStatus === "saved" && "Saved ✓"}
                  {prefsStatus === "error" && (
                    <button
                      type="button"
                      className="font-medium text-accent hover:underline"
                      onClick={() => void flushPrefsSave()}
                    >
                      Couldn&rsquo;t save — Retry
                    </button>
                  )}
                </p>
              </div>
              <p className="mt-1 text-sm text-muted">
                Template, section order and visibility save automatically
                for this portfolio and apply to this preview and print/PDF.
                Re-publish from Homepage Builder so visitors see the same
                layout on your public resume.
              </p>
              {prefsLoadFailed && (
                <p className="mt-2 text-sm text-muted">
                  Couldn&rsquo;t load your saved layout — showing defaults;
                  changes will retry saving.
                </p>
              )}
              <fieldset className="mt-4">
                <legend className="sr-only">Resume template</legend>
                <div className="grid grid-cols-1 gap-2">
                  {RESUME_TEMPLATES.map((option) => {
                    const selected = template === option.key;
                    return (
                      <label
                        key={option.key}
                        className={`flex cursor-pointer items-center gap-3 rounded-lg border p-3 transition ${
                          selected
                            ? "border-accent ring-1 ring-accent"
                            : "border-line hover:border-accent/50"
                        }`}
                      >
                        <input
                          type="radio"
                          name="resume-template"
                          value={option.key}
                          checked={selected}
                          onChange={() =>
                            applyLayout({ template: option.key, order, hidden })
                          }
                          className="sr-only"
                        />
                        <span aria-hidden className="flex w-10 shrink-0 flex-col gap-1">
                          <span
                            className={`h-1.5 rounded ${
                              option.key === "minimal"
                                ? "bg-neutral-900"
                                : "bg-[#007A74]"
                            } ${option.key === "minimal" ? "mx-auto w-6" : "w-8"}`}
                          />
                          <span
                            className={`h-1.5 w-full rounded ${
                              option.key === "modern"
                                ? "bg-[#BFE3DE]"
                                : "bg-neutral-300"
                            }`}
                          />
                          <span className="h-1.5 w-5/6 rounded bg-neutral-300" />
                        </span>
                        <span className="min-w-0 flex-1">
                          <span className="block text-sm font-semibold">
                            {option.label}
                          </span>
                          <span className="block text-xs text-muted">
                            {option.description}
                          </span>
                        </span>
                        {selected && (
                          <Check size={16} aria-hidden className="shrink-0 text-accent" />
                        )}
                      </label>
                    );
                  })}
                </div>
              </fieldset>
              <button
                type="button"
                className="btn-ghost mt-3 px-3 py-1.5 text-sm"
                onClick={() =>
                  applyLayout({
                    template: "classic",
                    order: DEFAULT_RESUME_ORDER,
                    hidden: new Set(),
                  })
                }
              >
                Reset layout
              </button>
            </section>

            <section aria-label="Resume sections" className="card p-5">
              <h2 className="font-heading text-base font-semibold">Sections</h2>
              <p className="mt-1 text-sm text-muted">
                Counts come from your saved entries. Empty sections are omitted
                automatically; toggles and order save automatically with the
                template above.
              </p>
              <ul className="mt-4 space-y-2">
                {order.map((key, index) => {
                  const label =
                    RESUME_SECTIONS.find((s) => s.key === key)?.label ?? key;
                  return (
                    <li key={key} className="flex items-center gap-2 text-sm">
                      <input
                        id={`resume-section-${key}`}
                        type="checkbox"
                        checked={!hidden.has(key)}
                        onChange={() => toggleSection(key)}
                        className="h-4 w-4 shrink-0 accent-[rgb(var(--accent))]"
                      />
                      <label
                        htmlFor={`resume-section-${key}`}
                        className="min-w-0 flex-1 cursor-pointer truncate font-medium"
                      >
                        {label}
                      </label>
                      <span className="font-mono text-xs text-faint">{counts[key]}</span>
                      <button
                        type="button"
                        aria-label={`Move ${label} up`}
                        disabled={index === 0}
                        onClick={() => moveSection(key, -1)}
                        className="rounded p-1 text-muted transition hover:text-ink disabled:opacity-30"
                      >
                        <ArrowUp size={14} aria-hidden />
                      </button>
                      <button
                        type="button"
                        aria-label={`Move ${label} down`}
                        disabled={index === order.length - 1}
                        onClick={() => moveSection(key, 1)}
                        className="rounded p-1 text-muted transition hover:text-ink disabled:opacity-30"
                      >
                        <ArrowDown size={14} aria-hidden />
                      </button>
                    </li>
                  );
                })}
              </ul>
              <div className="mt-5 space-y-1.5 border-t border-line pt-4 text-sm">
                <Link href="/dashboard/showcase" className="block font-medium text-accent hover:underline">
                  Edit Profile &amp; Bio / Projects
                </Link>
                <Link href="/dashboard/experience" className="block font-medium text-accent hover:underline">
                  Edit Internships &amp; Career
                </Link>
                <Link href="/dashboard/skills" className="block font-medium text-accent hover:underline">
                  Edit Skills
                </Link>
                <Link href="/dashboard/achievements" className="block font-medium text-accent hover:underline">
                  Edit Achievements &amp; Certs
                </Link>
              </div>
            </section>

            <form onSubmit={onSaveOverrides} className="card space-y-4 p-5">
              <div>
                <h2 className="font-heading text-base font-semibold">
                  Resume header (optional)
                </h2>
                <p className="mt-1 text-sm leading-relaxed text-muted">
                  Legacy resume-builder fields. Leave blank to use your Profile
                  &amp; Bio name, headline and bio.
                </p>
              </div>
              <Field label="Resume header name" htmlFor="resumeFullName">
                <input
                  id="resumeFullName"
                  className="input"
                  maxLength={500}
                  value={overrides.resumeFullName}
                  onChange={(e) =>
                    setOverrides((o) => ({ ...o, resumeFullName: e.target.value }))
                  }
                  placeholder={data?.profile.fullName || "Your name"}
                />
              </Field>
              <Field label="Resume professional headline" htmlFor="resumeHeadline">
                <input
                  id="resumeHeadline"
                  className="input"
                  maxLength={500}
                  value={overrides.resumeHeadline}
                  onChange={(e) =>
                    setOverrides((o) => ({ ...o, resumeHeadline: e.target.value }))
                  }
                  placeholder={data?.profile.headline || "Your headline"}
                />
              </Field>
              <Field
                label="Resume executive summary"
                htmlFor="resumeSummary"
                hint="Printed at the top of the resume. Blank uses your bio."
              >
                <textarea
                  id="resumeSummary"
                  className="input"
                  rows={4}
                  maxLength={2000}
                  value={overrides.resumeSummary}
                  onChange={(e) =>
                    setOverrides((o) => ({ ...o, resumeSummary: e.target.value }))
                  }
                  placeholder={data?.profile.bio || "Short executive summary"}
                />
              </Field>
              <label className="flex items-start gap-2.5 text-sm text-muted">
                <input
                  type="checkbox"
                  className="mt-0.5"
                  checked={overrides.resumeShowEmail === "true"}
                  onChange={(e) =>
                    setOverrides((o) => ({
                      ...o,
                      resumeShowEmail: e.target.checked ? "true" : "false",
                    }))
                  }
                />
                <span>
                  Show my email on the resume
                  <span className="block text-xs text-faint">
                    Off by default. When on, your email appears on the public
                    resume after you re-publish.
                  </span>
                </span>
              </label>
              <button type="submit" className="btn-primary px-4 py-2" disabled={saving}>
                {saving ? "Saving…" : "Save resume header"}
              </button>
            </form>
          </div>

          <ResumeSheet data={sheetData} order={order} hidden={hidden} template={template} />
        </div>
      )}
    </div>
  );
}
