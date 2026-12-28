"use client";

import { Suspense, useState, type FormEvent } from "react";
import { brand } from "@/lib/brand";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { AuthShell } from "@/components/auth-shell";
import { Alert, Field, Spinner } from "@/components/ui";
import { authApi } from "@/lib/api";

function ResetForm() {
  const token = useSearchParams().get("token");
  const router = useRouter();
  const [password, setPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (!token) return;
    if (password !== confirm) {
      setError("The two passwords do not match.");
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await authApi.resetPassword(token, password);
      router.replace("/login?reset=1");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not reset your password. The link may have expired.");
      setBusy(false);
    }
  }

  return (
    <AuthShell
      eyebrow="Account recovery"
      title="Set a new password"
      intro={`Choose a new password for your ${brand.name} account.`}
      footer={
        <>
          Link expired?{" "}
          <Link href="/forgot-password" className="font-semibold text-accent hover:underline">
            Request a new one
          </Link>
        </>
      }
    >
      {!token ? (
        <Alert kind="error">
          This page needs a reset token. Open the link from your email, or{" "}
          <Link href="/forgot-password" className="font-semibold underline">request a new link</Link>.
        </Alert>
      ) : (
        <form onSubmit={onSubmit} className="space-y-4">
          {error && <Alert kind="error">{error}</Alert>}
          <Field label="New password" htmlFor="password" hint="10–72 characters.">
            <input id="password" type="password" autoComplete="new-password" required minLength={10} maxLength={72} value={password} onChange={(e) => setPassword(e.target.value)} className="input" placeholder="••••••••" />
          </Field>
          <Field label="Confirm new password" htmlFor="confirm">
            <input id="confirm" type="password" autoComplete="new-password" required minLength={10} maxLength={72} value={confirm} onChange={(e) => setConfirm(e.target.value)} className="input" placeholder="••••••••" />
          </Field>
          <button type="submit" className="btn-primary w-full py-3" disabled={busy}>
            {busy ? "Resetting…" : "Reset password"}
          </button>
        </form>
      )}
    </AuthShell>
  );
}

export default function ResetPasswordPage() {
  return (
    <Suspense fallback={<main id="main-content" tabIndex={-1} className="mx-auto max-w-md px-5 py-16"><Spinner /></main>}>
      <ResetForm />
    </Suspense>
  );
}
