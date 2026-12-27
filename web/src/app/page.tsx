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
    status: "Coming soon",
    text: "A print-ready resume generated from the same Showcase data, so it never drifts out of date.",
  },
  {
    icon: PenLine,
    name: "Writing",
    status: "Coming soon",
    text: "Long-form notes and case studies published alongside your work, under your username.",
  },
  {
    icon: FlaskConical,
    name: "Lab",
    status: "Coming soon",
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
    status: "Coming soon",
    text: "Help tightening a headline, a project summary, or a bio — in your voice, under your edit.",
  },
  {
    icon: LayoutTemplate,
    name: "Templates",
    status: "Coming soon",
    text: "More designs for your public page, from editorial to minimal, switchable without re-entering content.",
  },
  {
    icon: BarChart3,
    name: "Analytics",
    status: "Coming soon",
    text: "See who viewed your page and which projects they opened. No vanity metrics.",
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

export default function LandingPage() {
  return (
    <>
      <SiteHeader />
      <main>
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
              <span className="badge">Template #1 preview</span>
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
            Showcase is available now. The rest are on the roadmap — listed
            plainly, not as dead links, so you know exactly what you are
            signing up for today.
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
                    Start with Showcase <ArrowRight size={15} aria-hidden />
                  </Link>
                )}
              </article>
            ))}
          </div>
        </section>

        {/* ------------------------------------------------------ templates */}
        <section id="templates" className="border-y border-line bg-surface">
          <div className="mx-auto grid max-w-6xl gap-10 px-5 py-16 sm:py-20 lg:grid-cols-2 lg:items-center">
            <div>
              <p className="eyebrow">Templates</p>
              <h2 className="mt-3 font-serif text-4xl tracking-tight">
                Template #1: the editorial original.
              </h2>
              <p className="mt-4 leading-relaxed text-muted">
                Shilp&apos;s first public-page design is an editorial layout —
                serif headlines, generous margins, a quiet index of your work.
                It is the design every Showcase publishes with first; more
                templates join the library as the Templates module ships.
              </p>
              <ul className="mt-6 space-y-2.5 text-sm">
                {[
                  "Serif display type with a mono metadata voice",
                  "Light and dark, following your visitor's system",
                  "Built for reading: projects, experience, credentials in one column of record",
                ].map((t) => (
                  <li key={t} className="flex items-start gap-2.5">
                    <Check size={16} className="mt-0.5 shrink-0 text-accent" aria-hidden />
                    <span>{t}</span>
                  </li>
                ))}
              </ul>
            </div>
            <div className="card p-6 sm:p-8" aria-hidden>
              <p className="font-mono text-[11px] uppercase tracking-wider text-faint">Template #1</p>
              <p className="mt-4 font-serif text-4xl leading-tight tracking-tight">
                Work, set in type.
              </p>
              <div className="mt-6 space-y-3">
                {[92, 78, 85, 60].map((w) => (
                  <div key={w} className="h-2 rounded-full bg-line" style={{ width: `${w}%` }} />
                ))}
              </div>
              <div className="mt-8 flex items-center justify-between border-t border-line pt-4">
                <span className="font-mono text-[11px] uppercase tracking-wider text-faint">
                  Projects · Experience · Skills
                </span>
                <span className="badge border-accent/40 text-accent">First design</span>
              </div>
            </div>
          </div>
        </section>

        {/* -------------------------------------------------------- pricing */}
        <section id="pricing" className="mx-auto max-w-6xl px-5 py-16 sm:py-20">
          <p className="eyebrow">Pricing</p>
          <h2 className="mt-3 font-serif text-4xl tracking-tight">Start free. Upgrade when it pays.</h2>
          <div className="mt-12 grid gap-4 md:grid-cols-2">
            <article className="card p-7">
              <div className="flex items-center justify-between">
                <h3 className="font-serif text-2xl">Free</h3>
                <span className="badge border-accent/40 text-accent">Available now</span>
              </div>
              <p className="mt-2 text-sm leading-relaxed text-muted">
                Everything you need to build your Showcase today.
              </p>
              <ul className="mt-6 space-y-2.5 text-sm">
                {[
                  "Showcase dashboard: profile, projects, experience, and more",
                  "Your reserved username",
                  "Public page at /u/your-username with Template #1 and a contact inbox",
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
            <article className="rounded-xl border border-line bg-surface/60 p-7">
              <div className="flex items-center justify-between">
                <h3 className="font-serif text-2xl">Pro</h3>
                <span className="badge">Coming soon</span>
              </div>
              <p className="mt-2 text-sm leading-relaxed text-muted">
                For when your page starts earning its keep.
              </p>
              <ul className="mt-6 space-y-2.5 text-sm text-muted">
                {[
                  "Premium templates and custom domains",
                  "AI Studio and Analytics modules",
                  "Priority support",
                ].map((t) => (
                  <li key={t} className="flex items-start gap-2.5">
                    <Check size={16} className="mt-0.5 shrink-0 text-faint" aria-hidden />
                    <span>{t}</span>
                  </li>
                ))}
              </ul>
              <p className="mt-8 font-mono text-[11px] uppercase tracking-wider text-faint">
                Pricing announced at launch
              </p>
            </article>
          </div>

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
