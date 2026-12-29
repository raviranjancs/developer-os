"use client";
import { useEffect, useState } from "react";
import Link from "next/link";
import { Bot, Check, Copy, KeyRound, Sparkles } from "lucide-react";
import { aiApi, type AiFeature, type AiGenerateResult, type AiUsage } from "@/lib/api";
const FEATURES: { id: AiFeature; label: string; apply?: "bio" | "headline" }[] = [
  { id: "bio-writer", label: "Bio Writer", apply: "bio" },
  { id: "headline-generator", label: "Headline Generator", apply: "headline" },
  { id: "project-description", label: "Project Description" },
  { id: "skill-suggestions", label: "Skill Suggestions" },
  { id: "portfolio-review", label: "Portfolio Review" },
  { id: "seo-suggestions", label: "SEO Suggestions" },
];
export default function AiStudioPage() {
  const [usage, setUsage] = useState<AiUsage | null>(null);
  const [feature, setFeature] = useState<AiFeature>("bio-writer");
  const [instructions, setInstructions] = useState("");
  const [result, setResult] = useState<AiGenerateResult | null>(null);
  const [error, setError] = useState(""); const [busy, setBusy] = useState(false); const [applied, setApplied] = useState("");
  useEffect(() => { aiApi.usage().then(setUsage).catch((e) => setError(e.message)); }, []);
  const ready = usage && (usage.configured || usage.byokConfigured);
  async function generate() { setBusy(true); setError(""); setApplied("");
    try { setResult(await aiApi.generate(feature, { instructions: instructions || undefined })); aiApi.usage().then(setUsage).catch(() => {}); }
    catch (e) { setError(e instanceof Error ? e.message : "Generation failed"); } finally { setBusy(false); } }
  const applyField = FEATURES.find((f) => f.id === feature)?.apply;
  return (<main className="mx-auto max-w-5xl space-y-6 p-6">
    <header><h1 className="flex items-center gap-2 text-2xl font-bold"><Bot /> AI Studio</h1>
    <p className="text-sm opacity-70">Suggestions only — nothing changes until you explicitly apply one.</p></header>
    {usage && <section className="grid gap-3 sm:grid-cols-3">
      <div className="rounded-xl border p-4"><p className="text-xs opacity-60">Plan</p><p className="font-semibold capitalize">{usage.plan}</p></div>
      <div className="rounded-xl border p-4"><p className="text-xs opacity-60">This month</p><p className="font-semibold">{usage.usedThisMonth} / {usage.limitThisMonth}</p></div>
      <div className="rounded-xl border p-4"><p className="flex items-center gap-1 text-xs opacity-60"><KeyRound size={12}/> Your key (BYOK)</p>
      <p className="font-semibold">{usage.byokConfigured ? usage.byokMasked ?? "Configured" : "Not configured"}</p>
      <Link className="text-sm underline" href="/dashboard/ai-config">Manage provider &amp; key</Link></div></section>}
    {!ready && usage && <p className="rounded-xl border p-4 text-sm">No AI provider is configured yet. Add your own key in <Link className="underline" href="/dashboard/ai-config">AI Assistant Config</Link> — keys are encrypted and never shown again.</p>}
    <section className="space-y-3 rounded-xl border p-4">
      <div className="flex flex-wrap gap-2">{FEATURES.map((f) => (
        <button key={f.id} onClick={() => { setFeature(f.id); setResult(null); }} aria-pressed={feature === f.id}
          className={`rounded-lg border px-3 py-2 text-sm ${feature === f.id ? "bg-[#007A74] text-white" : ""}`}>{f.label}</button>))}</div>
      <textarea className="input w-full" rows={3} maxLength={1000} placeholder="Optional instructions (tone, focus…)" value={instructions} onChange={(e) => setInstructions(e.target.value)} />
      <button disabled={busy || !ready} onClick={generate} className="flex items-center gap-2 rounded-lg bg-[#007A74] px-4 py-2 text-white disabled:opacity-50">
        <Sparkles size={16}/>{busy ? "Generating…" : "Generate suggestions"}</button>
      {error && <p role="alert" className="text-sm text-red-500">{error}</p>}
      {applied && <p className="flex items-center gap-1 text-sm text-emerald-500"><Check size={14}/>{applied}</p>}
    </section>
    {result?.review && <section className="rounded-xl border p-4"><h2 className="font-semibold">Review score: {result.review.score}</h2>
      <ul className="mt-2 space-y-1 text-sm">{result.review.checks.map((c) => <li key={c.key}>{c.passed ? "✓" : "✗"} {c.label} — {c.detail}</li>)}</ul></section>}
    <section className="space-y-3">{result?.suggestions.map((s, i) => (
      <article key={i} className="rounded-xl border p-4"><h3 className="font-semibold">{s.title}</h3><p className="mt-1 whitespace-pre-wrap text-sm">{s.text}</p>
        <div className="mt-3 flex gap-2">
          <button className="flex items-center gap-1 rounded-lg border px-3 py-1.5 text-sm" onClick={() => navigator.clipboard.writeText(s.text)}><Copy size={14}/>Copy</button>
          {applyField && <button className="rounded-lg bg-[#007A74] px-3 py-1.5 text-sm text-white"
            onClick={async () => { await aiApi.apply(applyField, s.text); setApplied(`Applied to your ${applyField}.`); }}>Apply to {applyField}</button>}
        </div></article>))}</section>
  </main>);
}
