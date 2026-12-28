import Link from "next/link";
import { brand } from "@/lib/brand";
import { ArrowRight } from "lucide-react";
import { SiteFooter, SiteHeader } from "@/components/ui";

export default function ShowcaseNotFound() {
  return (
    <>
      <SiteHeader />
      <main id="main-content" tabIndex={-1} className="mx-auto w-full max-w-3xl px-5 py-24 text-center sm:py-32">
        <p className="eyebrow">404 · Showcase</p>
        <h1 className="mt-4 font-serif text-5xl leading-tight tracking-tight sm:text-6xl">
          No page lives at <em className="italic text-accent">this address.</em>
        </h1>
        <p className="mx-auto mt-5 max-w-md text-base leading-relaxed text-muted">
          The username may be mistyped, or its owner has not published their
          Showcase yet. Drafts stay private until their owner publishes them.
        </p>
        <div className="mt-9 flex flex-wrap justify-center gap-3">
          <Link href="/" className="btn-primary px-6 py-3">
            Explore {brand.name} <ArrowRight size={16} aria-hidden />
          </Link>
          <Link href="/signup" className="btn-ghost px-6 py-3">
            Claim your username
          </Link>
        </div>
      </main>
      <SiteFooter />
    </>
  );
}
