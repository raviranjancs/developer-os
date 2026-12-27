"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { ArrowLeft, Eye } from "lucide-react";
import { portfolioApi, type PublicPortfolio } from "@/lib/api";
import { Alert, PageHeading, Spinner } from "@/components/ui";
import { HomepageSectionsEditor } from "@/components/homepage-sections-editor";
import { PublishControls } from "@/components/publish-controls";
import { TemplateRenderer } from "@/components/templates";

/**
 * Phase 13 — legacy Homepage Builder: section order/visibility
 * editor, publish controls, and the draft preview (the one clone
 * public-panel design with the unpublished preview payload, so what
 * you see is what publishes).
 */
export default function DashboardPreviewPage() {
  const [data, setData] = useState<PublicPortfolio | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    portfolioApi
      .preview()
      .then(setData)
      .catch((e: unknown) =>
        setError(e instanceof Error ? e.message : "Could not load your draft preview."),
      );
  }, []);

  return (
    <div className="space-y-8">
      <PageHeading
        eyebrow="Admin Panel"
        title="Homepage Builder"
        description="Arrange the sections of your public page, preview the draft, then publish."
      />
      <HomepageSectionsEditor />
      <PublishControls />
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-accent/40 bg-accent-soft px-5 py-4">
        <div className="flex items-start gap-3">
          <Eye size={18} className="mt-0.5 shrink-0 text-accent" aria-hidden />
          <div className="text-sm leading-relaxed">
            <p className="font-semibold">Draft preview</p>
            <p className="mt-0.5 text-muted">
              This is your unpublished draft, rendered exactly as visitors will
              see it. Nothing here is public until you publish.
            </p>
          </div>
        </div>
        <Link href="/dashboard/showcase" className="btn-ghost shrink-0 px-3.5 py-2">
          <ArrowLeft size={15} aria-hidden /> Back to Profile & Bio
        </Link>
      </div>

      {error ? (
        <Alert kind="error">{error}</Alert>
      ) : !data ? (
        <Spinner label="Loading your draft preview…" />
      ) : (
        <TemplateRenderer data={data} preview />
      )}
    </div>
  );
}
