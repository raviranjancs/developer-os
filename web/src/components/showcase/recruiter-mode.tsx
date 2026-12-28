"use client";

import { useEffect, useState } from "react";
import { Briefcase, FileDown, Mail, X } from "lucide-react";

/**
 * Phase 18: Recruiter Mode (legacy oneaios toggleRecruiterMode).
 * Header "Recruiter" link sets #recruiter; this panel renders the
 * 1-minute brief from the owner's published snapshot only — real
 * data, honest empty states, no invented credentials.
 */
export interface RecruiterBrief {
  username: string;
  name: string;
  headline: string | null;
  bio: string | null;
  skills: string[];
  education: string | null;
  availability: string | null;
  location: string | null;
  email: string | null;
  topProjects: string[];
  roles: string[];
  counts: [string, number][];
}

export function RecruiterMode({ brief }: { brief: RecruiterBrief }) {
  const [open, setOpen] = useState(false);

  useEffect(() => {
    const sync = () => setOpen(window.location.hash === "#recruiter");
    sync();
    window.addEventListener("hashchange", sync);
    return () => window.removeEventListener("hashchange", sync);
  }, []);

  if (!open) return null;

  const close = () => {
    history.replaceState(null, "", window.location.pathname + window.location.search);
    setOpen(false);
  };

  return (
    <section
      id="recruiter"
      aria-label="Recruiter mode"
      className="mb-10 min-w-0 animate-scale-in scroll-mt-24 rounded-2xl border border-success/30 bg-surface p-6 shadow-raised"
    >
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <span className="rounded border border-success/30 bg-success/10 px-2 py-0.5 text-xs font-semibold text-success">
              RECRUITER 1-MINUTE BRIEF
            </span>
            <span className="text-xs text-muted">Executive Summary for Hiring Teams</span>
          </div>
          <h2 className="mt-2 break-words font-heading text-2xl font-bold text-ink [overflow-wrap:anywhere]">{brief.name}</h2>
          {brief.headline && <p className="mt-0.5 break-words text-sm text-muted">{brief.headline}</p>}
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <a
            href="#contact"
            className="inline-flex items-center gap-1.5 rounded-md bg-success px-3.5 py-1.5 text-xs font-semibold text-zinc-950 transition hover:bg-success"
          >
            <Mail size={14} aria-hidden /> Get in Touch
          </a>
          <a
            href={`/u/${encodeURIComponent(brief.username)}/resume`}
            className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-raised px-3.5 py-1.5 text-xs font-semibold text-ink transition hover:border-accent/40"
          >
            <FileDown size={14} aria-hidden className="text-accent" /> Download Resume
          </a>
          <button
            type="button"
            onClick={close}
            aria-label="Close Recruiter View"
            title="Close Recruiter View"
            className="rounded-lg p-1.5 text-muted transition hover:text-ink"
          >
            <X size={16} aria-hidden />
          </button>
        </div>
      </div>

      <div className="mt-5 grid gap-5 border-t border-line pt-5 text-sm md:grid-cols-3">
        <div>
          <h3 className="font-mono text-[11px] uppercase tracking-[0.18em] text-faint">
            Core Focus &amp; Strengths
          </h3>
          <p className="mt-2 whitespace-pre-line leading-relaxed text-muted">
            {brief.bio ?? brief.headline ?? "No summary published yet."}
          </p>
          {brief.roles.length > 0 && (
            <ul className="mt-3 space-y-1 text-muted">
              {brief.roles.map((role) => (
                <li key={role} className="flex min-w-0 items-center gap-1.5 break-words">
                  <Briefcase size={13} aria-hidden className="shrink-0 text-accent" /> {role}
                </li>
              ))}
            </ul>
          )}
        </div>
        <div>
          <h3 className="font-mono text-[11px] uppercase tracking-[0.18em] text-faint">
            Primary Technologies
          </h3>
          {brief.skills.length > 0 ? (
            <ul className="mt-2 flex flex-wrap gap-1.5">
              {brief.skills.map((skill) => (
                <li
                  key={skill}
                  className="max-w-full break-all rounded border border-line bg-raised px-2 py-1 font-mono text-[11px] text-ink"
                >
                  {skill}
                </li>
              ))}
            </ul>
          ) : (
            <p className="mt-2 text-muted">No skills published yet.</p>
          )}
          {brief.topProjects.length > 0 && (
            <>
              <h3 className="mt-4 font-mono text-[11px] uppercase tracking-[0.18em] text-faint">
                Featured Projects
              </h3>
              <ul className="mt-2 list-inside list-disc space-y-1 text-muted">
                {brief.topProjects.map((title) => (
                  <li key={title}>{title}</li>
                ))}
              </ul>
            </>
          )}
        </div>
        <div>
          <h3 className="font-mono text-[11px] uppercase tracking-[0.18em] text-faint">
            Education &amp; Availability
          </h3>
          <p className="mt-2 text-muted">{brief.education ?? "No education published yet."}</p>
          {brief.availability && <p className="mt-2 text-success">{brief.availability}</p>}
          {brief.location && <p className="mt-1 text-muted">{brief.location}</p>}
          {brief.email && (
            <a href={`mailto:${brief.email}`} className="mt-1 block break-all font-mono text-xs text-accent hover:text-accent">
              {brief.email}
            </a>
          )}
          {brief.counts.length > 0 && (
            <dl className="mt-4 grid grid-cols-3 gap-2">
              {brief.counts.map(([label, value]) => (
                <div key={label} className="rounded-lg border border-line bg-bg px-2 py-2 text-center">
                  <dd className="font-mono text-lg font-semibold text-ink">{value}</dd>
                  <dt className="font-mono text-[9px] uppercase tracking-wider text-faint">{label}</dt>
                </div>
              ))}
            </dl>
          )}
        </div>
      </div>
    </section>
  );
}
