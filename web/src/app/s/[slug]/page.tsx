import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { brand } from "@/lib/brand";
import { API_BASE } from "@/lib/api";
import { ThemeToggle } from "@/components/theme";
import type { CodeSnippet } from "@/lib/api";

/** Phase 9A public snippet share page /s/{shareSlug}. Only PUBLIC
 *  snippets resolve; private/missing are indistinguishable 404s.
 *  Code renders as text (XSS-safe). Noindex: share links are unlisted. */
export const revalidate = 30;
interface PageProps { params: Promise<{ slug: string }> }

async function fetchSnippet(slug: string): Promise<CodeSnippet | null> {
  const res = await fetch(`${API_BASE}/api/v1/public/snippets/${encodeURIComponent(slug)}`, {
    headers: { Accept: "application/json" }, next: { revalidate: 30 },
  });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`Snippet request failed (${res.status}).`);
  const body = (await res.json().catch(() => null)) as { data?: CodeSnippet } | null;
  return body?.data ?? null;
}
export async function generateMetadata({ params }: PageProps): Promise<Metadata> {
  const { slug } = await params;
  let s: CodeSnippet | null = null;
  try { s = await fetchSnippet(slug); } catch { s = null; }
  if (!s) return { title: "Snippet not found", robots: { index: false, follow: false } };
  return { title: `${s.title} (${s.language}) | ${brand.name}`,
    description: s.description ?? `A shared ${s.language} code snippet.`,
    robots: { index: false, follow: false } };
}
export default async function Page({ params }: PageProps) {
  const { slug } = await params;
  const s = await fetchSnippet(slug).catch(() => null);
  if (!s) notFound();
  return (
    <main className="mx-auto w-full max-w-4xl px-6 py-10">
      <div className="flex items-center justify-between gap-3">
        <Link href="/" className="font-serif text-xl">{brand.name}</Link>
        <ThemeToggle />
      </div>
      <h1 className="mt-10 font-heading text-3xl font-semibold">{s.title}</h1>
      <p className="mt-2 flex flex-wrap gap-2 text-xs text-faint">
        <span className="badge">{s.language}</span>
        {(s.tags ?? []).map((t) => <span key={t}>#{t}</span>)}
      </p>
      {s.description && <p className="mt-3 max-w-2xl text-muted">{s.description}</p>}
      <pre className="mt-6 overflow-auto rounded-lg border border-line bg-raised/40 p-5 font-mono text-[13px] leading-relaxed"><code>{s.code}</code></pre>
      <p className="mt-6 text-xs text-faint">Shared via {brand.name}. This link is unlisted — anyone with it can view this snippet.</p>
    </main>
  );
}
