"use client";
import { useEffect, useState } from "react";
import { socialApi, type Interest } from "@/lib/social";

/** Interest picker (signup step + settings). Max 10, server-enforced. */
export function InterestPicker({ onSaved }: { onSaved?: () => void }) {
  const [catalogue, setCatalogue] = useState<Interest[]>([]);
  const [selected, setSelected] = useState<string[]>([]);
  const [err, setErr] = useState("");
  const [busy, setBusy] = useState(false);
  const [saved, setSaved] = useState(false);
  useEffect(() => {
    socialApi.myInterests()
      .then((r) => { setCatalogue(r.catalogue ?? []); setSelected(r.selected ?? []); })
      .catch((e) => setErr(e instanceof Error ? e.message : "Could not load interests"));
  }, []);
  function toggle(slug: string) {
    setSaved(false);
    setSelected((s) => s.includes(slug) ? s.filter((x) => x !== slug)
      : s.length >= 10 ? s : [...s, slug]);
  }
  async function save() {
    setBusy(true); setErr("");
    try {
      const r = await socialApi.setInterests(selected);
      setSelected(r.selected ?? []); setSaved(true); onSaved?.();
    } catch (e) { setErr(e instanceof Error ? e.message : "Could not save"); }
    finally { setBusy(false); }
  }
  return (
    <div>
      <div className="flex flex-wrap gap-2" role="group" aria-label="Your interests">
        {catalogue.map((i) => {
          const on = selected.includes(i.slug);
          return (
            <button key={i.slug} type="button" aria-pressed={on} onClick={() => toggle(i.slug)}
              className={on ? "btn-primary !min-h-10" : "btn-ghost !min-h-10"}>
              {i.label}
            </button>
          );
        })}
      </div>
      {err && <p className="mt-3 text-sm text-danger">{err}</p>}
      <div className="mt-4 flex items-center gap-3">
        <button className="btn-primary" disabled={busy} onClick={save}>
          {busy ? "Saving…" : "Save interests"}
        </button>
        <span className="text-sm text-muted">{selected.length}/10 selected</span>
        {saved && <span className="text-sm text-accent">Saved</span>}
      </div>
    </div>
  );
}
