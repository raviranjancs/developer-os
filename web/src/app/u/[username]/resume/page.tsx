import type { Metadata } from "next";
import { brand } from "@/lib/brand";
import { notFound } from "next/navigation";
import { ResumeActions } from "@/components/resume-actions";
import { ResumeSheet } from "@/components/resume-sheet";
import { SITE_URL, fetchPublicPortfolio, truncate } from "@/lib/public-portfolio";
import { ThemeToggle } from "@/components/theme";
import { isNoindexUsername } from "@/lib/test-accounts";
import { jsonLdScriptContent } from "@/lib/safe-url";
import { normalizeResumePreferences } from "@/lib/resume-preferences";

/**
 * Phase 17 — public auto-generated resume at /u/{username}/resume,
 * like the legacy raviranjan-os Resume modal: the same sheet the owner
 * sees in the dashboard Resume tab, generated only from the published
 * snapshot (draft edits stay private until re-publish). Print / Save
 * as PDF isolates the sheet on a clean A4 page.
 */

interface PageProps {
  params: Promise<{ username: string }>;
}

export const revalidate = 60;

export async function generateMetadata({ params }: PageProps): Promise<Metadata> {
  const { username } = await params;
  let data = null;
  try {
    data = await fetchPublicPortfolio(username);
  } catch {
    data = null;
  }
  if (!data) {
    return {
      title: "Resume not found",
      description: "This resume does not exist or is not published.",
      robots: { index: false, follow: false },
    };
  }
  const name =
    data.resume?.fullName?.trim() || data.profile.fullName?.trim() || data.username;
  const headline = data.resume?.headline?.trim() || data.profile.headline?.trim();
  const title = `${name} — Resume | ${brand.name}`;
  const description = truncate(
    headline
      ? `${name}, ${headline}. Auto-generated resume: experience, projects, skills, education.`
      : `${name} — auto-generated resume: experience, projects, skills, education.`,
    160,
  );
  const canonical = `/u/${encodeURIComponent(data.username)}/resume`;
  const avatar =
    data.profile.avatarUrl && /^https?:\/\//i.test(data.profile.avatarUrl)
      ? data.profile.avatarUrl
      : undefined;
  return {
    title: { absolute: title },
    description,
    authors: [{ name, url: `/u/${encodeURIComponent(data.username)}` }],
    alternates: { canonical },
    robots: isNoindexUsername(data.username)
      ? { index: false, follow: false }
      : { index: true, follow: true },
    openGraph: {
      type: "profile",
      title,
      description,
      url: canonical,
      siteName: `${brand.name}`,
      locale: "en_US",
      username: data.username,
      ...(avatar ? { images: [{ url: avatar, alt: `Portrait of ${name}` }] } : {}),
    },
    twitter: {
      card: avatar ? "summary_large_image" : "summary",
      title,
      description,
      ...(avatar ? { images: [avatar] } : {}),
    },
  };
}

export default async function PublicResumePage({ params }: PageProps) {
  const { username } = await params;
  const data = await fetchPublicPortfolio(username);
  if (!data) notFound();

  const externalResumeUrl =
    data.profile.resumeUrl && /^https?:\/\//i.test(data.profile.resumeUrl.trim())
      ? data.profile.resumeUrl.trim()
      : null;

  const resumeName =
    data.resume?.fullName?.trim() || data.profile.fullName?.trim() || data.username;
  const resumeHeadline = data.resume?.headline?.trim() || data.profile.headline?.trim();
  // ProfilePage/Person structured data; user text is unicode-escaped
  // below so it can never break out of the <script> element.
  const resumeJsonLd = {
    "@context": "https://schema.org",
    "@type": "ProfilePage",
    url: `${SITE_URL}/u/${encodeURIComponent(data.username)}/resume`,
    mainEntity: {
      "@type": "Person",
      name: resumeName,
      ...(resumeHeadline ? { jobTitle: resumeHeadline } : {}),
      url: `${SITE_URL}/u/${encodeURIComponent(data.username)}`,
      ...(data.profile.avatarUrl && /^https?:\/\//i.test(data.profile.avatarUrl)
        ? { image: data.profile.avatarUrl }
        : {}),
      ...(data.skills.length > 0
        ? { knowsAbout: data.skills.map((s) => s.name).filter(Boolean).slice(0, 20) }
        : {}),
    },
  };

  return (
    <div className="public-shell min-h-screen font-sans">
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{
          __html: jsonLdScriptContent(resumeJsonLd),
        }}
      />
      <main
        id="main-content"
        tabIndex={-1}
        className="mx-auto w-full max-w-4xl animate-fade-up px-4 pb-20 pt-8 sm:px-6 sm:pt-12"
      >
        <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
          <p className="min-w-0 break-all font-mono text-xs uppercase tracking-wider text-faint print:hidden">
            @{data.username} · Resume
          </p>
          <div className="flex items-center gap-2 print:hidden">
            <ThemeToggle />
            <ResumeActions
              username={data.username}
              externalResumeUrl={externalResumeUrl}
            />
          </div>
        </div>
        {/* Phase 8A: honour the saved template/layout captured in the
            snapshot at publish time; snapshots published before Phase
            8A carry none and render the classic default. */}
        {(() => {
          const prefs = normalizeResumePreferences(data.resumePreferences);
          return (
            <ResumeSheet
              data={data}
              template={prefs.template}
              order={prefs.sectionOrder}
              hidden={new Set(prefs.hiddenSections)}
            />
          );
        })()}
        <p className="mt-6 break-words text-center text-xs text-faint print:hidden">
          Auto-generated from @{data.username}&rsquo;s published portfolio ·{" "}
          <a href="/" className="transition hover:text-accent">
            Powered by {brand.name}
          </a>
        </p>
      </main>
    </div>
  );
}
