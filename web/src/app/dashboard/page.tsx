"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import {
  Binary,
  BookOpen,
  Briefcase,
  Code,
  Cpu,
  FlaskConical,
  FolderKanban,
  GitFork,
  GraduationCap,
  Mail,
  MailWarning,
  PenTool,
  ShieldCheck,
  Trophy,
  type LucideIcon,
} from "lucide-react";
import { meApi, type Me, type Profile } from "@/lib/api";
import { Alert, Spinner } from "@/components/ui";
import { PublishControls } from "@/components/publish-controls";

/**
 * Dashboard home — clone of the legacy admin panel's dashboard view
 * (frontend/public/admin_cms.html "Platform Executive Telemetry"):
 * same heading, same stat-card grid. Every number is a real count of
 * the signed-in user's own content from /me; legacy cards with no
 * per-user data source (GitHub commits, LeetCode solved, AI queries…)
 * are replaced by the user's actual module counts, never invented.
 */

interface StatCard {
  label: string;
  value: number | string;
  hint: string;
  href: string;
  icon: LucideIcon;
  iconClassName: string;
  valueClassName?: string;
  hoverClassName: string;
}

export default function DashboardOverview() {
  const [me, setMe] = useState<Me | null>(null);
  const [profile, setProfile] = useState<Profile | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    meApi.getProfile().then(setProfile).catch(() => setProfile(null));
    meApi
      .get()
      .then(setMe)
      .catch((e: unknown) =>
        setError(e instanceof Error ? e.message : "Could not load your account."),
      );
  }, []);

  if (error) return <Alert kind="error">{error}</Alert>;
  if (!me) return <Spinner label="Loading your dashboard…" />;

  const percent = Math.max(0, Math.min(100, Math.round(me.profileCompletionPercent ?? 0)));
  const c = me.counts;

  const cards: StatCard[] = [
    {
      label: "Total Projects",
      value: c.projects,
      hint: "Production builds on your page",
      href: "/dashboard/showcase#projects",
      icon: FolderKanban,
      iconClassName: "text-accent",
      hoverClassName: "hover:border-accent/30",
    },
    {
      label: "Skills",
      value: c.skills,
      hint: "Core tech capabilities",
      href: "/dashboard/skills",
      icon: Cpu,
      iconClassName: "text-accent",
      hoverClassName: "hover:border-accent/30",
    },
    {
      label: "Internships & Career",
      value: c.experiences,
      hint: "Roles on your timeline",
      href: "/dashboard/experience",
      icon: Briefcase,
      iconClassName: "text-success",
      hoverClassName: "hover:border-success/30",
    },
    {
      label: "Education",
      value: c.education,
      hint: "Degrees & institutions",
      href: "/dashboard/education",
      icon: GraduationCap,
      iconClassName: "text-amber-400",
      hoverClassName: "hover:border-amber-500/30",
    },
    {
      label: "Achievements & Certs",
      value: c.achievements + c.certifications,
      hint: `${c.achievements} ${c.achievements === 1 ? "achievement" : "achievements"} · ${c.certifications} ${c.certifications === 1 ? "certification" : "certifications"}`,
      href: "/dashboard/achievements",
      icon: Trophy,
      iconClassName: "text-amber-500",
      hoverClassName: "hover:border-amber-500/30",
    },
    {
      label: "Technical Writing",
      value: c.articles ?? 0,
      hint: "Engineering notes & articles",
      href: "/dashboard/writing",
      icon: PenTool,
      iconClassName: "text-accent",
      hoverClassName: "hover:border-accent/30",
    },
    {
      label: "Engineering Lab",
      value: c.labExperiments ?? 0,
      hint: "Experiments & prototypes",
      href: "/dashboard/lab",
      icon: FlaskConical,
      iconClassName: "text-purple-400",
      hoverClassName: "hover:border-purple-500/30",
    },
    {
      label: "Research Papers",
      value: c.research ?? 0,
      hint: "Investigations & papers",
      href: "/dashboard/research",
      icon: BookOpen,
      iconClassName: "text-accent",
      hoverClassName: "hover:border-accent/30",
    },
    {
      label: "DSA Notes Repo",
      value: c.dsaProblems ?? 0,
      hint: "Problems tracked with notes",
      href: "/dashboard/dsa",
      icon: Binary,
      iconClassName: "text-amber-400",
      hoverClassName: "hover:border-amber-500/30",
    },
    {
      label: "Contribution Stories",
      value: c.stories ?? 0,
      hint: "Why you contributed",
      href: "/dashboard/stories",
      icon: GitFork,
      iconClassName: "text-success",
      hoverClassName: "hover:border-success/30",
    },
    {
      label: "Social Links",
      value: c.socialLinks,
      hint: "Connected public profiles",
      href: "/dashboard/showcase",
      icon: Code,
      iconClassName: "text-accent",
      hoverClassName: "hover:border-accent/30",
    },
    {
      label: "Profile Completion",
      value: `${percent}%`,
      hint: "Across all sections",
      href: "/dashboard/showcase",
      icon: ShieldCheck,
      iconClassName: "text-success",
      valueClassName: "text-success",
      hoverClassName: "hover:border-success/30",
    },
  ];

  return (
    <div className="space-y-8">
      <div className="flex flex-col justify-between gap-4 border-b border-admin-line pb-4 md:flex-row md:items-center">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-ink">
            Overview
          </h1>
          <p className="mt-0.5 text-xs text-muted">
            Aggregated metrics from your CMS content. Public page:{" "}
            <Link href={`/u/${me.username}`} className="font-mono text-accent hover:text-accent">
              /u/{me.username}
            </Link>
          </p>
        </div>
      </div>

      {!me.emailVerified && (
        <div className="flex items-start gap-3 rounded-xl border border-amber-500/30 bg-amber-500/10 px-5 py-4">
          <MailWarning size={18} className="mt-0.5 shrink-0 text-amber-400" aria-hidden />
          <div className="text-sm leading-relaxed">
            <p className="font-semibold text-ink">Verify your email</p>
            <p className="mt-0.5 text-muted">
              We sent a verification link to {me.email}. Verifying keeps your
              account recoverable.{" "}
              <Link href="/dashboard/account" className="font-medium text-amber-300 underline underline-offset-2 hover:text-amber-200">
                Resend verification
              </Link>
            </p>
          </div>
        </div>
      )}

      {/* Stat cards grid — legacy admin dashboard */}
      <div className="grid grid-cols-2 gap-3.5 md:grid-cols-4 xl:grid-cols-6">
        {cards.map((card) => (
          <Link
            key={card.label}
            href={card.href}
            className={`rounded-2xl border border-admin-line bg-admin-card p-4 shadow-card transition duration-200 hover:-translate-y-0.5 hover:shadow-raised ${card.hoverClassName}`}
          >
            <div className="flex items-center justify-between text-xs text-muted">
              <span>{card.label}</span>
              <card.icon size={16} aria-hidden className={card.iconClassName} />
            </div>
            <div
              className={`my-2 text-2xl font-bold text-ink ${card.valueClassName ?? ""}`}
            >
              {card.value}
            </div>
            <div className="text-xs text-faint">{card.hint}</div>
          </Link>
        ))}
      </div>

      {percent < 100 && (
        <section className="card p-6" aria-label="Profile completion">
          <h2 className="text-sm font-semibold text-ink">
            Profile {percent}% complete — still missing
          </h2>
          <ul className="mt-3 flex flex-wrap gap-2 text-sm">
            {[
              [!profile?.fullName?.trim(), "Full name", "/dashboard/showcase"],
              [!profile?.headline?.trim(), "Headline", "/dashboard/showcase"],
              [!profile?.bio?.trim(), "Bio", "/dashboard/showcase"],
              [!profile?.avatarUrl?.trim(), "Profile picture", "/dashboard/showcase"],
              [!profile?.location?.trim(), "Location", "/dashboard/showcase"],
              [!profile?.currentFocus?.trim(), "Current focus", "/dashboard/showcase"],
              [!profile?.resumeUrl?.trim(), "Resume link", "/dashboard/showcase"],
              [c.projects === 0, "A project", "/dashboard/showcase#projects"],
              [c.skills === 0, "Skills", "/dashboard/skills"],
              [c.experiences === 0, "Experience", "/dashboard/experience"],
            ]
              .filter(([missing]) => missing)
              .map(([, label, href]) => (
                <li key={label as string}>
                  <Link href={href as string} className="inline-block rounded-full border border-line bg-raised px-3 py-1.5 text-muted transition hover:border-accent/40 hover:text-ink">
                    Add {label as string} →
                  </Link>
                </li>
              ))}
          </ul>
        </section>
      )}

      <PublishControls />

      <section className="card p-6" aria-label="Contact inbox">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <Mail size={18} aria-hidden className="text-rose-400" />
            <div>
              <h2 className="text-sm font-semibold text-ink">Contact &amp; CRM</h2>
              <p className="text-xs text-faint">
                Messages visitors send through your public page.
              </p>
            </div>
          </div>
          <Link
            href="/dashboard/inbox"
            className="rounded-lg border border-accent/30 bg-indigo-500/10 px-3 py-1.5 text-xs font-medium text-accent transition-colors hover:brightness-110/20"
          >
            Open inbox
          </Link>
        </div>
      </section>
    </div>
  );
}
