"use client";

import { useEffect, useMemo, useState, type FormEvent } from "react";
import Link from "next/link";
import { ArrowDown, ArrowUp, ExternalLink, Printer } from "lucide-react";
import { Alert, Field, PageHeading, Spinner } from "@/components/ui";
import {
  DEFAULT_RESUME_ORDER,
  RESUME_SECTIONS,
  ResumeSheet,
  resumeSectionCounts,
  type ResumeSectionKey,
} from "@/components/resume-sheet";
import {
  meApi,
  portfolioApi,
  siteSettingsApi,
  type PublicPortfolio,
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
 * resume-builder fields, stored as owner site settings. Section
 * toggles/order are preview choices for printing. Visitors get the
 * same sheet at /u/{username}/resume from the published snapshot.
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
    ]).then(([preview, status, settings, me]) => {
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

  function toggleSection(key: ResumeSectionKey) {
    setHidden((prev) => {
      const next = new Set(prev);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });
  }

  function moveSection(key: ResumeSectionKey, delta: -1 | 1) {
    setOrder((prev) => {
      const index = prev.indexOf(key);
      const target = index + delta;
      if (index < 0 || target < 0 || target >= prev.length) return prev;
      const next = [...prev];
      [next[index], next[target]] = [next[target], next[index]];
      return next;
    });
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
                onClick={() => window.print()}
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
                  . Visitors then get this same sheet, generated from the
                  published snapshot.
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

            <section aria-label="Resume sections" className="card p-5">
              <h2 className="font-heading text-base font-semibold">Sections</h2>
              <p className="mt-1 text-sm text-muted">
                Counts come from your saved entries. Empty sections are omitted
                automatically; toggles and order apply to this preview and print.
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

          <ResumeSheet data={sheetData} order={order} hidden={hidden} />
        </div>
      )}
    </div>
  );
}
