import Link from "next/link";
import {
  ArrowRight,
  BarChart3,
  Briefcase,
  Check,
  FileText,
  FlaskConical,
  Inbox,
  LayoutTemplate,
  PenLine,
  Radio,
  Sparkles,
  UserRound,
} from "lucide-react";
import { SiteFooter, SiteHeader } from "@/components/ui";
import { API_BASE, type TemplateDto } from "@/lib/api";
import { FALLBACK_TEMPLATES, isPremium, pricingLabel } from "@/lib/templates";

/**
 * Template catalogue for the landing section. Tries the published
 * templates API (ISR-cached); when the backend is unreachable — build
 * time included — falls back to the seeded catalogue so the section
 * always shows the real six templates with honest pricing.
 */
async function fetchTemplates(): Promise<TemplateDto[]> {
  try {
    const res = await fetch(`${API_BASE}/api/v1/templates`, {
      headers: { Accept: "application/json" },
      next: { revalidate: 300 },
      signal: AbortSignal.timeout(3000),
    });
    if (!res.ok) return FALLBACK_TEMPLATES;
    const body = (await res.json().catch(() => null)) as { data?: unknown } | null;
    const data = body && "data" in body ? body.data : null;
    if (!Array.isArray(data) || data.length === 0) return FALLBACK_TEMPLATES;
    return (data as TemplateDto[]).sort((a, b) => a.sortOrder - b.sortOrder);
  } catch {
    return FALLBACK_TEMPLATES;
  }
}

const modules = [
  {
    icon: Briefcase,
    name: "Showcase",
    status: "Available now",
    available: true,
    text: "Your portfolio: profile, projects, experience, education, skills, and achievements — entered once, published at /u/your-username.",
  },
  {
    icon: FileText,
    name: "Resume Studio",
    status: "Available now",
    available: true,
    text: "A print-ready resume generated from the same Showcase data, so it never drifts out of date.",
  },
  {
    icon: PenLine,
    name: "Writing",
    status: "Available now",
    available: true,
    text: "Long-form notes and case studies published alongside your work, under your username.",
  },
  {
    icon: FlaskConical,
    name: "Lab",
    status: "Available now",
    available: true,
    text: "Experiments, prototypes, and works in progress — proof of process, not just outcomes.",
  },
  {
    icon: Radio,
    name: "Signals",
    status: "Coming soon",
    text: "Short updates on what you are building and learning, without another social feed to feed.",
  },
  {
    icon: Inbox,
    name: "Inbox",
    status: "Available now",
    available: true,
    text: "Visitors message you from your public page; inquiries land in your dashboard inbox with spam flagging built in.",
  },
  {
    icon: Sparkles,
    name: "AI Studio",
    status: "Available now",
    available: true,
    text: "AI-generated suggestions for your bio, headline, project descriptions, skills, and SEO — plus a scored portfolio review. Suggestions only: nothing changes until you apply it, and you can bring your own provider key.",
  },
  {
    icon: LayoutTemplate,
    name: "Templates",
    status: "Available now",
    available: true,
    text: "Six designs for your public page — editorial, minimal, technical, professional — switchable without re-entering content, each with its own accent and mode.",
  },
  {
    icon: BarChart3,
    name: "Analytics",
    status: "Available now",
    available: true,
    text: "Views, unique visitors, and top referrers for your published page over 7, 30, or 90 days. No vanity metrics.",
  },
];

const steps = [
  {
    n: "01",
    title: "Claim your username",
    text: "Sign up and reserve the name your public page will live under. One account holds every module.",
  },
  {
    n: "02",
    title: "Fill in your dashboard",
    text: "Add your profile, projects, experience, education, skills, and achievements in the Showcase editor. This part is live today.",
  },
  {
    n: "03",
    title: "Publish at /u/username",
    text: "Preview your draft exactly as visitors will see it, then publish. Your page goes live at /u/your-username, and edits stay private until you re-publish.",
  },
];

export default async function LandingPage() {
  const templates = await fetchTemplates();
  const editorial =
    templates.find((t) => t.key === "editorial") ??
    FALLBACK_TEMPLATES.find((t) => t.key === "editorial");
  const technical =
    templates.find((t) => t.key === "technical-engineer") ??
    FALLBACK_TEMPLATES.find((t) => t.key === "technical-engineer");
  return (
    <>
      <SiteHeader />
      <main id="main-content" tabIndex={-1}>
        {/* ---------------------------------------------------------- hero */}
        <section className="mx-auto max-w-6xl px-5 pb-20 pt-16 sm:pt-24">
          <p className="eyebrow">Shilp · Showcase is open</p>
          <h1 className="mt-5 max-w-3xl font-serif text-5xl leading-[1.04] tracking-tight sm:text-7xl">
            Craft your <em className="italic text-accent">proof of work.</em>
          </h1>
          <p className="mt-6 max-w-2xl text-lg leading-relaxed text-muted">
            Resumes claim. Portfolios prove. Shilp gives you a dashboard to keep
            your projects, experience, and achievements current — and a public
            page at <span className="font-mono text-base text-ink">/u/your-username</span> to
            show them under your own name.
          </p>
          <div className="mt-9 flex flex-wrap items-center gap-3">
            <Link href="/signup" className="btn-primary px-6 py-3 text-base">
              Start your Showcase <ArrowRight size={17} aria-hidden />
            </Link>
            <Link href="/login" className="btn-ghost px-6 py-3 text-base">
              Log in
            </Link>
          </div>
          <p className="mt-5 font-mono text-[11px] uppercase tracking-wider text-faint">
            Free to start · Publish at /u/your-username
          </p>

          {/* Editorial specimen of a public page (illustrative, not live data) */}
          <div className="card mt-16 overflow-hidden">
            <div className="flex items-center justify-between border-b border-line px-5 py-3">
              <span className="font-mono text-xs text-muted">shilp · /u/your-username</span>
              <span className="badge">Six templates</span>
            </div>
            <div className="grid gap-0 md:grid-cols-[1fr_1.4fr]">
              <div className="border-b border-line px-6 py-8 md:border-b-0 md:border-r">
                <div className="flex h-14 w-14 items-center justify-center rounded-full bg-accent-soft text-accent">
                  <UserRound size={26} aria-hidden />
                </div>
                <p className="mt-5 font-serif text-3xl tracking-tight">Your Name</p>
                <p className="mt-1 text-sm text-muted">Your headline — what you build and for whom.</p>
                <p className="mt-4 font-mono text-[11px] uppercase tracking-wider text-faint">
                  Location · Available for hire
                </p>
              </div>
              <div className="px-6 py-8">
                <p className="eyebrow">Selected work</p>
                <ul className="mt-4 divide-y divide-line">
                  {["A project you shipped", "A system you designed", "An experiment you ran"].map(
                    (t, i) => (
                      <li key={t} className="flex items-baseline justify-between gap-4 py-3.5">
                        <span className="font-serif text-xl">{t}</span>
                        <span className="font-mono text-[11px] uppercase tracking-wider text-faint">
                          0{i + 1}
                        </span>
                      </li>
                    ),
                  )}
                </ul>
                <p className="mt-4 text-sm leading-relaxed text-muted">
                  Every entry comes straight from your dashboard — edit once,
                  and your page, resume, and writing stay in sync as modules ship.
                </p>
              </div>
            </div>
          </div>
        </section>

        {/* --------------------------------------------------- how it works */}
        <section id="how" className="border-y border-line bg-surface">
          <div className="mx-auto max-w-6xl px-5 py-16 sm:py-20">
            <p className="eyebrow">How it works</p>
            <h2 className="mt-3 max-w-xl font-serif text-4xl tracking-tight">
              Three steps, no page builder.
            </h2>
            <div className="mt-12 grid gap-10 md:grid-cols-3">
              {steps.map((s) => (
                <article key={s.n} className="border-t-2 border-ink pt-5">
                  <p className="font-mono text-xs tracking-wider text-accent">{s.n}</p>
                  <h3 className="mt-3 font-serif text-2xl tracking-tight">{s.title}</h3>
                  <p className="mt-2.5 text-sm leading-relaxed text-muted">{s.text}</p>
                </article>
              ))}
            </div>
          </div>
        </section>

        {/* -------------------------------------------------------- modules */}
        <section id="modules" className="mx-auto max-w-6xl px-5 py-16 sm:py-20">
          <p className="eyebrow">Modules</p>
          <h2 className="mt-3 max-w-2xl font-serif text-4xl tracking-tight">
            One account, a workshop of modules.
          </h2>
          <p className="mt-3 max-w-2xl leading-relaxed text-muted">
            Showcase, Inbox, Templates, and AI Studio are available now. The
            rest are on the roadmap — listed plainly, not as dead links, so
            you know exactly what you are signing up for today.
          </p>
          <div className="mt-12 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {modules.map((m) => (
              <article
                key={m.name}
                className={`rounded-xl border p-6 ${
                  m.available ? "border-accent/50 bg-surface shadow-card" : "border-line bg-surface/60"
                }`}
              >
                <div className="flex items-start justify-between gap-3">
                  <m.icon size={22} className={m.available ? "text-accent" : "text-faint"} aria-hidden />
                  <span className={`badge ${m.available ? "border-accent/40 text-accent" : ""}`}>
                    {m.status}
                  </span>
                </div>
                <h3 className="mt-4 font-serif text-2xl tracking-tight">{m.name}</h3>
                <p className="mt-2 text-sm leading-relaxed text-muted">{m.text}</p>
                {m.available && (
                  <Link
                    href="/signup"
                    className="mt-4 inline-flex items-center gap-1.5 text-sm font-semibold text-accent hover:underline"
                  >
                    {m.name === "Templates" ? "Browse templates" : "Start with Showcase"}{" "}
                    <ArrowRight size={15} aria-hidden />
                  </Link>
                )}
              </article>
            ))}
          </div>
        </section>

        {/* ------------------------------------------------------ templates */}
        <section id="templates" className="border-y border-line bg-surface">
          <div className="mx-auto max-w-6xl px-5 py-16 sm:py-20">
            <p className="eyebrow">Templates</p>
            <h2 className="mt-3 max-w-2xl font-serif text-4xl tracking-tight">
              Six designs. One set of content.
            </h2>
            <p className="mt-3 max-w-2xl leading-relaxed text-muted">
              Enter your work once, then dress it six ways — each template
              takes an accent colour and a light, dark, or auto mode.
              Preview any of them with your own data from the dashboard;
              premium designs unlock by buying or subscribing there.
            </p>
            <div className="mt-12 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {templates.map((t) => (
                <article key={t.key} className="card flex flex-col p-6">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="badge">{t.category}</span>
                    <span
                      className={`badge ${isPremium(t) ? "border-accent/40 bg-accent-soft text-accent" : ""}`}
                    >
                      {pricingLabel(t)}
                    </span>
                  </div>
                  <h3 className="mt-4 font-serif text-2xl tracking-tight">{t.name}</h3>
                  <p className="mt-2 flex-1 text-sm leading-relaxed text-muted">
                    {t.description}
                  </p>
                </article>
              ))}
              <article className="flex flex-col justify-center rounded-xl border border-accent/50 bg-bg p-6">
                <h3 className="font-serif text-2xl tracking-tight">
                  See them on your own work
                </h3>
                <p className="mt-2 text-sm leading-relaxed text-muted">
                  Three templates are free today. Sign up, fill in your
                  Showcase, and preview every design with your real content
                  before you publish.
                </p>
                <div className="mt-5 flex flex-wrap gap-2.5">
                  <Link href="/signup" className="btn-primary px-4 py-2.5">
                    Start free <ArrowRight size={15} aria-hidden />
                  </Link>
                  <Link href="/dashboard/templates" className="btn-ghost px-4 py-2.5">
                    Template gallery
                  </Link>
                </div>
              </article>
            </div>
            <ul className="mt-8 flex flex-wrap gap-x-8 gap-y-2.5 text-sm text-muted">
              {[
                "Accent colours: ink, teal, amber, crimson, forest, slate",
                "Light, dark, or follow your visitor's system",
                "Switch any time — re-publish and the new design is live",
              ].map((t) => (
                <li key={t} className="flex items-start gap-2.5">
                  <Check size={16} className="mt-0.5 shrink-0 text-accent" aria-hidden />
                  <span>{t}</span>
                </li>
              ))}
            </ul>
          </div>
        </section>

        {/* -------------------------------------------------------- pricing */}
        <section id="pricing" className="mx-auto max-w-6xl px-5 py-16 sm:py-20">
          <p className="eyebrow">Pricing</p>
          <h2 className="mt-3 font-serif text-4xl tracking-tight">Start free. Upgrade when it pays.</h2>
          <p className="mt-3 max-w-2xl leading-relaxed text-muted">
            The Showcase itself is free. Premium designs are optional: buy
            Editorial once and keep it, or subscribe to Pro for subscription
            templates. Checkout happens in your dashboard after sign-up, and
            the final amount — coupon included — is always confirmed there
            before you pay.
          </p>
          <div className="mt-12 grid gap-4 md:grid-cols-3">
            <article className="card flex flex-col p-7">
              <div className="flex items-center justify-between gap-3">
                <h3 className="font-serif text-2xl">Free</h3>
                <span className="badge border-accent/40 text-accent">Available now</span>
              </div>
              <p className="mt-4 font-serif text-4xl tracking-tight">
                ₹0
                <span className="ml-2 align-middle font-sans text-sm text-muted">forever</span>
              </p>
              <p className="mt-2 text-sm leading-relaxed text-muted">
                Everything you need to build your Showcase today.
              </p>
              <ul className="mt-6 flex-1 space-y-2.5 text-sm">
                {[
                  "Showcase dashboard: profile, projects, experience, and more",
                  "Your reserved username and public page at /u/your-username",
                  "Three free templates — Showcase Default, Minimal Developer, Modern Professional",
                  "Contact inbox with spam flagging",
                  "AI Studio suggestions within the Free plan allowance — or bring your own provider key",
                ].map((t) => (
                  <li key={t} className="flex items-start gap-2.5">
                    <Check size={16} className="mt-0.5 shrink-0 text-accent" aria-hidden />
                    <span>{t}</span>
                  </li>
                ))}
              </ul>
              <Link href="/signup" className="btn-primary mt-8 w-full sm:w-auto">
                Create a free account
              </Link>
            </article>

            <article className="flex flex-col rounded-xl border border-accent/50 bg-surface p-7 shadow-card">
              <div className="flex items-center justify-between gap-3">
                <h3 className="font-serif text-2xl">Editorial</h3>
                <span className="badge border-accent/40 bg-accent-soft text-accent">
                  One-time
                </span>
              </div>
              <p className="mt-4 font-serif text-4xl tracking-tight">
                {editorial ? pricingLabel(editorial).replace(" one-time", "") : "₹499"}
                <span className="ml-2 align-middle font-sans text-sm text-muted">
                  one-time
                </span>
              </p>
              <p className="mt-2 text-sm leading-relaxed text-muted">
                The magazine-inspired template: large typography, generous
                whitespace, a headline in italic.
              </p>
              <ul className="mt-6 flex-1 space-y-2.5 text-sm">
                {[
                  "Yours permanently — no subscription, no renewal",
                  "Everything in Free, with the Editorial design",
                  "Your choice of accent colour and light/dark mode",
                  "Preview it with your own data before buying",
                ].map((t) => (
                  <li key={t} className="flex items-start gap-2.5">
                    <Check size={16} className="mt-0.5 shrink-0 text-accent" aria-hidden />
                    <span>{t}</span>
                  </li>
                ))}
              </ul>
              <div className="mt-8 flex flex-wrap gap-2.5">
                <Link href="/signup" className="btn-primary px-4 py-2.5">
                  Sign up to buy
                </Link>
                <Link href="/dashboard/templates" className="btn-ghost px-4 py-2.5">
                  Template gallery
                </Link>
              </div>
            </article>

            <article className="card flex flex-col p-7">
              <div className="flex items-center justify-between gap-3">
                <h3 className="font-serif text-2xl">Pro</h3>
                <span className="badge border-accent/40 bg-accent-soft text-accent">
                  Subscription
                </span>
              </div>
              <p className="mt-4 font-serif text-4xl tracking-tight">
                {technical ? pricingLabel(technical).replace("/mo subscription", "") : "₹199"}
                <span className="ml-2 align-middle font-sans text-sm text-muted">
                  per month
                </span>
              </p>
              <p className="mt-2 text-sm leading-relaxed text-muted">
                For when your page starts earning its keep.
              </p>
              <ul className="mt-6 flex-1 space-y-2.5 text-sm">
                {[
                  "Technical Engineer — the dense, detail-forward template — plus future subscription templates",
                  "Everything in Free, unlocked while your subscription is active",
                  "Cancel any time from Billing; access runs to the end of the paid period",
                  "Templates bought one-time stay yours even if you cancel",
                ].map((t) => (
                  <li key={t} className="flex items-start gap-2.5">
                    <Check size={16} className="mt-0.5 shrink-0 text-accent" aria-hidden />
                    <span>{t}</span>
                  </li>
                ))}
              </ul>
              <div className="mt-8 flex flex-wrap gap-2.5">
                <Link href="/signup" className="btn-primary px-4 py-2.5">
                  Sign up for Pro
                </Link>
                <Link href="/dashboard/billing" className="btn-ghost px-4 py-2.5">
                  Billing
                </Link>
              </div>
            </article>
          </div>
          <p className="mt-6 font-mono text-[11px] uppercase tracking-wider text-faint">
            Prices in INR · Coupons accepted at checkout · No card needed for Free
          </p>

          <div className="mt-16 border-t-2 border-ink pt-10 text-center">
            <p className="mx-auto max-w-xl font-serif text-3xl leading-snug tracking-tight sm:text-4xl">
              Your work deserves a page as considered as the work itself.
            </p>
            <Link href="/signup" className="btn-primary mt-7 px-6 py-3 text-base">
              Claim your username <ArrowRight size={17} aria-hidden />
            </Link>
          </div>
        </section>
      </main>
      <SiteFooter />
    </>
  );
}
