"use client";

import { Suspense, useState, type FormEvent } from "react";
import { brand } from "@/lib/brand";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { ArrowRight } from "lucide-react";
import { AuthShell } from "@/components/auth-shell";
import { Alert, Field, Spinner } from "@/components/ui";
import { useAuth } from "@/lib/auth";
import { isSuperAdmin } from "@/lib/api";

function LoginForm() {
  const { login } = useAuth();
  const router = useRouter();
  const params = useSearchParams();
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const user = await login(username.trim(), password);
      // Platform admin has no ROLE_USER dashboard; land on Super Admin.
      router.replace(isSuperAdmin(user.roles) ? "/super-admin" : "/dashboard");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Login failed. Please try again.");
      setBusy(false);
    }
  }

  return (
    <AuthShell
      eyebrow="Welcome back"
      title={`Log in to ${brand.name}`}
      intro="Pick up where you left off — your Showcase is waiting."
      footer={
        <>
          New to {brand.name}?{" "}
          <Link href="/signup" className="font-semibold text-accent hover:underline">
            Create an account
          </Link>
        </>
      }
    >
      {params.get("registered") && (
        <div className="mb-5">
          <Alert kind="success">
            Account created. Check your email to verify it, then log in below.
          </Alert>
        </div>
      )}
      {params.get("reset") && (
        <div className="mb-5">
          <Alert kind="success">Password reset. Log in with your new password.</Alert>
        </div>
      )}
      <form onSubmit={onSubmit} className="space-y-4">
        {error && <Alert kind="error">{error}</Alert>}
        <Field label="Username or email" htmlFor="username">
          <input
            id="username"
            autoComplete="username"
            required
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            className="input"
            placeholder="your-username"
          />
        </Field>
        <Field label="Password" htmlFor="password">
          <input
            id="password"
            type="password"
            autoComplete="current-password"
            required
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            className="input"
            placeholder="••••••••"
          />
        </Field>
        <div className="flex justify-end">
          <Link href="/forgot-password" className="text-sm font-medium text-muted hover:text-ink">
            Forgot your password?
          </Link>
        </div>
        <button type="submit" className="btn-primary w-full py-3" disabled={busy}>
          {busy ? "Logging in…" : <>Log in <ArrowRight size={16} aria-hidden /></>}
        </button>
      </form>
    </AuthShell>
  );
}

export default function LoginPage() {
  return (
    <Suspense fallback={<main id="main-content" tabIndex={-1} className="mx-auto max-w-md px-5 py-16"><Spinner /></main>}>
      <LoginForm />
    </Suspense>
  );
}
