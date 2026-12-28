"use client";

import Link from "next/link";
import { brand } from "@/lib/brand";
import { RotateCcw } from "lucide-react";
import { SiteFooter, SiteHeader } from "@/components/ui";

export default function ShowcaseError({ reset }: { reset: () => void }) {
  return (
    <>
      <SiteHeader />
      <main id="main-content" tabIndex={-1} className="mx-auto w-full max-w-3xl px-5 py-24 text-center sm:py-32">
        <p className="eyebrow">Showcase</p>
        <h1 className="mt-4 font-serif text-5xl leading-tight tracking-tight sm:text-6xl">
          This page could not be <em className="italic text-accent">loaded.</em>
        </h1>
        <p className="mx-auto mt-5 max-w-md text-base leading-relaxed text-muted">
          Something went wrong reaching the {brand.name} API. The Showcase itself is
          safe — try again in a moment.
        </p>
        <div className="mt-9 flex flex-wrap justify-center gap-3">
          <button type="button" onClick={reset} className="btn-primary px-6 py-3">
            <RotateCcw size={16} aria-hidden /> Try again
          </button>
          <Link href="/" className="btn-ghost px-6 py-3">
            Back to {brand.name}
          </Link>
        </div>
      </main>
      <SiteFooter />
    </>
  );
}
