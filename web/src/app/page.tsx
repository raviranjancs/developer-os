import type { Metadata } from "next";
import { brand } from "@/lib/brand";
import Link from "next/link";
import { PremiumCta, SiteFooter, SiteHeader } from "@/components/ui";
import { jsonLdScriptContent } from "@/lib/safe-url";

/**
 * Landing: cloned raviranjan-os admin + public panel, multiuser.
 * Phase 15 adds honest Free/Premium pricing (user: "make premium
 * that through user pay me") — checkout lives in the dashboard
 * Premium tab and only charges when a provider is configured.
 */
export const metadata: Metadata = {
  title: { absolute: `${brand.name} — Your developer portfolio, under your username` },
  description:
    `${brand.name} turns your admin panel into a public developer portfolio at /u/your-username — projects, experience, writing, an auto-generated resume and an Ask-AI assistant.`,
  alternates: { canonical: "/" },
  openGraph: {
    type: "website",
    siteName: `${brand.name}`,
    title: `${brand.name} — Your developer portfolio, under your username`,
    description:
      "Fill in your admin panel and publish your public portfolio page at /u/your-username.",
    url: "/",
    locale: "en_US",
  },
  twitter: {
    card: "summary",
    title: `${brand.name} — Your developer portfolio, under your username`,
    description:
      "Fill in your admin panel and publish your public portfolio page at /u/your-username.",
  },
};

// Static structured data (no user content): WebSite + the free/premium
// offers exactly as shown in the pricing section below.
const landingJsonLd = {
  "@context": "https://schema.org",
  "@type": "WebSite",
  name: `${brand.name}`,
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
          __html: jsonLdScriptContent(landingJsonLd),
        }}
      />
      <SiteHeader />
      <main id="main-content" tabIndex={-1}>
        <section className="mx-auto flex w-full max-w-4xl animate-fade-up flex-col items-center px-5 pb-20 pt-20 text-center sm:pt-28">
          <p className="eyebrow">{brand.name}</p>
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
            <Link href="/u/shilptest" className="btn-ghost px-6 py-3">
              View live example
            </Link>
          </div>
        </section>
        {/* Product preview: stylised frame of the real public-page
            sections (not a screenshot); the live example is linked. */}
        <section aria-label="Product preview" className="mx-auto w-full max-w-4xl px-5 pb-24">
          <div className="overflow-hidden rounded-xl border border-line bg-surface shadow-raised">
            <div className="flex items-center gap-2 border-b border-line px-4 py-3">
              <span aria-hidden className="h-2.5 w-2.5 rounded-full bg-line" />
              <span aria-hidden className="h-2.5 w-2.5 rounded-full bg-line" />
              <span aria-hidden className="h-2.5 w-2.5 rounded-full bg-line" />
              <span className="ml-2 truncate font-mono text-xs text-muted">/u/your-username</span>
            </div>
            <div className="grid gap-4 p-6 text-left sm:grid-cols-3">
              {[
                ["Hero", "Name, headline, bio, social links and availability."],
                ["Projects", "Featured work with category filters and links."],
                ["Experience", "Roles, internships, education and achievements."],
                ["Activity", "Counts from your published page."],
                ["Resume", "Auto-generated from your data, print or save as PDF."],
                ["Ask AI", "Visitors ask about your portfolio; answers stay on-topic."],
              ].map(([title, text]) => (
                <div key={title} className="rounded-xl border border-line bg-raised p-4">
                  <h2 className="font-heading text-sm font-semibold">{title}</h2>
                  <p className="mt-1 text-sm leading-relaxed text-muted">{text}</p>
                </div>
              ))}
            </div>
          </div>
          <p className="mt-3 text-center text-sm text-muted">
            Preview of a published {brand.name} page (illustration, not a screenshot).{" "}
            <Link href="/u/shilptest" className="font-medium text-accent hover:underline">
              Open the live example →
            </Link>
          </p>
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
              {/* Real default: backend app.ai.free-monthly-limit (SHILP_AI_FREE_MONTHLY, default 100 in application.yml / AiStudioService). Update together. */}
              <li>AI generation limit: 100/month</li>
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
              <li>Growth, Customers &amp; Tasks modules — Coming soon</li>
              <li>Support {brand.name} development</li>
            </ul>
            <PremiumCta />
          </div>
        </section>
      </main>
      <SiteFooter />
    </>
  );
}
