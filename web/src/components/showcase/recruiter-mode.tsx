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
      className="mb-10 scroll-mt-24 rounded-xl border border-emerald-500/30 bg-[#141421] p-6 shadow-xl"
    >
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <span className="rounded border border-emerald-500/30 bg-emerald-500/10 px-2 py-0.5 text-xs font-semibold text-emerald-400">
              RECRUITER 1-MINUTE BRIEF
            </span>
            <span className="text-xs text-slate-400">Executive Summary for Hiring Teams</span>
          </div>
          <h2 className="mt-2 font-heading text-2xl font-bold text-slate-50">{brief.name}</h2>
          {brief.headline && <p className="mt-0.5 text-sm text-slate-300">{brief.headline}</p>}
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <a
            href="#contact"
            className="inline-flex items-center gap-1.5 rounded-md bg-emerald-500 px-3.5 py-1.5 text-xs font-semibold text-zinc-950 transition hover:bg-emerald-400"
          >
            <Mail size={14} aria-hidden /> Get in Touch
          </a>
          <a
            href={`/u/${brief.username}/resume`}
            className="inline-flex items-center gap-1.5 rounded-lg border border-[#232938] bg-[#1f2430] px-3.5 py-1.5 text-xs font-semibold text-slate-100 transition hover:border-indigo-500/40"
          >
            <FileDown size={14} aria-hidden className="text-indigo-400" /> Download Resume
          </a>
          <button
            type="button"
            onClick={close}
            aria-label="Close Recruiter View"
            title="Close Recruiter View"
            className="rounded-lg p-1.5 text-slate-400 transition hover:text-slate-100"
          >
            <X size={16} aria-hidden />
          </button>
        </div>
      </div>

      <div className="mt-5 grid gap-5 border-t border-[#232938] pt-5 text-sm md:grid-cols-3">
        <div>
          <h3 className="font-mono text-[11px] uppercase tracking-[0.18em] text-slate-500">
            Core Focus &amp; Strengths
          </h3>
          <p className="mt-2 whitespace-pre-line leading-relaxed text-slate-300">
            {brief.bio ?? brief.headline ?? "No summary published yet."}
          </p>
          {brief.roles.length > 0 && (
            <ul className="mt-3 space-y-1 text-slate-400">
              {brief.roles.map((role) => (
                <li key={role} className="flex items-center gap-1.5">
                  <Briefcase size={13} aria-hidden className="shrink-0 text-indigo-400" /> {role}
                </li>
              ))}
            </ul>
          )}
        </div>
        <div>
          <h3 className="font-mono text-[11px] uppercase tracking-[0.18em] text-slate-500">
            Primary Technologies
          </h3>
          {brief.skills.length > 0 ? (
            <ul className="mt-2 flex flex-wrap gap-1.5">
              {brief.skills.map((skill) => (
                <li
                  key={skill}
                  className="rounded border border-[#232938] bg-[#1f2430] px-2 py-1 font-mono text-[11px] text-slate-200"
                >
                  {skill}
                </li>
              ))}
            </ul>
          ) : (
            <p className="mt-2 text-slate-400">No skills published yet.</p>
          )}
          {brief.topProjects.length > 0 && (
            <>
              <h3 className="mt-4 font-mono text-[11px] uppercase tracking-[0.18em] text-slate-500">
                Featured Projects
              </h3>
              <ul className="mt-2 list-inside list-disc space-y-1 text-slate-300">
                {brief.topProjects.map((title) => (
                  <li key={title}>{title}</li>
                ))}
              </ul>
            </>
          )}
        </div>
        <div>
          <h3 className="font-mono text-[11px] uppercase tracking-[0.18em] text-slate-500">
            Education &amp; Availability
          </h3>
          <p className="mt-2 text-slate-300">{brief.education ?? "No education published yet."}</p>
          {brief.availability && <p className="mt-2 text-emerald-400">{brief.availability}</p>}
          {brief.location && <p className="mt-1 text-slate-400">{brief.location}</p>}
          {brief.email && (
            <a href={`mailto:${brief.email}`} className="mt-1 block break-all font-mono text-xs text-indigo-400 hover:text-indigo-300">
              {brief.email}
            </a>
          )}
          {brief.counts.length > 0 && (
            <dl className="mt-4 grid grid-cols-3 gap-2">
              {brief.counts.map(([label, value]) => (
                <div key={label} className="rounded-lg border border-[#232938] bg-[#0f0f1a] px-2 py-2 text-center">
                  <dd className="font-mono text-lg font-semibold text-slate-50">{value}</dd>
                  <dt className="font-mono text-[9px] uppercase tracking-wider text-slate-500">{label}</dt>
                </div>
              ))}
            </dl>
          )}
        </div>
      </div>
    </section>
  );
}
