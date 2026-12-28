"use client";

import Link from "next/link";
import { RotateCcw } from "lucide-react";

/** Route error boundary: a friendly retry instead of the raw
 *  "Application error: a client-side exception has occurred" screen. */
export default function BusinessError({ reset }: { reset: () => void }) {
  return (
    <main className="mx-auto w-full max-w-3xl px-4 py-16 text-center sm:px-6">
      <p className="eyebrow">Business</p>
      <h1 className="mt-3 text-3xl font-semibold tracking-tight">
        Business Portfolio could not be loaded.
      </h1>
      <p className="mx-auto mt-4 max-w-md text-sm leading-relaxed text-muted">
        Something went wrong loading this page. Your business data is safe —
        try again in a moment.
      </p>
      <div className="mt-8 flex flex-wrap justify-center gap-3">
        <button type="button" onClick={reset} className="btn-primary inline-flex items-center gap-1.5 px-5 py-2.5 text-sm">
          <RotateCcw size={15} aria-hidden /> Try again
        </button>
        <Link href="/dashboard" className="btn-ghost px-5 py-2.5 text-sm">
          Back to dashboard
        </Link>
      </div>
    </main>
  );
}
