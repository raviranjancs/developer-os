"use client";

import Link from "next/link";
import { brand } from "@/lib/brand";
import { AlertCircle, CheckCircle2, Hammer, Loader2, Search } from "lucide-react";
import { cloneElement, isValidElement, type ReactElement, type ReactNode } from "react";
import { ThemeToggle } from "./theme";
import { useAuth } from "@/lib/auth";

export function Logo({ href = "/" }: { href?: string }) {
  return (
    <Link href={href} className="inline-flex items-baseline gap-2" aria-label={`${brand.name} home`}>
      <span className="flex h-8 w-8 translate-y-1 items-center justify-center rounded-lg bg-ink text-bg shadow-card">
        <Hammer size={15} aria-hidden />
      </span>
      <span className="font-serif text-2xl leading-none tracking-tight">{brand.name}</span>
    </Link>
  );
}

export function SiteHeader() {
  const { user, loading } = useAuth();
  return (
    <header className="sticky top-0 z-40 border-b border-line bg-bg/85 shadow-sm backdrop-blur-xl">
      <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-5">
        <Logo />
        <div className="flex items-center gap-2.5">
          <Link
            href="/search"
            className="flex items-center gap-1.5 px-2 py-2 text-sm font-medium text-muted transition hover:text-ink"
          >
            <Search size={15} aria-hidden />
            <span className="hidden sm:inline">Search</span>
          </Link>
          <ThemeToggle />
          {!loading &&
            (user ? (
              <Link href="/dashboard" className="btn-primary px-4 py-2">Dashboard</Link>
            ) : (
              <>
                <Link href="/login" className="px-3 py-2 text-sm font-medium text-muted transition hover:text-ink">
                  Log in
                </Link>
                <Link href="/signup" className="btn-primary px-4 py-2">Sign up</Link>
              </>
            ))}
        </div>
      </div>
    </header>
  );
}

/** Landing Premium CTA: logged-in users go to billing, not signup. */
export function PremiumCta() {
  const { user, loading } = useAuth();
  return (
    <Link
      href={!loading && user ? "/dashboard/billing" : "/signup"}
      className="btn-primary mt-6 inline-block px-5 py-2.5"
    >
      Go Premium
    </Link>
  );
}

export function SiteFooter() {
  return (
    <footer className="border-t border-line">
      <div className="mx-auto flex max-w-6xl flex-col gap-6 px-5 py-10 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <Logo />
          <p className="mt-3 max-w-sm text-sm leading-relaxed text-muted">
            Fill in your admin panel, publish your public page under your
            own username.
          </p>
        </div>
        <div className="flex gap-10 text-sm">
          <div className="space-y-2">
            <p className="eyebrow">Account</p>
            <Link href="/login" className="block text-muted hover:text-ink">Log in</Link>
            <Link href="/signup" className="block text-muted hover:text-ink">Sign up</Link>
            <Link href="/dashboard" className="block text-muted hover:text-ink">Dashboard</Link>
          </div>
          <div className="space-y-2">
            <p className="eyebrow">Legal</p>
            <Link href="/privacy" className="block text-muted hover:text-ink">Privacy</Link>
            <Link href="/terms" className="block text-muted hover:text-ink">Terms</Link>
            <Link href="/refund" className="block text-muted hover:text-ink">Refund</Link>
            <Link href="/contact" className="block text-muted hover:text-ink">Contact</Link>
          </div>
        </div>
      </div>
      <div className="border-t border-line">
        <p className="mx-auto max-w-6xl px-5 py-4 font-mono text-[11px] uppercase tracking-wider text-faint">
          ${brand.name} — your portfolio at /u/username
        </p>
      </div>
    </footer>
  );
}

export function Spinner({ label = "Loading…" }: { label?: string }) {
  return (
    <div className="flex items-center gap-2.5 text-sm text-muted" role="status">
      <Loader2 size={16} className="animate-spin" aria-hidden />
      {label}
    </div>
  );
}

export function Alert({ kind, children }: { kind: "error" | "success"; children: ReactNode }) {
  const Icon = kind === "error" ? AlertCircle : CheckCircle2;
  return (
    <div
      role={kind === "error" ? "alert" : "status"}
      className={`flex items-start gap-2.5 rounded-xl border px-4 py-3 text-sm leading-relaxed shadow-sm ${
        kind === "error"
          ? "border-danger/40 bg-danger/10 text-danger"
          : "border-success/40 bg-success/10 text-success"
      }`}
    >
      <Icon size={16} className="mt-0.5 shrink-0" aria-hidden />
      <span className="min-w-0 break-words [overflow-wrap:anywhere]">{children}</span>
    </div>
  );
}

export function Field({
  label,
  htmlFor,
  hint,
  children,
}: {
  label: string;
  htmlFor: string;
  hint?: string;
  children: ReactNode;
}) {
  const hintId = hint ? `${htmlFor}-hint` : undefined;
  // Point the control at its hint so screen readers announce both.
  const control =
    hintId && isValidElement(children)
      ? cloneElement(children as ReactElement<{ "aria-describedby"?: string }>, {
          "aria-describedby": [
            (children.props as { "aria-describedby"?: string })["aria-describedby"],
            hintId,
          ]
            .filter(Boolean)
            .join(" "),
        })
      : children;
  return (
    <div className="min-w-0">
      <label className="label" htmlFor={htmlFor}>{label}</label>
      {control}
      {hint && (
        <p id={hintId} className="mt-1.5 text-xs leading-relaxed text-faint">
          {hint}
        </p>
      )}
    </div>
  );
}

export function PageHeading({
  eyebrow,
  title,
  description,
  action,
}: {
  eyebrow: string;
  title: string;
  description?: string;
  action?: ReactNode;
}) {
  return (
    <div className="flex min-w-0 flex-wrap items-end justify-between gap-4">
      <div className="min-w-0">
        <p className="eyebrow">{eyebrow}</p>
        <h1 className="mt-2 break-words font-serif text-3xl font-semibold leading-tight tracking-tight [overflow-wrap:anywhere] sm:text-4xl">{title}</h1>
        {description && <p className="mt-2 max-w-xl text-sm leading-relaxed text-muted">{description}</p>}
      </div>
      {action}
    </div>
  );
}
