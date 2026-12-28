"use client";

import { useState, type FormEvent } from "react";
import { brand } from "@/lib/brand";
import { Send } from "lucide-react";
import { ApiError, contactApi } from "@/lib/api";
import { Alert, Field } from "@/components/ui";

/**
 * Public contact form for /u/{username}. Posts to the published-only
 * contact API; the inquiry lands in the owner's dashboard inbox.
 */
export function ContactForm({
  username,
  ownerName,
  portfolioSlug,
}: {
  username: string;
  ownerName: string;
  /** Phase 11: set on /u/{username}/{slug} pages for attribution. */
  portfolioSlug?: string | null;
}) {
  const [form, setForm] = useState({ name: "", email: "", company: "", subject: "", message: "" });
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [sent, setSent] = useState(false);

  const set =
    (key: keyof typeof form) =>
    (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) =>
      setForm((f) => ({ ...f, [key]: e.target.value }));

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setSending(true);
    setError(null);
    try {
      await contactApi.send(username, {
        name: form.name.trim(),
        email: form.email.trim(),
        ...(form.company.trim() ? { company: form.company.trim() } : {}),
        ...(form.subject.trim() ? { subject: form.subject.trim() } : {}),
        message: form.message.trim(),
      }, portfolioSlug);
      setSent(true);
      setForm({ name: "", email: "", company: "", subject: "", message: "" });
    } catch (err) {
      if (err instanceof ApiError && err.status === 404) {
        setError("This page is no longer accepting messages.");
      } else if (err instanceof ApiError && err.status === 429) {
        setError("Too many messages sent recently. Please wait a bit and try again.");
      } else {
        setError(err instanceof Error ? err.message : "Could not send your message.");
      }
    } finally {
      setSending(false);
    }
  }

  if (sent) {
    return (
      <div className="card p-6 sm:p-8">
        <Alert kind="success">
          Message sent. {ownerName} will find it in their ${brand.name} inbox and can
          reply to the email you gave.
        </Alert>
        <button
          type="button"
          onClick={() => setSent(false)}
          className="btn-ghost mt-5"
        >
          Send another message
        </button>
      </div>
    );
  }

  return (
    <form onSubmit={onSubmit} className="card space-y-4 p-6 sm:p-8">
      {error && <Alert kind="error">{error}</Alert>}
      <div className="grid gap-4 sm:grid-cols-2">
        <Field label="Your name" htmlFor="contact-name">
          <input
            id="contact-name"
            value={form.name}
            onChange={set("name")}
            className="input"
            placeholder="Your full name"
            autoComplete="name"
            required
            maxLength={80}
          />
        </Field>
        <Field label="Your email" htmlFor="contact-email">
          <input
            id="contact-email"
            type="email"
            value={form.email}
            onChange={set("email")}
            className="input"
            placeholder="you@example.com"
            autoComplete="email"
            required
            maxLength={254}
          />
        </Field>
      </div>
      <Field label="Company (optional)" htmlFor="contact-company">
        <input id="contact-company" value={form.company} onChange={set("company")} className="input"
          placeholder="Where do you work?" autoComplete="organization" maxLength={150} />
      </Field>
      <Field label="Subject (optional)" htmlFor="contact-subject">
        <input
          id="contact-subject"
          value={form.subject}
          onChange={set("subject")}
          className="input"
          placeholder="A role, a project, a question…"
          maxLength={255}
        />
      </Field>
      <Field label="Message" htmlFor="contact-message">
        <textarea
          id="contact-message"
          rows={5}
          value={form.message}
          onChange={set("message")}
          className="input resize-y"
          placeholder={`Hi ${ownerName}, I saw your Showcase and…`}
          required
          maxLength={5000}
        />
      </Field>
      <button type="submit" className="btn-primary" disabled={sending}>
        <Send size={15} aria-hidden />
        {sending ? "Sending…" : "Send message"}
      </button>
      <p className="text-xs leading-relaxed text-faint">
        Your name, email, company (if given), subject and message are stored
        in {ownerName}&rsquo;s private ${brand.name} inbox so they can reply. Nothing
        is shown publicly.
      </p>
    </form>
  );
}
