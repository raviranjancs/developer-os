import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { ResumeActions } from "@/components/resume-actions";
import { ResumeSheet } from "@/components/resume-sheet";
import { fetchPublicPortfolio, truncate } from "@/lib/public-portfolio";
import { ThemeToggle } from "@/components/theme";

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
  return {
    title: { absolute: `${name} — Resume | Shilp` },
    description: truncate(
      headline
        ? `${name}, ${headline}. Auto-generated resume: experience, projects, skills, education.`
        : `${name} — auto-generated resume: experience, projects, skills, education.`,
      160,
    ),
    alternates: { canonical: `/u/${data.username}/resume` },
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

  return (
    <div className="public-shell min-h-screen font-sans">
      <main
        id="main-content"
        tabIndex={-1}
        className="mx-auto w-full max-w-4xl animate-fade-up px-4 pb-20 pt-8 sm:px-6 sm:pt-12"
      >
        <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
          <p className="font-mono text-xs uppercase tracking-wider text-faint print:hidden">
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
        <ResumeSheet data={data} />
        <p className="mt-6 text-center text-xs text-faint print:hidden">
          Auto-generated from @{data.username}&rsquo;s published portfolio ·{" "}
          <a href="/" className="transition hover:text-accent">
            Powered by Shilp
          </a>
        </p>
      </main>
    </div>
  );
}
