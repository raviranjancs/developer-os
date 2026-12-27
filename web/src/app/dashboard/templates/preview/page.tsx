"use client";

import { Suspense, useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { ArrowLeft, Check, Eye, Loader2, Lock, RefreshCw } from "lucide-react";
import {
  ApiError,
  getTemplates,
  previewWithTemplate,
  selectTemplate,
  type PublicPortfolio,
  type TemplateDto,
} from "@/lib/api";
import {
  FALLBACK_TEMPLATES,
  isPremium,
  normalizeAccent,
  normalizeMode,
  pricingLabel,
  type AccentKey,
  type ModeKey,
} from "@/lib/templates";
import { Alert, Spinner } from "@/components/ui";
import { TemplateRenderer } from "@/components/templates";
import { ThemePicker } from "@/components/templates/theme-picker";

/**
 * Full-page template preview: the owner's own draft data rendered with
 * the requested template (premium preview allowed). Accent/mode can be
 * tried live; Apply is offered only for free/entitled templates —
 * premium without entitlement stays honestly locked (Phase 6).
 */
function TemplatePreviewInner() {
  const searchParams = useSearchParams();
  const templateKey = searchParams.get("template") ?? "showcase-default";

  const [data, setData] = useState<PublicPortfolio | null>(null);
  const [template, setTemplate] = useState<TemplateDto | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [accent, setAccent] = useState<AccentKey>(
    () => normalizeAccent(searchParams.get("accent")) ?? "ink",
  );
  const [mode, setMode] = useState<ModeKey>(() => normalizeMode(searchParams.get("mode")));
  const [applying, setApplying] = useState(false);
  const [success, setSuccess] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setError(null);
    setData(null);
    const [previewResult, listResult] = await Promise.allSettled([
      previewWithTemplate(templateKey),
      getTemplates(),
    ]);
    if (listResult.status === "fulfilled") {
      setTemplate(listResult.value.find((t) => t.key === templateKey) ?? null);
    } else {
      setTemplate(FALLBACK_TEMPLATES.find((t) => t.key === templateKey) ?? null);
    }
    if (previewResult.status === "fulfilled") {
      setData(previewResult.value);
      // Honour the payload's theme when the URL did not specify one.
      if (!searchParams.get("accent") && previewResult.value.themeOptions?.accent) {
        setAccent(normalizeAccent(previewResult.value.themeOptions.accent) ?? "ink");
      }
      if (!searchParams.get("mode") && previewResult.value.themeOptions?.mode) {
        setMode(normalizeMode(previewResult.value.themeOptions.mode));
      }
    } else {
      const err = previewResult.reason;
      setError(
        err instanceof Error
          ? err.message
          : "Could not load the template preview. Is the backend running?",
      );
    }
    // searchParams is stable for a given URL; templateKey drives reloads.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [templateKey]);

  useEffect(() => {
    void load();
  }, [load]);

  const locked = template !== null && isPremium(template) && !template.entitled;
  const templateName = template?.name ?? templateKey;

  async function apply() {
    setApplying(true);
    setSuccess(null);
    setActionError(null);
    try {
      const result = await selectTemplate(templateKey, { accent, mode });
      setTemplate(result.template);
      setSuccess(
        `${result.template.name} applied with the ${accent} accent. If your page is already published, re-publish from Showcase to make it live.`,
      );
    } catch (err) {
      if (
        err instanceof ApiError &&
        (err.code === "TEMPLATE_ENTITLEMENT_REQUIRED" || err.status === 403)
      ) {
        setActionError(
          `${templateName} is a premium template and your account does not have it yet. Purchasing arrives in Phase 6.`,
        );
      } else {
        setActionError(
          err instanceof Error ? err.message : "Could not apply that template. Please retry.",
        );
      }
    } finally {
      setApplying(false);
    }
  }

  return (
    <div className="space-y-6">
      {/* Slim preview banner */}
      <div className="rounded-xl border border-accent/40 bg-accent-soft px-5 py-4">
        <div className="flex flex-wrap items-center gap-x-4 gap-y-3">
          <div className="flex min-w-0 flex-1 items-start gap-3">
            <Eye size={18} className="mt-0.5 shrink-0 text-accent" aria-hidden />
            <div className="text-sm leading-relaxed">
              <p className="font-semibold">
                Previewing {templateName}
                {template && (
                  <span className="badge ml-2 border-accent/40 bg-surface text-accent">
                    {pricingLabel(template)}
                  </span>
                )}
              </p>
              <p className="mt-0.5 text-muted">
                Your draft data in this design. Nothing here is public, and the
                contact form stays off until you publish.
              </p>
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-2.5">
            <Link href="/dashboard/templates" className="btn-ghost px-3.5 py-2">
              <ArrowLeft size={15} aria-hidden /> Back to templates
            </Link>
            {locked ? (
              <span className="inline-flex items-center gap-1.5 rounded border border-line bg-surface px-3.5 py-2 text-sm font-medium text-muted">
                <Lock size={15} aria-hidden className="text-accent" />
                Premium — purchasing arrives in Phase 6
              </span>
            ) : (
              <button
                type="button"
                disabled={applying || !data}
                onClick={() => void apply()}
                className="btn-primary px-4 py-2"
              >
                {applying ? (
                  <Loader2 size={15} className="animate-spin" aria-hidden />
                ) : (
                  <Check size={15} aria-hidden />
                )}
                {applying ? "Applying…" : "Apply template"}
              </button>
            )}
          </div>
        </div>
        <div className="mt-4 border-t border-accent/20 pt-4">
          <ThemePicker
            compact
            accent={accent}
            mode={mode}
            onAccent={setAccent}
            onMode={setMode}
          />
        </div>
      </div>

      {success && <Alert kind="success">{success}</Alert>}
      {actionError && <Alert kind="error">{actionError}</Alert>}

      {error ? (
        <div className="space-y-3">
          <Alert kind="error">{error}</Alert>
          <button type="button" onClick={() => void load()} className="btn-ghost px-3.5 py-2">
            <RefreshCw size={15} aria-hidden /> Retry
          </button>
        </div>
      ) : !data ? (
        <Spinner label={`Loading ${templateName} preview…`} />
      ) : (
        <TemplateRenderer
          data={{ ...data, themeOptions: { accent, mode } }}
          preview
        />
      )}
    </div>
  );
}

export default function TemplatePreviewPage() {
  return (
    <Suspense fallback={<Spinner label="Loading template preview…" />}>
      <TemplatePreviewInner />
    </Suspense>
  );
}
