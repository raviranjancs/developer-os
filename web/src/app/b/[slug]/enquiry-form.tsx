"use client";
import { useState } from "react";
import { brand } from "@/lib/brand";
import { businessApi } from "@/lib/api";
import { Alert, Field } from "@/components/ui";

export function EnquiryForm({ slug, businessName }: { slug: string; businessName: string }) {
  const [form, setForm] = useState({ name: "", email: "", phone: "", subject: "", message: "" });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [sent, setSent] = useState(false);
  const set = (k: string, v: string) => setForm({ ...form, [k]: v });
  if (sent) return <Alert kind="success">Thank you — your enquiry has been sent to {businessName}.</Alert>;
  return (
    <form className="max-w-3xl space-y-4" onSubmit={async (e) => {
      e.preventDefault(); setBusy(true); setError(null);
      try { await businessApi.enquiry(slug, form); setSent(true); }
      catch (err) { setError(err instanceof Error ? err.message : "Could not send. Try again."); }
      finally { setBusy(false); } }}>
      {error && <Alert kind="error">{error}</Alert>}
      <div className="grid gap-4 sm:grid-cols-2">
        <Field label="Your name *" htmlFor="e-name">
          <input id="e-name" required className="input w-full" value={form.name} onChange={(e) => set("name", e.target.value)} /></Field>
        <Field label="Your email *" htmlFor="e-email">
          <input id="e-email" required type="email" className="input w-full" value={form.email} onChange={(e) => set("email", e.target.value)} /></Field>
        <Field label="Phone (optional)" htmlFor="e-phone">
          <input id="e-phone" className="input w-full" value={form.phone} onChange={(e) => set("phone", e.target.value)} /></Field>
        <Field label="Subject (optional)" htmlFor="e-subject">
          <input id="e-subject" className="input w-full" value={form.subject} onChange={(e) => set("subject", e.target.value)} /></Field>
      </div>
      <Field label="Message *" htmlFor="e-msg">
        <textarea id="e-msg" required rows={4} className="input w-full" value={form.message}
          onChange={(e) => set("message", e.target.value)} /></Field>
      <p className="text-xs leading-relaxed text-muted">
        Privacy: only the details you enter here (name, email, phone, subject and message)
        are stored and shown to {businessName} in their {brand.name} inbox. Your IP address is
        used only to limit spam and is not stored with your enquiry.
      </p>
      <button type="submit" disabled={busy} className="btn-primary px-6 py-3 text-sm disabled:opacity-50">
        {busy ? "Sending…" : "Send enquiry"}</button>
    </form>
  );
}
