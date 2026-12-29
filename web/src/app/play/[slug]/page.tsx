import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { brand } from "@/lib/brand";
import { API_BASE } from "@/lib/api";
import { ThemeToggle } from "@/components/theme";
import type { CodePlayground } from "@/lib/api";

/** Public playground share page /play/{shareSlug}. Only PUBLIC
 *  playgrounds resolve; private/missing are indistinguishable 404s.
 *  Code renders as text (XSS-safe). Noindex: share links are unlisted.
 *  Visitors cannot run code here — running is owner-only via the
 *  isolated sandbox. */
export const revalidate = 30;
interface PageProps { params: Promise<{ slug: string }> }

async function fetchPlayground(slug: string): Promise<CodePlayground | null> {
  const res = await fetch(`${API_BASE}/api/v1/public/playgrounds/${encodeURIComponent(slug)}`, {
    headers: { Accept: "application/json" }, next: { revalidate: 30 },
  });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`Playground request failed (${res.status}).`);
  const body = (await res.json().catch(() => null)) as { data?: CodePlayground } | null;
  return body?.data ?? null;
}
export async function generateMetadata({ params }: PageProps): Promise<Metadata> {
  const { slug } = await params;
  let p: CodePlayground | null = null;
  try { p = await fetchPlayground(slug); } catch { p = null; }
  if (!p) return { title: "Playground not found", robots: { index: false, follow: false } };
  return { title: `${p.title} (${p.language}) | ${brand.name}`,
    description: `A shared ${p.language} code playground.`,
    robots: { index: false, follow: false } };
}
export default async function Page({ params }: PageProps) {
  const { slug } = await params;
  const p = await fetchPlayground(slug).catch(() => null);
  if (!p) notFound();
  return (
    <main className="mx-auto w-full max-w-4xl px-6 py-10">
      <div className="flex items-center justify-between gap-3">
        <Link href="/" className="font-serif text-xl">{brand.name}</Link>
        <ThemeToggle />
      </div>
      <h1 className="mt-10 font-heading text-3xl font-semibold">{p.title}</h1>
      <p className="mt-2 flex flex-wrap gap-2 text-xs text-faint">
        <span className="badge">{p.language}</span>
        <span className="badge">Playground</span>
      </p>
      <pre className="mt-6 overflow-auto rounded-lg border border-line bg-raised/40 p-5 font-mono text-[13px] leading-relaxed"><code>{p.code}</code></pre>
      {p.stdin && (
        <>
          <h2 className="mt-6 font-heading text-sm font-semibold">Input (stdin)</h2>
          <pre className="mt-2 overflow-auto rounded-lg border border-line bg-raised/40 p-4 font-mono text-[13px]"><code>{p.stdin}</code></pre>
        </>
      )}
      <p className="mt-6 text-xs text-faint">
        Shared via {brand.name}. This link is unlisted — anyone with it can view this playground.
        Sign in and create your own playground to write and run code.
      </p>
    </main>
  );
}
