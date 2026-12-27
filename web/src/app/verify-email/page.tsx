"use client";

import { Suspense, useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { AuthShell } from "@/components/auth-shell";
import { Alert, Spinner } from "@/components/ui";
import { authApi } from "@/lib/api";

function Verify() {
  const token = useSearchParams().get("token");
  const [state, setState] = useState<"working" | "done" | "error">("working");
  const [message, setMessage] = useState<string | null>(null);
  const ran = useRef(false);

  useEffect(() => {
    if (ran.current) return; // tokens are single-use; never submit twice
    ran.current = true;
    if (!token) {
      setState("error");
      setMessage("This page needs a verification token. Open the link from your email.");
      return;
    }
    authApi
      .verifyEmail(token)
      .then(() => setState("done"))
      .catch((err: unknown) => {
        setState("error");
        setMessage(
          err instanceof Error ? err.message : "Verification failed. The link may have expired.",
        );
      });
  }, [token]);

  return (
    <AuthShell
      eyebrow="Email verification"
      title={state === "done" ? "Email verified" : "Verifying your email"}
      intro={
        state === "done"
          ? "Your email address is confirmed. Your account is ready."
          : "One moment while we confirm your email address."
      }
      footer={
        <>
          <Link href="/login" className="font-semibold text-accent hover:underline">
            Continue to log in
          </Link>
        </>
      }
    >
      {state === "working" && <Spinner label="Verifying…" />}
      {state === "done" && (
        <Alert kind="success">Verified. You can now log in and build your Showcase.</Alert>
      )}
      {state === "error" && <Alert kind="error">{message}</Alert>}
    </AuthShell>
  );
}

export default function VerifyEmailPage() {
  return (
    <Suspense fallback={<main id="main-content" tabIndex={-1} className="mx-auto max-w-md px-5 py-16"><Spinner /></main>}>
      <Verify />
    </Suspense>
  );
}
