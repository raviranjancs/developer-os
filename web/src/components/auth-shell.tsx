"use client";

import Link from "next/link";
import { brand } from "@/lib/brand";
import type { ReactNode } from "react";
import { Logo } from "./ui";
import { ThemeToggle } from "./theme";

export function AuthShell({
  eyebrow,
  title,
  intro,
  children,
  footer,
}: {
  eyebrow: string;
  title: string;
  intro: string;
  children: ReactNode;
  footer: ReactNode;
}) {
  return (
    <main id="main-content" tabIndex={-1} className="mx-auto flex min-h-screen w-full max-w-md flex-col px-5 py-8">
      <div className="flex items-center justify-between">
        <Logo />
        <ThemeToggle />
      </div>
      <div className="flex flex-1 flex-col justify-center py-12">
        <p className="eyebrow">{eyebrow}</p>
        <h1 className="mt-3 font-serif text-4xl tracking-tight">{title}</h1>
        <p className="mt-3 text-sm leading-relaxed text-muted">{intro}</p>
        <div className="mt-8">{children}</div>
        <p className="mt-8 text-sm text-muted">{footer}</p>
      </div>
      <p className="font-mono text-[11px] uppercase tracking-wider text-faint">
        <Link href="/" className="hover:text-ink">← Back to {brand.name}</Link>
      </p>
    </main>
  );
}
