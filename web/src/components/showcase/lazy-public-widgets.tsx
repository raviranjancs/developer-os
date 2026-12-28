"use client";

import dynamic from "next/dynamic";
import { Sparkles } from "lucide-react";
import type { RecruiterBrief } from "./recruiter-mode";

/**
 * Phase 20 performance: Ask-AI drawer and Recruiter Mode are
 * interaction-only widgets, so their code is split out of the public
 * page's initial bundle and loaded on the client after first paint.
 * The Ask-AI placeholder is the same size as the real button so the
 * sticky nav does not shift when the chunk arrives.
 */
export const LazyAskAi = dynamic(
  () => import("./ask-ai").then((m) => m.AskAi),
  {
    ssr: false,
    loading: () => (
      <span
        aria-hidden
        className="inline-flex shrink-0 items-center gap-1.5 rounded-full border border-accent/40 bg-accent/10 px-4 py-2 text-sm font-semibold text-accent opacity-70"
      >
        <Sparkles size={15} aria-hidden /> Ask AI
      </span>
    ),
  },
);

export const LazyAskAiRail = dynamic(
  () => import("./ask-ai").then((m) => m.AskAi),
  {
    ssr: false,
    loading: () => (
      <span
        aria-hidden
        className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl text-muted opacity-70"
      >
        <Sparkles size={20} aria-hidden />
      </span>
    ),
  },
);

export const LazyRecruiterMode = dynamic(
  () => import("./recruiter-mode").then((m) => m.RecruiterMode),
  { ssr: false, loading: () => null },
);

export type { RecruiterBrief };
