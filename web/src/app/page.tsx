import Link from "next/link";
import { SiteFooter, SiteHeader } from "@/components/ui";

/**
 * Phase 12 landing: simple page, Login / Sign up only. No module,
 * template or pricing marketing — the product is the cloned
 * raviranjan-os admin panel + public panel, made multiuser: sign up,
 * fill your admin panel, publish at /u/{username}.
 */
export default function LandingPage() {
  return (
    <>
      <SiteHeader />
      <main id="main-content" tabIndex={-1}>
        <section className="mx-auto flex w-full max-w-3xl flex-col items-center px-5 pb-24 pt-20 text-center sm:pt-28">
          <p className="eyebrow">Shilp</p>
          <h1 className="mt-4 font-heading text-4xl font-bold tracking-tight sm:text-5xl">
            Your developer portfolio, under your username.
          </h1>
          <p className="mt-5 max-w-xl text-base leading-relaxed text-muted">
            Sign up, fill in your admin panel — profile, projects, experience,
            writing, lab, research and more — and publish your public page at{" "}
            <span className="font-mono text-ink">/u/your-username</span>.
          </p>
          <div className="mt-9 flex flex-wrap items-center justify-center gap-3">
            <Link href="/signup" className="btn-primary px-6 py-3">
              Sign up
            </Link>
            <Link href="/login" className="btn-ghost px-6 py-3">
              Log in
            </Link>
          </div>
        </section>
      </main>
      <SiteFooter />
    </>
  );
}
