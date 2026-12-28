import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { TemplateRenderer } from "@/components/templates";
import {
  SITE_URL,
  fetchPublicPortfolio,
  truncate,
} from "@/lib/public-portfolio";
import type { PublicPortfolio } from "@/lib/api";
import { LazyAskAi, LazyRecruiterMode } from "./lazy-public-widgets";
import { Briefcase } from "lucide-react";
import { ThemeToggle } from "@/components/theme";
import { isNoindexUsername } from "@/lib/test-accounts";
import { fetchPublicActivity } from "@/lib/activity";
import { PublicSearch, type SearchItem } from "./public-search";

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
  return `/u/${encodeURIComponent(data.username)}`;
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

  const keywords = data.skills
    .map((skill) => skill.name?.trim())
    .filter((skill): skill is string => Boolean(skill))
    .slice(0, 12);
  return {
    // Absolute: the root layout's "%s · Shilp" template must not append a
    // second "| Shilp" to the title format above.
    title: { absolute: title },
    description: desc,
    ...(keywords.length > 0 ? { keywords } : {}),
    authors: [{ name, url: canonical }],
    creator: name,
    alternates: { canonical },
    robots: isNoindexUsername(data.username)
      ? { index: false, follow: false }
      : { index: true, follow: true },
    openGraph: {
      type: "profile",
      title,
      description: desc,
      url: canonical,
      siteName: "Shilp",
      locale: "en_US",
      username: data.username,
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
    ...(data.skills.length > 0
      ? { knowsAbout: data.skills.map((s) => s.name).filter(Boolean).slice(0, 20) }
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
  const activity = await fetchPublicActivity(data.username);

  const name = displayName(data);
  const initial = name.trim().charAt(0).toUpperCase() || "?";
  const searchItems: SearchItem[] = [
    { label: "Overview", hint: "Section", href: "#overview" },
    { label: "Projects", hint: "Section", href: "#projects" },
    { label: "Activity", hint: "Section", href: "#activity" },
    { label: "Experience", hint: "Section", href: "#experience" },
    { label: "Coding / DSA", hint: "Section", href: "#coding" },
    { label: "Research", hint: "Section", href: "#research" },
    { label: "Contact", hint: "Section", href: "#contact" },
    ...data.projects.map((pr) => ({ label: pr.title, hint: "Project", href: "#projects" })),
    ...data.skills.map((sk) => ({ label: sk.name, hint: "Skill", href: "#activity" })),
    ...data.experiences.map((e) => ({ label: `${e.role} · ${e.company}`, hint: "Experience", href: "#experience" })),
  ];
  const nav = [
    ["#projects", "Projects"],
    ["#activity", "Activity"],
    ["#experience", "Experience"],
    ["#coding", "Coding"],
    ["#research", "Research"],
  ] as const;

  return (
    <div className="public-shell min-h-screen font-sans">
      {/* Legacy public-panel sticky nav */}
      <header className="sticky top-0 z-40 border-b border-line bg-bg/85 shadow-card backdrop-blur-xl">
        <div className="mx-auto flex h-16 max-w-7xl items-center justify-between gap-3 px-4 sm:px-6">
          <a href="#overview" className="flex min-w-0 items-center gap-2.5" aria-label={`${name} home`}>
            <span
              aria-hidden
              className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-accent text-xs font-bold text-white"
            >
              {initial}
            </span>
            <span className="hidden max-w-40 truncate text-sm font-semibold tracking-tight text-ink min-[420px]:inline sm:max-w-56">
              {name}
            </span>
          </a>
          <nav className="hidden items-center gap-6 text-sm text-muted lg:flex" aria-label="Primary">
            {nav.map(([href, label]) => (
              <a key={href} href={href} className="transition hover:text-ink">
                {label}
              </a>
            ))}
          </nav>
          <div className="flex shrink-0 items-center gap-2">
            <a
              href="#recruiter"
              className="inline-flex items-center gap-1.5 rounded-full border border-line px-3 py-2 text-sm font-semibold text-ink transition hover:border-success/40 hover:text-success sm:px-4"
              aria-label="Recruiter mode"
              title="Recruiter mode"
            >
              <Briefcase size={15} aria-hidden />
              <span className="hidden min-[640px]:inline">Recruiter</span>
            </a>
            <a
              href={`/u/${encodeURIComponent(data.username)}/resume`}
              className="hidden rounded-full border border-line px-4 py-2 text-sm font-semibold text-ink transition hover:border-accent/50 hover:text-accent min-[420px]:inline-block"
            >
              Resume
            </a>
            <PublicSearch items={searchItems} />
            <ThemeToggle />
            <LazyAskAi username={data.username} ownerName={name} />
            <a
              href="#contact"
              className="rounded-full bg-ink px-4 py-2 text-sm font-semibold text-bg shadow-sm transition hover:-translate-y-px hover:opacity-90"
            >
              Contact
            </a>
          </div>
        </div>
        {/* Legacy status strip */}
        <div className="border-t border-line bg-surface">
          <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-2 px-4 py-1.5 text-xs text-muted sm:px-6">
            <span className="flex items-center gap-2">
              <span className="relative flex h-2 w-2" aria-hidden>
                <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-success opacity-75" />
                <span className="relative inline-flex h-2 w-2 rounded-full bg-success" />
              </span>
              <span className="min-w-0 break-words font-medium text-ink">
                @{data.username}
              </span>
            </span>
            {data.profile.location && <span className="min-w-0 break-words">{data.profile.location}</span>}
          </div>
        </div>
      </header>

      {/* Side section dots — very wide screens only */}
      <nav aria-label="Sections" className="fixed right-5 top-1/2 z-30 hidden -translate-y-1/2 flex-col gap-3 min-[1600px]:flex">
        {[...nav, ["#contact", "Contact"] as const].map(([href, label]) => (
          <a key={href} href={href} title={label} aria-label={label} className="h-2.5 w-2.5 rounded-full border border-line bg-surface transition hover:scale-125 hover:bg-accent" />
        ))}
      </nav>
      <main
        id="main-content"
        tabIndex={-1}
        className="mx-auto w-full max-w-7xl px-4 pb-20 pt-4 sm:px-6 sm:pt-6"
      >
        <script
          type="application/ld+json"
          // The only dangerouslySetInnerHTML with user data in the app:
          // JSON-LD must be inline, so <, > and & are unicode-escaped —
          // user text can never break out of the <script> element.
          dangerouslySetInnerHTML={{
            __html: JSON.stringify(personJsonLd(data))
              .replace(/</g, "\\u003c")
              .replace(/>/g, "\\u003e")
              .replace(/&/g, "\\u0026")
              .replace(/\u2028/g, "\\u2028")
              .replace(/\u2029/g, "\\u2029"),
          }}
        />
        <LazyRecruiterMode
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
          <TemplateRenderer data={data} activity={activity} />
        </div>
      </main>

      <footer className="border-t border-line">
        <div className="mx-auto grid max-w-7xl gap-8 px-4 py-10 text-sm sm:grid-cols-2 sm:px-6 lg:grid-cols-4">
          <div className="min-w-0">
            <p className="font-semibold text-ink">{name}</p>
            <p className="mt-1 break-all font-mono text-xs text-faint">/u/{data.username}</p>
            <a href="/" className="mt-3 inline-block text-faint transition hover:text-ink">Powered by Shilp</a>
          </div>
          <nav aria-label="Explore">
            <p className="font-mono text-[11px] uppercase tracking-[0.2em] text-faint">Explore</p>
            <ul className="mt-3 space-y-2 text-muted">
              {nav.map(([href, label]) => (<li key={href}><a href={href} className="transition hover:text-ink">{label}</a></li>))}
            </ul>
          </nav>
          <nav aria-label="Work">
            <p className="font-mono text-[11px] uppercase tracking-[0.2em] text-faint">Work</p>
            <ul className="mt-3 space-y-2 text-muted">
              <li><a href="#projects" className="transition hover:text-ink">Projects</a></li>
              <li><a href={`/u/${encodeURIComponent(data.username)}/resume`} className="transition hover:text-ink">Resume</a></li>
              <li><a href="#recruiter" className="transition hover:text-ink">Recruiter brief</a></li>
              <li><a href="#contact" className="transition hover:text-ink">Contact</a></li>
            </ul>
          </nav>
          <nav aria-label="Elsewhere">
            <p className="font-mono text-[11px] uppercase tracking-[0.2em] text-faint">Elsewhere</p>
            <ul className="mt-3 space-y-2 text-muted">
              {data.socialLinks.filter((l) => /^https?:\/\//i.test(l.url)).map((l) => (
                <li key={l.url}><a href={l.url} target="_blank" rel="noopener noreferrer" className="break-all transition hover:text-ink">{l.platform} ↗</a></li>
              ))}
              {data.socialLinks.length === 0 && <li className="text-faint">No links published.</li>}
            </ul>
          </nav>
        </div>
      </footer>
    </div>
  );
}
