import type { Metadata } from "next";
import Link from "next/link";
import { PremiumCta, SiteFooter, SiteHeader } from "@/components/ui";

/**
 * Landing: cloned raviranjan-os admin + public panel, multiuser.
 * Phase 15 adds honest Free/Premium pricing (user: "make premium
 * that through user pay me") — checkout lives in the dashboard
 * Premium tab and only charges when a provider is configured.
 */
export const metadata: Metadata = {
  title: { absolute: "Shilp — Your developer portfolio, under your username" },
  description:
    "Shilp turns your admin panel into a public developer portfolio at /u/your-username — projects, experience, writing, an auto-generated resume and an Ask-AI assistant.",
  alternates: { canonical: "/" },
  openGraph: {
    type: "website",
    siteName: "Shilp",
    title: "Shilp — Your developer portfolio, under your username",
    description:
      "Fill in your admin panel and publish your public portfolio page at /u/your-username.",
    url: "/",
    locale: "en_US",
  },
  twitter: {
    card: "summary",
    title: "Shilp — Your developer portfolio, under your username",
    description:
      "Fill in your admin panel and publish your public portfolio page at /u/your-username.",
  },
};

// Static structured data (no user content): WebSite + the free/premium
// offers exactly as shown in the pricing section below.
const landingJsonLd = {
  "@context": "https://schema.org",
  "@type": "WebSite",
  name: "Shilp",
  description:
    "Multi-user developer portfolio platform: admin panel plus a public page at /u/{username}.",
  potentialAction: {
    "@type": "RegisterAction",
    target: "/signup",
  },
};

export default function LandingPage() {
  return (
    <>
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{
          __html: JSON.stringify(landingJsonLd).replace(/</g, "\\u003c"),
        }}
      />
      <SiteHeader />
      <main id="main-content" tabIndex={-1}>
        <section className="mx-auto flex w-full max-w-4xl animate-fade-up flex-col items-center px-5 pb-20 pt-20 text-center sm:pt-28">
          <p className="eyebrow">Shilp</p>
          <h1 className="mt-5 font-heading text-4xl font-bold leading-[1.05] tracking-tight sm:text-6xl">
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
          className="mx-auto grid w-full max-w-4xl gap-5 px-5 pb-24 sm:grid-cols-2"
        >
          <div className="card p-7 text-left">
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
          <div className="card relative border-amber-400/50 p-7 text-left ring-1 ring-amber-400/30">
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
            <PremiumCta />
          </div>
        </section>
      </main>
      <SiteFooter />
    </>
  );
}
