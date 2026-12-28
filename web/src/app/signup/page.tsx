"use client";

import { useState, type FormEvent } from "react";
import { brand } from "@/lib/brand";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ArrowRight } from "lucide-react";
import { AuthShell } from "@/components/auth-shell";
import { Alert, Field } from "@/components/ui";
import { useAuth } from "@/lib/auth";

export default function SignupPage() {
  const { register } = useAuth();
  const router = useRouter();
  const [form, setForm] = useState({ displayName: "", username: "", email: "", password: "" });
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const set = (key: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement>) =>
    setForm((f) => ({ ...f, [key]: e.target.value }));

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const user = await register({
        username: form.username.trim(),
        email: form.email.trim(),
        password: form.password,
        displayName: form.displayName.trim(),
      });
      // Register may return tokens (signed in) or just a message (verify first).
      router.replace(user ? "/home?interests=1" : "/login?registered=1");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Sign up failed. Please try again.");
      setBusy(false);
    }
  }

  return (
    <AuthShell
      eyebrow="Claim your username"
      title="Create your account"
      intro={`One account for Showcase today and every ${brand.name} module as it ships. Your username becomes your public address.`}
      footer={
        <>
          Already have an account?{" "}
          <Link href="/login" className="font-semibold text-accent hover:underline">
            Log in
          </Link>
        </>
      }
    >
      <form onSubmit={onSubmit} className="space-y-4">
        {error && <Alert kind="error">{error}</Alert>}
        <Field label="Display name" htmlFor="displayName">
          <input id="displayName" autoComplete="name" required value={form.displayName} onChange={set("displayName")} className="input" placeholder="Your full name" />
        </Field>
        <Field
          label="Username"
          htmlFor="username"
          hint={form.username.trim() ? `Your page will live at /u/${form.username.trim()}` : "This becomes your public address: /u/username"}
        >
          <input id="username" autoComplete="username" required pattern="[a-z0-9_]{3,30}" title="3–30 characters: lowercase letters, numbers, underscores" value={form.username} onChange={set("username")} className="input" placeholder="your_username" />
        </Field>
        <Field label="Email" htmlFor="email">
          <input id="email" type="email" autoComplete="email" required value={form.email} onChange={set("email")} className="input" placeholder="you@example.com" />
        </Field>
        <Field label="Password" htmlFor="password" hint="10–72 characters.">
          <input id="password" type="password" autoComplete="new-password" required minLength={10} maxLength={72} value={form.password} onChange={set("password")} className="input" placeholder="••••••••" />
        </Field>
        <button type="submit" className="btn-primary w-full py-3" disabled={busy}>
          {busy ? "Creating your account…" : <>Create account <ArrowRight size={16} aria-hidden /></>}
        </button>
      </form>
    </AuthShell>
  );
}
