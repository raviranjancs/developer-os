import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { TemplateRenderer } from "@/components/templates";
import {
  SITE_URL,
  fetchPublicPortfolio,
  truncate,
} from "@/lib/public-portfolio";
import type { PublicPortfolio } from "@/lib/api";
import { AskAi } from "./ask-ai";
import { RecruiterMode } from "./recruiter-mode";
import { Briefcase } from "lucide-react";

/**
 * Phase 12 public panel: /u/{username} renders the owner's published
 * snapshot in the one clone design (legacy raviranjan-os public page:
 * sticky nav, status strip, hero, sections, contact). The Phase 11
 * /u/{username}/{slug} route redirects here; slug is only kept in the
 * signature for that redirect's metadata compatibility.
 */

function displayName(data: PublicPortfolio): string {
  return data.profile.fullName?.trim() || data.username;
}

function description(data: PublicPortfolio): string {
  const { profile } = data;
  const source =
    profile.bio?.trim() ||
    profile.headline?.trim() ||
    `${displayName(data)} — developer portfolio: projects, experience, writing and proof of work.`;
  return truncate(source, 160);
}

function canonicalPath(data: PublicPortfolio): string {
  return `/u/${data.username}`;
}

export async function generatePublicMetadata(
  username: string,
  slug?: string,
): Promise<Metadata> {
  let data: PublicPortfolio | null = null;
  try {
    data = await fetchPublicPortfolio(username, slug);
  } catch {
    // Metadata must never take the page down; the page render itself will
    // surface backend failures through the error boundary.
    data = null;
  }
  if (!data) {
    return {
      title: "Page not found",
      description: "This public page does not exist or is not published.",
      robots: { index: false, follow: false },
    };
  }

  const name = displayName(data);
  const headline = data.profile.headline?.trim();
  const title = headline
      ? `${name} — ${headline} | Shilp`
      : `${name} | Shilp`;
  const desc = description(data);
  const canonical = canonicalPath(data);
  const avatar =
    data.profile.avatarUrl && /^https?:\/\//i.test(data.profile.avatarUrl)
      ? data.profile.avatarUrl
      : undefined;

  return {
    // Absolute: the root layout's "%s · Shilp" template must not append a
    // second "| Shilp" to the title format above.
    title: { absolute: title },
    description: desc,
    alternates: { canonical },
    openGraph: {
      type: "profile",
      title,
      description: desc,
      url: canonical,
      siteName: "Shilp",
      ...(avatar ? { images: [{ url: avatar, alt: `Portrait of ${name}` }] } : {}),
    },
    twitter: {
      card: avatar ? "summary_large_image" : "summary",
      title,
      description: desc,
      ...(avatar ? { images: [avatar] } : {}),
    },
  };
}

function personJsonLd(data: PublicPortfolio) {
  const { profile } = data;
  const sameAs = data.socialLinks
    .map((link) => link.url)
    .filter((url) => /^https?:\/\//i.test(url));
  return {
    "@context": "https://schema.org",
    "@type": "Person",
    name: displayName(data),
    ...(profile.headline ? { jobTitle: profile.headline } : {}),
    description: description(data),
    url: `${SITE_URL}${canonicalPath(data)}`,
    ...(profile.avatarUrl && /^https?:\/\//i.test(profile.avatarUrl)
      ? { image: profile.avatarUrl }
      : {}),
    // Email is present in the payload only when the owner opted in.
    ...(profile.email ? { email: profile.email } : {}),
    ...(profile.location
      ? { address: { "@type": "PostalAddress", addressLocality: profile.location } }
      : {}),
    ...(sameAs.length > 0 ? { sameAs } : {}),
  };
}

export async function PublicPortfolioPage({
  username,
  slug,
}: {
  username: string;
  slug?: string;
}) {
  const data = await fetchPublicPortfolio(username, slug);
  if (!data) notFound();

  const name = displayName(data);
  const initial = name.trim().charAt(0).toUpperCase() || "?";
  const nav = [
    ["#projects", "Projects"],
    ["#activity", "Activity"],
    ["#experience", "Experience"],
    ["#coding", "Coding"],
    ["#research", "Research"],
    ["#contact", "Contact"],
  ] as const;

  return (
    <div className="dark min-h-screen bg-admin-canvas font-sans text-slate-200">
      {/* Legacy public-panel sticky nav */}
      <header className="sticky top-0 z-40 border-b border-admin-line bg-admin-canvas/85 shadow-card backdrop-blur-xl">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between gap-3 px-4 sm:px-6">
          <a href="#overview" className="flex items-center gap-2.5" aria-label={`${name} home`}>
            <span
              aria-hidden
              className="flex h-7 w-7 items-center justify-center rounded-lg bg-indigo-600 text-xs font-bold text-white"
            >
              {initial}
            </span>
            <span className="hidden text-sm font-semibold tracking-tight text-slate-100 min-[420px]:inline">
              {name}
            </span>
          </a>
          <nav className="hidden items-center gap-6 text-sm text-slate-400 lg:flex" aria-label="Primary">
            {nav.map(([href, label]) => (
              <a key={href} href={href} className="transition hover:text-slate-100">
                {label}
              </a>
            ))}
          </nav>
          <div className="flex items-center gap-2">
            <a
              href="#recruiter"
              className="inline-flex items-center gap-1.5 rounded-full border border-admin-line px-3 py-2 text-sm font-semibold text-slate-200 transition hover:border-emerald-500/40 hover:text-emerald-300 sm:px-4"
              aria-label="Recruiter mode"
              title="Recruiter mode"
            >
              <Briefcase size={15} aria-hidden />
              <span className="hidden min-[640px]:inline">Recruiter</span>
            </a>
            <a
              href={`/u/${data.username}/resume`}
              className="hidden rounded-full border border-admin-line px-4 py-2 text-sm font-semibold text-slate-200 transition hover:border-slate-500 hover:text-white min-[420px]:inline-block"
            >
              Resume
            </a>
            <AskAi username={data.username} ownerName={name} />
            <a
              href="#contact"
              className="rounded-full bg-slate-100 px-4 py-2 text-sm font-semibold text-slate-950 transition hover:bg-white"
            >
              Contact
            </a>
          </div>
        </div>
        {/* Legacy status strip */}
        <div className="border-t border-admin-line bg-admin-panel">
          <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-2 px-4 py-1.5 text-xs text-slate-400 sm:px-6">
            <span className="flex items-center gap-2">
              <span className="relative flex h-2 w-2" aria-hidden>
                <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-emerald-400 opacity-75" />
                <span className="relative inline-flex h-2 w-2 rounded-full bg-emerald-500" />
              </span>
              <span className="font-medium text-slate-200">
                {data.profile.availableForHire
                  ? "Available for hire"
                  : `@${data.username}`}
              </span>
            </span>
            {data.profile.location && <span>{data.profile.location}</span>}
          </div>
        </div>
      </header>

      <main
        id="main-content"
        tabIndex={-1}
        className="mx-auto w-full max-w-6xl animate-fade-up px-4 pb-20 pt-10 sm:px-6 sm:pt-14"
      >
        <script
          type="application/ld+json"
          // JSON.stringify output is escaped for "</script>" sequences that
          // could appear in user-entered text.
          dangerouslySetInnerHTML={{
            __html: JSON.stringify(personJsonLd(data)).replace(/</g, "\\u003c"),
          }}
        />
        <RecruiterMode
          brief={{
            username: data.username,
            name,
            headline: data.profile.headline,
            bio: data.profile.bio,
            skills: data.skills.slice(0, 12).map((skill) => skill.name),
            education:
              data.education.length > 0
                ? [data.education[0].degree, data.education[0].field, data.education[0].institution]
                    .filter(Boolean)
                    .join(" · ")
                : null,
            availability: data.profile.availableForHire
              ? "Available for hire — open to roles and projects."
              : null,
            location: data.profile.location,
            email: data.profile.email,
            topProjects: data.projects.slice(0, 3).map((project) => project.title),
            roles: data.experiences.slice(0, 3).map((job) => `${job.role} · ${job.company}`),
            counts: [
              ["Projects", data.projects.length],
              ["Skills", data.skills.length],
              ["Roles", data.experiences.length],
            ],
          }}
        />
        <div id="overview" className="scroll-mt-24">
          <TemplateRenderer data={data} />
        </div>
      </main>

      <footer className="border-t border-admin-line">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-3 px-4 py-8 text-sm text-slate-500 sm:px-6">
          <span>
            {name} · <span className="font-mono">/u/{data.username}</span>
          </span>
          <a href="/" className="transition hover:text-slate-200">
            Powered by Shilp
          </a>
        </div>
      </footer>
    </div>
  );
}
