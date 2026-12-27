"use client";

import { useEffect, useState, type FormEvent } from "react";
import { BadgeCheck, MailWarning } from "lucide-react";
import { authApi, meApi, type Me } from "@/lib/api";
import { Alert, Field, PageHeading, Spinner } from "@/components/ui";

export default function SettingsPage() {
  const [me, setMe] = useState<Me | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [displayName, setDisplayName] = useState("");
  const [nameState, setNameState] = useState<{ busy: boolean; error: string | null; notice: string | null }>({
    busy: false, error: null, notice: null,
  });
  const [pw, setPw] = useState({ current: "", next: "", confirm: "" });
  const [pwState, setPwState] = useState<{ busy: boolean; error: string | null; notice: string | null }>({
    busy: false, error: null, notice: null,
  });

  useEffect(() => {
    meApi
      .get()
      .then((data) => {
        setMe(data);
        setDisplayName(data.displayName ?? "");
      })
      .catch((e: unknown) =>
        setLoadError(e instanceof Error ? e.message : "Could not load your account."),
      );
  }, []);

  async function saveName(e: FormEvent) {
    e.preventDefault();
    setNameState({ busy: true, error: null, notice: null });
    try {
      const updated = await meApi.patch(displayName.trim());
      setMe(updated);
      setNameState({ busy: false, error: null, notice: "Display name saved." });
    } catch (err) {
      setNameState({
        busy: false,
        error: err instanceof Error ? err.message : "Could not save your display name.",
        notice: null,
      });
    }
  }

  async function changePassword(e: FormEvent) {
    e.preventDefault();
    if (pw.next !== pw.confirm) {
      setPwState({ busy: false, error: "The new passwords do not match.", notice: null });
      return;
    }
    setPwState({ busy: true, error: null, notice: null });
    try {
      await authApi.changePassword(pw.current, pw.next);
      setPw({ current: "", next: "", confirm: "" });
      setPwState({ busy: false, error: null, notice: "Password changed." });
    } catch (err) {
      setPwState({
        busy: false,
        error: err instanceof Error ? err.message : "Could not change your password.",
        notice: null,
      });
    }
  }

  if (loadError) return <Alert kind="error">{loadError}</Alert>;
  if (!me) return <Spinner label="Loading settings…" />;

  return (
    <div className="space-y-12">
      <PageHeading
        eyebrow="Account"
        title="Settings"
        description="Your account identity and security. Profile content lives in Showcase."
      />

      <section className="card p-6" aria-label="Account summary">
        <h2 className="font-serif text-2xl tracking-tight">Account</h2>
        <dl className="mt-5 space-y-3.5 text-sm">
          <div className="flex flex-wrap justify-between gap-2 border-b border-line pb-3.5">
            <dt className="text-muted">Username</dt>
            <dd className="font-mono">@{me.username}</dd>
          </div>
          <div className="flex flex-wrap justify-between gap-2 border-b border-line pb-3.5">
            <dt className="text-muted">Public page</dt>
            <dd className="font-mono">/u/{me.username} <span className="text-faint">(Phase 4)</span></dd>
          </div>
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-line pb-3.5">
            <dt className="text-muted">Email</dt>
            <dd className="flex items-center gap-2">
              {me.email}
              {me.emailVerified ? (
                <span className="inline-flex items-center gap-1 text-success">
                  <BadgeCheck size={15} aria-hidden /> Verified
                </span>
              ) : (
                <span className="inline-flex items-center gap-1 text-accent">
                  <MailWarning size={15} aria-hidden /> Not verified
                </span>
              )}
            </dd>
          </div>
          <div className="flex flex-wrap justify-between gap-2">
            <dt className="text-muted">Roles</dt>
            <dd className="flex gap-1.5">
              {(me.roles?.length ? me.roles : ["USER"]).map((r) => (
                <span key={r} className="badge">{r}</span>
              ))}
            </dd>
          </div>
        </dl>
      </section>

      <section aria-label="Display name">
        <h2 className="font-serif text-2xl tracking-tight">Display name</h2>
        <p className="mt-1 text-sm text-muted">Shown across your dashboard and, later, your public page.</p>
        <form onSubmit={saveName} className="card mt-4 space-y-4 p-5 sm:p-6">
          {nameState.error && <Alert kind="error">{nameState.error}</Alert>}
          {nameState.notice && <Alert kind="success">{nameState.notice}</Alert>}
          <Field label="Display name" htmlFor="displayName">
            <input
              id="displayName"
              required
              autoComplete="name"
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
              className="input"
              placeholder="Your full name"
            />
          </Field>
          <button type="submit" className="btn-primary" disabled={nameState.busy}>
            {nameState.busy ? "Saving…" : "Save display name"}
          </button>
        </form>
      </section>

      <section aria-label="Change password">
        <h2 className="font-serif text-2xl tracking-tight">Change password</h2>
        <p className="mt-1 text-sm text-muted">You will stay signed in on this device.</p>
        <form onSubmit={changePassword} className="card mt-4 space-y-4 p-5 sm:p-6">
          {pwState.error && <Alert kind="error">{pwState.error}</Alert>}
          {pwState.notice && <Alert kind="success">{pwState.notice}</Alert>}
          <Field label="Current password" htmlFor="currentPassword">
            <input id="currentPassword" type="password" autoComplete="current-password" required value={pw.current} onChange={(e) => setPw((s) => ({ ...s, current: e.target.value }))} className="input" placeholder="••••••••" />
          </Field>
          <Field label="New password" htmlFor="newPassword" hint="At least 8 characters.">
            <input id="newPassword" type="password" autoComplete="new-password" required minLength={8} value={pw.next} onChange={(e) => setPw((s) => ({ ...s, next: e.target.value }))} className="input" placeholder="••••••••" />
          </Field>
          <Field label="Confirm new password" htmlFor="confirmPassword">
            <input id="confirmPassword" type="password" autoComplete="new-password" required minLength={8} value={pw.confirm} onChange={(e) => setPw((s) => ({ ...s, confirm: e.target.value }))} className="input" placeholder="••••••••" />
          </Field>
          <button type="submit" className="btn-primary" disabled={pwState.busy}>
            {pwState.busy ? "Changing…" : "Change password"}
          </button>
        </form>
      </section>
    </div>
  );
}
