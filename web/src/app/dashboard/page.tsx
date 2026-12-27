"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import {
  ArrowRight,
  Award,
  BarChart3,
  Briefcase,
  FileText,
  GraduationCap,
  Inbox,
  MailWarning,
  Sparkles,
  Wrench,
  type LucideIcon,
} from "lucide-react";
import { meApi, type Me } from "@/lib/api";
import { Alert, PageHeading, Spinner } from "@/components/ui";
import { PublishControls } from "@/components/publish-controls";
import { PortfolioProjects } from "@/components/portfolio-projects";

const sections: { href: string; label: string; icon: LucideIcon; countKey: keyof Me["counts"]; blurb: string }[] = [
  { href: "/dashboard/showcase", label: "Showcase", icon: Briefcase, countKey: "projects", blurb: "Profile and projects — the heart of your page." },
  { href: "/dashboard/experience", label: "Experience", icon: FileText, countKey: "experiences", blurb: "Roles you have held and what you did in them." },
  { href: "/dashboard/education", label: "Education", icon: GraduationCap, countKey: "education", blurb: "Institutions, degrees, and fields of study." },
  { href: "/dashboard/skills", label: "Skills", icon: Wrench, countKey: "skills", blurb: "Tools and crafts, grouped by category." },
  { href: "/dashboard/achievements", label: "Achievements", icon: Award, countKey: "achievements", blurb: "Awards and certifications that back the story." },
];

export default function DashboardOverview() {
  const [me, setMe] = useState<Me | null>(null);
  const [error, setError] = useState<string | null>(null);
  // Remount the default PublishControls after portfolio-card actions so
  // its status never disagrees with the Projects cards above.
  const [publishKey, setPublishKey] = useState(0);

  useEffect(() => {
    meApi
      .get()
      .then(setMe)
      .catch((e: unknown) =>
        setError(e instanceof Error ? e.message : "Could not load your account."),
      );
  }, []);

  if (error) return <Alert kind="error">{error}</Alert>;
  if (!me) return <Spinner label="Loading your overview…" />;

  const percent = Math.max(0, Math.min(100, Math.round(me.profileCompletionPercent ?? 0)));
  const name = me.displayName?.trim() || me.username;

  return (
    <div className="space-y-10">
      <PageHeading
        eyebrow="Overview"
        title={`Welcome, ${name}.`}
        description="This is your workshop. Everything you enter here is saved to your account; publish it under your username when it is ready for the world."
      />

      <PortfolioProjects
        username={me.username}
        onPortfoliosChanged={() => setPublishKey((k) => k + 1)}
      />

      {!me.emailVerified && (
        <div className="flex items-start gap-3 rounded-xl border border-accent/40 bg-accent-soft px-5 py-4">
          <MailWarning size={18} className="mt-0.5 shrink-0 text-accent" aria-hidden />
          <div className="text-sm leading-relaxed">
            <p className="font-semibold">Verify your email</p>
            <p className="mt-0.5 text-muted">
              We sent a verification link to {me.email}. Verifying keeps your
              account recoverable.
            </p>
          </div>
        </div>
      )}

      <section className="card p-6" aria-label="Profile completion">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h2 className="font-serif text-2xl tracking-tight">Profile completion</h2>
          <p className="font-mono text-sm text-accent">{percent}%</p>
        </div>
        <div
          className="mt-4 h-2 overflow-hidden rounded-full bg-line"
          role="progressbar"
          aria-valuenow={percent}
          aria-valuemin={0}
          aria-valuemax={100}
          aria-label="Profile completion"
        >
          <div className="h-full rounded-full bg-accent transition-all" style={{ width: `${percent}%` }} />
        </div>
        <dl className="mt-6 grid grid-cols-2 gap-x-6 gap-y-4 sm:grid-cols-4">
          {(
            [
              ["Projects", me.counts.projects],
              ["Experience", me.counts.experiences],
              ["Education", me.counts.education],
              ["Skills", me.counts.skills],
              ["Achievements", me.counts.achievements],
              ["Certifications", me.counts.certifications],
              ["Social links", me.counts.socialLinks],
            ] as const
          ).map(([label, value]) => (
            <div key={label}>
              <dt className="font-mono text-[11px] uppercase tracking-wider text-faint">{label}</dt>
              <dd className="mt-1 font-serif text-3xl leading-none">{value}</dd>
            </div>
          ))}
          <div>
            <dt className="font-mono text-[11px] uppercase tracking-wider text-faint">Public page</dt>
            <dd className="mt-1 font-mono text-sm text-muted">/u/{me.username}</dd>
            <dd className="mt-0.5 text-xs text-faint">Manage below</dd>
          </div>
        </dl>
      </section>

      <PublishControls key={publishKey} />

      <section aria-label="Modules">
        <p className="eyebrow">Your modules</p>
        <h2 className="mt-2 font-serif text-3xl tracking-tight">Build your Showcase</h2>
        <div className="mt-6 grid gap-4 sm:grid-cols-2">
          {sections.map((s) => (
            <Link
              key={s.href}
              href={s.href}
              className="card group p-6 transition hover:border-accent/50"
            >
              <div className="flex items-start justify-between">
                <s.icon size={24} className="text-accent" aria-hidden />
                <span className="badge">{me.counts[s.countKey]} added</span>
              </div>
              <h3 className="mt-4 font-serif text-2xl tracking-tight">{s.label}</h3>
              <p className="mt-1.5 text-sm leading-relaxed text-muted">{s.blurb}</p>
              <span className="mt-4 inline-flex items-center gap-1.5 text-sm font-semibold text-accent">
                Open {s.label}
                <ArrowRight size={15} aria-hidden className="transition-transform group-hover:translate-x-0.5" />
              </span>
            </Link>
          ))}
          <Link href="/dashboard/inbox" className="card group p-6 transition hover:border-accent/50">
            <div className="flex items-start justify-between">
              <Inbox size={24} className="text-accent" aria-hidden />
              <span className="badge">Live</span>
            </div>
            <h3 className="mt-4 font-serif text-2xl tracking-tight">Inbox</h3>
            <p className="mt-1.5 text-sm leading-relaxed text-muted">
              Messages visitors send through your published page, ready to triage.
            </p>
            <span className="mt-4 inline-flex items-center gap-1.5 text-sm font-semibold text-accent">
              Open Inbox
              <ArrowRight size={15} aria-hidden className="transition-transform group-hover:translate-x-0.5" />
            </span>
          </Link>
          <Link href="/dashboard/ai-studio" className="card group p-6 transition hover:border-accent/50">
            <div className="flex items-start justify-between">
              <Sparkles size={24} className="text-accent" aria-hidden />
              <span className="badge">Live</span>
            </div>
            <h3 className="mt-4 font-serif text-2xl tracking-tight">AI Studio</h3>
            <p className="mt-1.5 text-sm leading-relaxed text-muted">
              AI-generated suggestions for your bio, headline, projects, and
              skills — nothing changes until you apply one. Bring your own
              provider key if you prefer.
            </p>
            <span className="mt-4 inline-flex items-center gap-1.5 text-sm font-semibold text-accent">
              Open AI Studio
              <ArrowRight size={15} aria-hidden className="transition-transform group-hover:translate-x-0.5" />
            </span>
          </Link>
          <Link href="/dashboard/analytics" className="card group p-6 transition hover:border-accent/50">
            <div className="flex items-start justify-between">
              <BarChart3 size={24} className="text-accent" aria-hidden />
              <span className="badge">Live</span>
            </div>
            <h3 className="mt-4 font-serif text-2xl tracking-tight">Analytics</h3>
            <p className="mt-1.5 text-sm leading-relaxed text-muted">
              Views, unique visitors, and top referrers for your published
              page over the last 7, 30, or 90 days.
            </p>
            <span className="mt-4 inline-flex items-center gap-1.5 text-sm font-semibold text-accent">
              Open Analytics
              <ArrowRight size={15} aria-hidden className="transition-transform group-hover:translate-x-0.5" />
            </span>
          </Link>
          <div className="card p-6">
            <div className="flex items-start justify-between">
              <Sparkles size={24} className="text-accent" aria-hidden />
              <span className="badge">Phase 10</span>
            </div>
            <h3 className="mt-4 font-serif text-2xl tracking-tight">More modules</h3>
            <p className="mt-1.5 text-sm leading-relaxed text-muted">
              Writing, Lab, Research, DSA, Stories, Integrations, Resume
              Builder and Platform all live inside the Workspace tab.
              Signals joins as it ships.
            </p>
            <div className="mt-4 flex flex-wrap gap-x-4 gap-y-2 text-sm font-semibold text-accent">
              <Link href="/dashboard/workspace?section=writing">Writing</Link>
              <Link href="/dashboard/workspace?section=lab">Lab</Link>
              <Link href="/dashboard/workspace?section=research">Research</Link>
              <Link href="/dashboard/workspace?section=dsa">DSA</Link>
              <Link href="/dashboard/workspace?section=stories">Stories</Link>
              <Link href="/dashboard/workspace?section=integrations">Integrations</Link>
              <Link href="/dashboard/workspace?section=platform">Platform / Deploy</Link>
              <Link href="/dashboard/workspace?section=resume">Resume Builder</Link>
            </div>
          </div>
        </div>
      </section>
    </div>
  );
}
