"use client";

import { useEffect, useState, type FormEvent } from "react";
import { BadgeCheck, MailWarning } from "lucide-react";
import { accountApi, authApi, meApi, type Me } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { socialSafetyApi } from "@/lib/social";
import { Alert, Field, PageHeading, Spinner } from "@/components/ui";

type FormState = { busy: boolean; error: string | null; notice: string | null };
const idle: FormState = { busy: false, error: null, notice: null };

/**
 * Phase 13 — separate Account tab: username (display + change),
 * email + verification status + resend, display name, and change
 * password. Moved here from Site Settings, which is now the legacy
 * site-settings key-value editor.
 */
export default function AccountPage() {
  const { logout, updateUsername } = useAuth();
  const [me, setMe] = useState<Me | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [displayName, setDisplayName] = useState("");
  const [nameState, setNameState] = useState<FormState>(idle);
  const [username, setUsername] = useState("");
  const [usernameState, setUsernameState] = useState<FormState>(idle);
  const [resendState, setResendState] = useState<FormState>(idle);
  const [pw, setPw] = useState({ current: "", next: "", confirm: "" });
  const [pwState, setPwState] = useState<FormState>(idle);
  const [del, setDel] = useState({ password: "", confirmUsername: "" });
  const [delState, setDelState] = useState<FormState>(idle);

  async function deleteAccount(e: FormEvent) {
    e.preventDefault();
    if (!confirm("Delete your account permanently? Your posts and comments are removed and you are signed out everywhere. This cannot be undone.")) return;
    setDelState({ busy: true, error: null, notice: null });
    try {
      await socialSafetyApi.deleteAccount(del.password, del.confirmUsername.trim());
      await logout();
      location.assign("/");
    } catch (err) {
      setDelState({ busy: false, error: err instanceof Error ? err.message : "Could not delete your account.", notice: null });
    }
  }

  useEffect(() => {
    meApi
      .get()
      .then((data) => {
        setMe(data);
        setDisplayName(data.displayName ?? "");
        setUsername(data.username);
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

  async function changeUsername(e: FormEvent) {
    e.preventDefault();
    const next = username.trim();
    if (!me || next === me.username) return;
    setUsernameState({ busy: true, error: null, notice: null });
    try {
      const updated = await accountApi.changeUsername(next);
      // The endpoint returns the refreshed account; fall back to the
      // submitted username if a field is absent.
      setMe((prev) => (prev ? { ...prev, username: updated?.username ?? next } : prev));
      setUsername(updated?.username ?? next);
      updateUsername(updated?.username ?? next);
      setUsernameState({
        busy: false,
        error: null,
        notice:
          updated?.notice ??
          `Username changed. Your public page is now /u/${updated?.username ?? next} — sign in again with the new username if anything looks stale.`,
      });
    } catch (err) {
      setUsernameState({
        busy: false,
        error: err instanceof Error ? err.message : "Could not change your username.",
        notice: null,
      });
    }
  }

  async function resendVerification() {
    setResendState({ busy: true, error: null, notice: null });
    try {
      const result = await accountApi.resendVerification();
      setResendState({
        busy: false,
        error: null,
        notice:
          result?.notice ??
          "Verification email sent. Check your inbox (and spam folder) for the link.",
      });
    } catch (err) {
      setResendState({
        busy: false,
        error: err instanceof Error ? err.message : "Could not resend the verification email.",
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
      setPwState({ busy: false, error: null, notice: "Password changed. Signing you out — please log in again." });
      await logout();
    } catch (err) {
      setPwState({
        busy: false,
        error: err instanceof Error ? err.message : "Could not change your password.",
        notice: null,
      });
    }
  }

  if (loadError) return <Alert kind="error">{loadError}</Alert>;
  if (!me) return <Spinner label="Loading your account…" />;

  return (
    <div className="space-y-12">
      <PageHeading
        eyebrow="Admin Panel"
        title="Account"
        description="Your username, email verification, display name, and password. Profile content lives in Profile & Bio; site options live in Site Settings."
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
            <dd className="font-mono">/u/{me.username}</dd>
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

        {!me.emailVerified && (
          <div className="mt-5 space-y-3 border-t border-line pt-5">
            {resendState.error && <Alert kind="error">{resendState.error}</Alert>}
            {resendState.notice && <Alert kind="success">{resendState.notice}</Alert>}
            <p className="text-sm leading-relaxed text-muted">
              Your email is not verified yet. We can send the verification link again.
            </p>
            <button
              type="button"
              onClick={() => void resendVerification()}
              disabled={resendState.busy}
              className="btn-ghost"
            >
              {resendState.busy ? "Sending…" : "Resend verification email"}
            </button>
          </div>
        )}
      </section>

      <section aria-label="Change username">
        <h2 className="font-serif text-2xl tracking-tight">Username</h2>
        <p className="mt-1 text-sm text-muted">
          Your public page address follows your username: /u/{username.trim() || me.username}.
          The old address stops working once you change it.
        </p>
        <form onSubmit={changeUsername} className="card mt-4 space-y-4 p-5 sm:p-6">
          {usernameState.error && <Alert kind="error">{usernameState.error}</Alert>}
          {usernameState.notice && <Alert kind="success">{usernameState.notice}</Alert>}
          <Field label="Username" htmlFor="username" hint="Letters, numbers, and underscores. Must be unique.">
            <input
              id="username"
              required
              autoComplete="username"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              className="input font-mono text-[13px]"
              placeholder="your_username" pattern="[a-z0-9_]{3,30}" title="3–30 characters: lowercase letters, numbers, underscores"
            />
          </Field>
          <button
            type="submit"
            className="btn-primary"
            disabled={usernameState.busy || username.trim() === me.username || !username.trim()}
          >
            {usernameState.busy ? "Changing…" : "Change username"}
          </button>
        </form>
      </section>

      <section aria-label="Display name">
        <h2 className="font-serif text-2xl tracking-tight">Display name</h2>
        <p className="mt-1 text-sm text-muted">Shown across your dashboard and your public page.</p>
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
        <p className="mt-1 text-sm text-muted">For security, changing your password signs you out everywhere. Please log in again after.</p>
        <form onSubmit={changePassword} className="card mt-4 space-y-4 p-5 sm:p-6">
          {pwState.error && <Alert kind="error">{pwState.error}</Alert>}
          {pwState.notice && <Alert kind="success">{pwState.notice}</Alert>}
          <Field label="Current password" htmlFor="currentPassword">
            <input id="currentPassword" type="password" autoComplete="current-password" required value={pw.current} onChange={(e) => setPw((s) => ({ ...s, current: e.target.value }))} className="input" placeholder="••••••••" />
          </Field>
          <Field label="New password" htmlFor="newPassword" hint="10–72 characters.">
            <input id="newPassword" type="password" autoComplete="new-password" required minLength={10} maxLength={72} value={pw.next} onChange={(e) => setPw((s) => ({ ...s, next: e.target.value }))} className="input" placeholder="••••••••" />
          </Field>
          <Field label="Confirm new password" htmlFor="confirmPassword">
            <input id="confirmPassword" type="password" autoComplete="new-password" required minLength={10} maxLength={72} value={pw.confirm} onChange={(e) => setPw((s) => ({ ...s, confirm: e.target.value }))} className="input" placeholder="••••••••" />
          </Field>
          <button type="submit" className="btn-primary" disabled={pwState.busy}>
            {pwState.busy ? "Changing…" : "Change password"}
          </button>
        </form>
      </section>

      <section aria-label="Delete account">
        <h2 className="font-serif text-2xl tracking-tight text-danger">Delete account</h2>
        <p className="mt-1 text-sm text-muted">Permanent. Your posts and comments are removed, your profile stops being public, and all sessions are signed out. Your username stays reserved so no one can impersonate you.</p>
        <form onSubmit={deleteAccount} className="card mt-4 space-y-4 border-danger/40 p-5 sm:p-6">
          {delState.error && <Alert kind="error">{delState.error}</Alert>}
          <Field label="Current password" htmlFor="deletePassword">
            <input id="deletePassword" type="password" autoComplete="current-password" required value={del.password} onChange={(e) => setDel((s) => ({ ...s, password: e.target.value }))} className="input" placeholder="••••••••" />
          </Field>
          <Field label={`Type your username (${me?.username ?? ""}) to confirm`} htmlFor="deleteConfirmUsername">
            <input id="deleteConfirmUsername" required value={del.confirmUsername} onChange={(e) => setDel((s) => ({ ...s, confirmUsername: e.target.value }))} className="input" placeholder={me?.username ?? ""} />
          </Field>
          <button type="submit" className="btn-primary !bg-danger" disabled={delState.busy || !me || del.confirmUsername.trim() !== me.username}>
            {delState.busy ? "Deleting…" : "Delete my account"}
          </button>
        </form>
      </section>
    </div>
  );
}
