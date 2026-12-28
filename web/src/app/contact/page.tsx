import type { Metadata } from "next";
import { SiteFooter, SiteHeader } from "@/components/ui";

export const metadata: Metadata = { title: "Contact" };

/** Placeholder — owner to write the real contact text. No legal text invented. */
export default function Page() {
  return (
    <>
      <SiteHeader />
      <main id="main-content" tabIndex={-1} className="mx-auto w-full max-w-3xl px-5 py-20">
        <h1 className="font-heading text-3xl font-bold capitalize">contact</h1>
        <p className="mt-4 rounded-xl border border-dashed border-line bg-surface px-5 py-6 text-sm leading-relaxed text-muted">
          TODO (owner): write this page. This is a placeholder so the footer
          link works; no contact text has been published yet.
        </p>
      </main>
      <SiteFooter />
    </>
  );
}
