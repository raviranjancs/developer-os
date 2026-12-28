import Link from "next/link";
import { SiteFooter, SiteHeader } from "@/components/ui";

/**
 * Landing: cloned raviranjan-os admin + public panel, multiuser.
 * Phase 15 adds honest Free/Premium pricing (user: "make premium
 * that through user pay me") — checkout lives in the dashboard
 * Premium tab and only charges when a provider is configured.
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
        <section
          aria-label="Pricing"
          className="mx-auto grid w-full max-w-3xl gap-4 px-5 pb-24 sm:grid-cols-2"
        >
          <div className="rounded-2xl border border-line bg-surface p-6 text-left">
            <h2 className="font-heading text-lg font-semibold">Free</h2>
            <p className="mt-1 text-3xl font-bold">
              ₹0<span className="text-sm font-normal text-muted"> / forever</span>
            </p>
            <ul className="mt-4 space-y-2 text-sm text-muted">
              <li>Full portfolio admin panel</li>
              <li>Public page at /u/username</li>
              <li>Notifications, inbox, analytics</li>
              <li>Ask AI agent on your public page</li>
            </ul>
            <Link href="/signup" className="btn-ghost mt-6 inline-block px-5 py-2.5">
              Start free
            </Link>
          </div>
          <div className="rounded-2xl border border-amber-400/40 bg-surface p-6 text-left">
            <h2 className="font-heading text-lg font-semibold">Premium</h2>
            <p className="mt-1 text-3xl font-bold">
              ₹199<span className="text-sm font-normal text-muted"> / month</span>
            </p>
            <ul className="mt-4 space-y-2 text-sm text-muted">
              <li>Everything in Free</li>
              <li>Higher AI generation limits (1,000/month)</li>
              <li>Growth, Customers &amp; Tasks modules at launch</li>
              <li>Support Shilp development</li>
            </ul>
            <Link href="/signup" className="btn-primary mt-6 inline-block px-5 py-2.5">
              Go Premium
            </Link>
          </div>
        </section>
      </main>
      <SiteFooter />
    </>
  );
}
