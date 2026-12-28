"use client";

import Link from "next/link";
import { ArrowLeft, ExternalLink, Printer } from "lucide-react";

/** Toolbar for the public resume page (hidden when printing). */
export function ResumeActions({
  username,
  externalResumeUrl,
}: {
  username: string;
  externalResumeUrl: string | null;
}) {
  return (
    <div className="flex flex-wrap items-center gap-3 print:hidden">
      <Link
        href={`/u/${username}`}
        className="inline-flex items-center gap-1.5 rounded-full border border-admin-line px-4 py-2 text-sm font-semibold text-slate-200 transition hover:border-slate-500 hover:text-white"
      >
        <ArrowLeft size={15} aria-hidden /> Back to portfolio
      </Link>
      <button
        type="button"
        onClick={() => window.print()}
        className="inline-flex items-center gap-1.5 rounded-full bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-glow transition hover:bg-indigo-500"
      >
        <Printer size={15} aria-hidden /> Download PDF
      </button>
      {externalResumeUrl && (
        <a
          href={externalResumeUrl}
          target="_blank"
          rel="noopener noreferrer"
          className="inline-flex items-center gap-1.5 rounded-full border border-admin-line px-4 py-2 text-sm font-semibold text-slate-200 transition hover:border-slate-500 hover:text-white"
        >
          <ExternalLink size={15} aria-hidden /> External resume PDF
        </a>
      )}
    </div>
  );
}
