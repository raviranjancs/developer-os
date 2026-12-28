"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { meApi, type Me } from "@/lib/api";
import { Alert, PageHeading, Spinner } from "@/components/ui";

/**
 * Legacy admin-panel Activity Stream, kept simple: real counts of the
 * signed-in user's own content. No external telemetry is invented —
 * connected-platform stats sync per user from the Integration Hub.
 */
export default function Page() {
  const [me, setMe] = useState<Me | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    meApi
      .get()
      .then(setMe)
      .catch((e: unknown) =>
        setError(e instanceof Error ? e.message : "Could not load your activity."),
      );
  }, []);

  if (error) return <Alert kind="error">{error}</Alert>;
  if (!me) return <Spinner label="Loading activity…" />;

  const rows: [string, number, string][] = [
    ["Projects", me.counts.projects, "/dashboard/showcase#projects"],
    ["Technical Writing", me.counts.articles ?? 0, "/dashboard/writing"],
    ["Engineering Lab", me.counts.labExperiments ?? 0, "/dashboard/lab"],
    ["Research Papers", me.counts.research ?? 0, "/dashboard/research"],
    ["DSA Problems", me.counts.dsaProblems ?? 0, "/dashboard/dsa"],
    ["Contribution Stories", me.counts.stories ?? 0, "/dashboard/stories"],
    ["Skills", me.counts.skills, "/dashboard/skills"],
    ["Achievements & Certs", me.counts.achievements + me.counts.certifications, "/dashboard/achievements"],
  ];

  return (
    <div className="space-y-8">
      <PageHeading
        eyebrow="Admin Panel"
        title="Activity Stream"
        description="Your content across every section of the admin panel."
      />
      <section className="card divide-y divide-line" aria-label="Content activity">
        {rows.map(([label, value, href]) => (
          <Link
            key={label}
            href={href}
            className="flex items-center justify-between px-5 py-3.5 text-sm transition-colors hover:bg-raised/40"
          >
            <span className="font-medium">{label}</span>
            <span className="font-mono text-muted">{value}</span>
          </Link>
        ))}
      </section>
      <p className="text-xs text-faint">
        Connected-platform activity (GitHub / LeetCode / GeeksforGeeks) is
        linked from the{" "}
        <Link href="/dashboard/integrations" className="text-accent hover:underline">
          Integration Hub
        </Link>
         — connect a username there, click Sync Now, then re-publish to show stat cards on your public page.
      </p>
    </div>
  );
}
