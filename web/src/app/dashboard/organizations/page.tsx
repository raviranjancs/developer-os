"use client";

/**
 * VEYRA Phase 2 — Organizations dashboard.
 * List/create/edit/delete organizations, manage members and roles,
 * send/revoke invites (raw token shown once, copyable), accept/decline
 * invites addressed to me (by id or by shared token), leave, and
 * transfer ownership. Role gating mirrors the backend permission
 * matrix (OWNER > ADMIN > EDITOR > MEMBER > VIEWER); the backend is
 * still the authority — its errors are shown as-is.
 */
import { useCallback, useEffect, useState, type FormEvent } from "react";
import Link from "next/link";
import {
  Building2, Check, Copy, ExternalLink, LogOut, Mail, Plus, ShieldCheck,
  Trash2, UserMinus, Users, X,
} from "lucide-react";
import {
  organizationsApi,
  type Organization,
  type OrganizationInvite,
  type OrganizationMember,
  type OrganizationRole,
  type OrganizationVisibility,
} from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { Alert, Field, PageHeading, Spinner } from "@/components/ui";

const RANK: Record<OrganizationRole, number> = {
  OWNER: 5, ADMIN: 4, EDITOR: 3, MEMBER: 2, VIEWER: 1,
};
const ALL_ROLES: OrganizationRole[] = ["OWNER", "ADMIN", "EDITOR", "MEMBER", "VIEWER"];
const INVITABLE_ROLES: OrganizationRole[] = ["ADMIN", "EDITOR", "MEMBER", "VIEWER"];

const errText = (e: unknown, fallback: string) =>
  e instanceof Error && e.message ? e.message : fallback;
const httpUrl = (v?: string | null) =>
  v && /^https?:\/\//i.test(v.trim()) ? v.trim() : null;
const fmtDate = (v?: string) => {
  if (!v) return "";
  const d = new Date(v);
  return Number.isNaN(d.getTime()) ? "" : d.toLocaleDateString(undefined, {
    day: "numeric", month: "short", year: "numeric",
  });
};

interface OrgForm {
  name: string; slug: string; description: string; logoUrl: string;
  coverImageUrl: string; websiteUrl: string; location: string;
  email: string; visibility: OrganizationVisibility;
}
const emptyForm: OrgForm = {
  name: "", slug: "", description: "", logoUrl: "", coverImageUrl: "",
  websiteUrl: "", location: "", email: "", visibility: "PUBLIC",
};
const formFrom = (o: Organization): OrgForm => ({
  name: o.name, slug: o.slug, description: o.description ?? "",
  logoUrl: o.logoUrl ?? "", coverImageUrl: o.coverImageUrl ?? "",
  websiteUrl: o.websiteUrl ?? "", location: o.location ?? "",
  email: o.email ?? "", visibility: o.visibility,
});
const formBody = (f: OrgForm) => ({
  name: f.name.trim(),
  slug: f.slug.trim(),
  description: f.description.trim(),
  logoUrl: f.logoUrl.trim(),
  coverImageUrl: f.coverImageUrl.trim(),
  websiteUrl: f.websiteUrl.trim(),
  location: f.location.trim(),
  email: f.email.trim(),
  visibility: f.visibility,
});

function OrgFields({
  idPrefix, form, setForm, slugVisibilityLocked,
}: {
  idPrefix: string;
  form: OrgForm;
  setForm: (f: OrgForm) => void;
  slugVisibilityLocked?: boolean;
}) {
  const set = (key: keyof OrgForm) =>
    (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) =>
      setForm({ ...form, [key]: e.target.value });
  const cover = httpUrl(form.coverImageUrl);
  const logo = httpUrl(form.logoUrl);
  return (
    <div className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2">
        <Field label="Name" htmlFor={`${idPrefix}-name`}>
          <input id={`${idPrefix}-name`} required value={form.name} onChange={set("name")}
            className="input" placeholder="Acme Studio" autoComplete="organization" />
        </Field>
        <Field label="URL slug" htmlFor={`${idPrefix}-slug`}
          hint={slugVisibilityLocked
            ? "Only an owner or admin can change the URL or visibility."
            : "Public page: /org/your-slug. Leave blank to derive it from the name."}>
          <input id={`${idPrefix}-slug`} value={form.slug} onChange={set("slug")}
            disabled={slugVisibilityLocked} className="input disabled:opacity-60"
            placeholder="acme-studio" autoCapitalize="none" autoCorrect="off" />
        </Field>
      </div>
      <Field label="Description" htmlFor={`${idPrefix}-description`}>
        <textarea id={`${idPrefix}-description`} rows={3} value={form.description}
          onChange={set("description")} className="input resize-y"
          placeholder="What does this organization do?" />
      </Field>
      <div className="grid gap-4 sm:grid-cols-2">
        <Field label="Logo URL" htmlFor={`${idPrefix}-logoUrl`}>
          <input id={`${idPrefix}-logoUrl`} type="url" value={form.logoUrl}
            onChange={set("logoUrl")} className="input" placeholder="https://…" />
        </Field>
        <Field label="Cover image URL" htmlFor={`${idPrefix}-coverImageUrl`}>
          <input id={`${idPrefix}-coverImageUrl`} type="url" value={form.coverImageUrl}
            onChange={set("coverImageUrl")} className="input" placeholder="https://…" />
        </Field>
      </div>
      {(cover || logo) && (
        <div className="overflow-hidden rounded-xl border border-line">
          {cover && (
            // eslint-disable-next-line @next/next/no-img-element
            <img src={cover} alt="" className="h-28 w-full object-cover" loading="lazy" />
          )}
          {logo && (
            <div className="flex items-center gap-3 bg-surface px-4 py-2.5">
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img src={logo} alt="" className="h-10 w-10 rounded-lg object-cover" loading="lazy" />
              <span className="truncate text-sm font-medium">{form.name || "Organization"}</span>
            </div>
          )}
        </div>
      )}
      <div className="grid gap-4 sm:grid-cols-2">
        <Field label="Website" htmlFor={`${idPrefix}-websiteUrl`}>
          <input id={`${idPrefix}-websiteUrl`} type="url" value={form.websiteUrl}
            onChange={set("websiteUrl")} className="input" placeholder="https://…" />
        </Field>
        <Field label="Location" htmlFor={`${idPrefix}-location`}>
          <input id={`${idPrefix}-location`} value={form.location} onChange={set("location")}
            className="input" placeholder="City, Country" />
        </Field>
        <Field label="Contact email" htmlFor={`${idPrefix}-email`}>
          <input id={`${idPrefix}-email`} type="email" value={form.email}
            onChange={set("email")} className="input" placeholder="team@example.com" />
        </Field>
        <Field label="Visibility" htmlFor={`${idPrefix}-visibility`}
          hint="Public organizations get a page at /org/slug. Private ones are members-only.">
          <select id={`${idPrefix}-visibility`} value={form.visibility}
            onChange={set("visibility")} disabled={slugVisibilityLocked}
            className="input disabled:opacity-60">
            <option value="PUBLIC">Public</option>
            <option value="PRIVATE">Private</option>
          </select>
        </Field>
      </div>
    </div>
  );
}

function Badge({ children, tone = "muted" }: { children: React.ReactNode; tone?: "muted" | "teal" | "danger" }) {
  const cls = tone === "teal"
    ? "bg-[#007A74] text-white"
    : tone === "danger"
      ? "bg-danger/10 text-danger"
      : "bg-accent-soft text-accent";
  return (
    <span className={`inline-flex shrink-0 items-center rounded-full px-2 py-0.5 text-[11px] font-semibold ${cls}`}>
      {children}
    </span>
  );
}

export default function OrganizationsPage() {
  const { user } = useAuth();
  const [orgs, setOrgs] = useState<Organization[]>([]);
  const [myInvites, setMyInvites] = useState<OrganizationInvite[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState<string | null>(null);

  const [showCreate, setShowCreate] = useState(false);
  const [createForm, setCreateForm] = useState<OrgForm>(emptyForm);

  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [editForm, setEditForm] = useState<OrgForm>(emptyForm);
  const [members, setMembers] = useState<OrganizationMember[]>([]);
  const [orgInvites, setOrgInvites] = useState<OrganizationInvite[]>([]);
  const [detailLoading, setDetailLoading] = useState(false);

  const [inviteMode, setInviteMode] = useState<"username" | "email">("username");
  const [inviteTarget, setInviteTarget] = useState("");
  const [inviteRole, setInviteRole] = useState<OrganizationRole>("MEMBER");
  const [createdToken, setCreatedToken] = useState<string | null>(null);
  const [tokenCopied, setTokenCopied] = useState(false);

  const [tokenInput, setTokenInput] = useState("");
  const [confirm, setConfirm] = useState<string | null>(null);
  const [deleteSlug, setDeleteSlug] = useState("");
  const [transferTo, setTransferTo] = useState("");

  const selected = orgs.find((o) => o.id === selectedId) ?? null;
  const myRank = selected ? RANK[selected.myRole] : 0;
  const canEdit = myRank >= RANK.EDITOR;
  const canAdmin = myRank >= RANK.ADMIN;
  const isOwner = selected?.myRole === "OWNER";
  const pendingMine = myInvites.filter((i) => i.status === "PENDING");

  const loadAll = useCallback(async () => {
    const [list, invites] = await Promise.all([
      organizationsApi.list(),
      organizationsApi.myInvites(),
    ]);
    setOrgs(Array.isArray(list) ? list : []);
    setMyInvites(Array.isArray(invites) ? invites : []);
    return Array.isArray(list) ? list : [];
  }, []);

  useEffect(() => {
    loadAll()
      .catch((e) => setError(errText(e, "Could not load your organizations.")))
      .finally(() => setLoading(false));
  }, [loadAll]);

  const loadDetail = useCallback(async (org: Organization) => {
    setDetailLoading(true);
    setConfirm(null);
    setCreatedToken(null);
    setDeleteSlug("");
    setTransferTo("");
    try {
      const roster = await organizationsApi.members(org.id);
      setMembers(Array.isArray(roster) ? roster : []);
      if (RANK[org.myRole] >= RANK.ADMIN) {
        const invites = await organizationsApi.invites(org.id);
        setOrgInvites(Array.isArray(invites) ? invites : []);
      } else {
        setOrgInvites([]);
      }
    } catch (e) {
      setError(errText(e, "Could not load organization details."));
    } finally {
      setDetailLoading(false);
    }
  }, []);

  function selectOrg(org: Organization) {
    setSelectedId(org.id);
    setEditForm(formFrom(org));
    setError(null);
    void loadDetail(org);
  }

  /** Run an action with shared busy/error/notice handling. */
  async function run(key: string, fn: () => Promise<string | void>) {
    setBusy(key);
    setError(null);
    setNotice(null);
    try {
      const message = await fn();
      if (message) setNotice(message);
    } catch (e) {
      setError(errText(e, "Something went wrong. Please try again."));
    } finally {
      setBusy(null);
    }
  }

  async function refreshKeepingSelection() {
    const list = await loadAll();
    const current = list.find((o) => o.id === selectedId);
    if (current) {
      setEditForm(formFrom(current));
      await loadDetail(current);
    } else {
      setSelectedId(null);
      setMembers([]);
      setOrgInvites([]);
    }
  }

  const onCreate = (e: FormEvent) => {
    e.preventDefault();
    void run("create", async () => {
      const org = await organizationsApi.create(formBody(createForm));
      setCreateForm(emptyForm);
      setShowCreate(false);
      await loadAll();
      selectOrg(org);
      return `Organization “${org.name}” created — you are its owner.`;
    });
  };

  const onSaveEdit = (e: FormEvent) => {
    e.preventDefault();
    if (!selected) return;
    void run("edit", async () => {
      const body = formBody(editForm);
      // EDITORs cannot change slug/visibility; don't even send them.
      const payload = canAdmin ? body : { ...body, slug: undefined, visibility: undefined };
      const updated = await organizationsApi.update(selected.id, payload);
      setOrgs((prev) => prev.map((o) => (o.id === updated.id ? updated : o)));
      setEditForm(formFrom(updated));
      return "Organization saved.";
    });
  };

  const onInvite = (e: FormEvent) => {
    e.preventDefault();
    if (!selected) return;
    const target = inviteTarget.trim();
    if (!target) return;
    void run("invite", async () => {
      const created = await organizationsApi.createInvite(selected.id, {
        ...(inviteMode === "username" ? { username: target } : { email: target }),
        role: inviteRole,
      });
      setCreatedToken(created.token);
      setTokenCopied(false);
      setInviteTarget("");
      const invites = await organizationsApi.invites(selected.id);
      setOrgInvites(Array.isArray(invites) ? invites : []);
      return `Invite sent to @${created.invite.invitedUsername}. Copy the token below — it is shown only once.`;
    });
  };

  async function copyToken() {
    if (!createdToken) return;
    try {
      await navigator.clipboard.writeText(createdToken);
      setTokenCopied(true);
    } catch {
      setError("Copy failed — select the token text and copy it manually.");
    }
  }

  if (loading) return <Spinner label="Loading organizations…" />;

  return (
    <div className="space-y-8">
      <PageHeading
        eyebrow="Workspace"
        title="Organizations"
        description="Teams and companies you belong to. Create one, invite existing members by username or email, and publish a public page at /org/your-slug."
        action={
          <button type="button" onClick={() => setShowCreate((v) => !v)} className="btn-primary">
            {showCreate ? <X size={16} aria-hidden /> : <Plus size={16} aria-hidden />}
            {showCreate ? "Close" : "New organization"}
          </button>
        }
      />
      {error && <Alert kind="error">{error}</Alert>}
      {notice && <Alert kind="success">{notice}</Alert>}

      {showCreate && (
        <form onSubmit={onCreate} className="card space-y-4 p-5 sm:p-6">
          <h2 className="font-serif text-xl tracking-tight">Create organization</h2>
          <OrgFields idPrefix="create-org" form={createForm} setForm={setCreateForm} />
          <button type="submit" className="btn-primary" disabled={busy === "create"}>
            {busy === "create" ? "Creating…" : "Create organization"}
          </button>
        </form>
      )}

      {/* Invites addressed to me */}
      <section aria-label="Invites for you" className="card p-5 sm:p-6">
        <h2 className="flex items-center gap-2 font-serif text-xl tracking-tight">
          <Mail size={19} aria-hidden className="text-[#007A74]" /> Invites for you
          {pendingMine.length > 0 && <Badge tone="teal">{pendingMine.length} pending</Badge>}
        </h2>
        {myInvites.length === 0 ? (
          <p className="mt-2 text-sm text-muted">
            No invites yet. When an organization invites your username or email, it appears here.
          </p>
        ) : (
          <ul className="mt-4 space-y-3">
            {myInvites.map((invite) => (
              <li key={invite.id}
                className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-line px-4 py-3">
                <div className="min-w-0">
                  <p className="truncate text-sm font-semibold">
                    {invite.organizationName}{" "}
                    <span className="font-normal text-faint">/org/{invite.organizationSlug}</span>
                  </p>
                  <p className="mt-0.5 text-xs text-muted">
                    Invited by @{invite.invitedByUsername} as {invite.role.toLowerCase()}
                    {invite.expiresAt && invite.status === "PENDING"
                      ? ` · expires ${fmtDate(invite.expiresAt)}` : ""}
                  </p>
                </div>
                <div className="flex shrink-0 items-center gap-2">
                  <Badge tone={invite.status === "PENDING" ? "teal" : "muted"}>{invite.status}</Badge>
                  {invite.status === "PENDING" && (
                    <>
                      <button type="button" disabled={busy !== null}
                        className="btn-primary px-3.5 py-1.5 text-[13px] disabled:opacity-50"
                        onClick={() => void run(`accept-${invite.id}`, async () => {
                          const org = await organizationsApi.acceptInvite(invite.id);
                          await loadAll();
                          selectOrg(org);
                          return `You joined “${org.name}” as ${org.myRole.toLowerCase()}.`;
                        })}>
                        <Check size={14} aria-hidden /> Accept
                      </button>
                      <button type="button" disabled={busy !== null}
                        className="btn-ghost px-3.5 py-1.5 text-[13px] disabled:opacity-50"
                        onClick={() => { if (window.confirm(`Decline the invite to "${invite.organizationName}"?`)) void run(`decline-${invite.id}`, async () => {
                          await organizationsApi.declineInvite(invite.id);
                          await loadAll();
                          return `Invite to “${invite.organizationName}” declined.`;
                        }); }}>
                        Decline
                      </button>
                    </>
                  )}
                </div>
              </li>
            ))}
          </ul>
        )}
        <form
          className="mt-5 flex flex-col gap-2 border-t border-line pt-4 sm:flex-row sm:items-end"
          onSubmit={(e) => {
            e.preventDefault();
            const token = tokenInput.trim();
            if (!token) return;
            void run("accept-token", async () => {
              const org = await organizationsApi.acceptInviteByToken(token);
              setTokenInput("");
              await loadAll();
              selectOrg(org);
              return `You joined “${org.name}” as ${org.myRole.toLowerCase()}.`;
            });
          }}
        >
          <div className="min-w-0 flex-1">
            <Field label="Have an invite token?" htmlFor="invite-token"
              hint="Paste a token an admin shared with you. It only works for the invited account.">
              <input id="invite-token" value={tokenInput}
                onChange={(e) => setTokenInput(e.target.value)} className="input"
                placeholder="Paste invite token" autoComplete="off" />
            </Field>
          </div>
          <button type="submit" className="btn-ghost shrink-0" disabled={busy !== null || !tokenInput.trim()}>
            Accept with token
          </button>
        </form>
      </section>

      {/* My organizations */}
      <section aria-label="Your organizations">
        <h2 className="flex items-center gap-2 font-serif text-xl tracking-tight">
          <Building2 size={19} aria-hidden className="text-[#007A74]" /> Your organizations
        </h2>
        {orgs.length === 0 ? (
          <p className="mt-2 text-sm text-muted">
            You do not belong to any organization yet — create one above, or accept an invite.
          </p>
        ) : (
          <div className="mt-4 grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {orgs.map((org) => {
              const logo = httpUrl(org.logoUrl);
              const active = org.id === selectedId;
              return (
                <button key={org.id} type="button" onClick={() => selectOrg(org)}
                  aria-pressed={active}
                  className={`card min-w-0 p-4 text-left ${active ? "border-[#007A74] ring-2 ring-[#007A74]/30" : ""}`}>
                  <span className="flex items-center gap-3">
                    {logo ? (
                      // eslint-disable-next-line @next/next/no-img-element
                      <img src={logo} alt="" className="h-11 w-11 shrink-0 rounded-lg object-cover" loading="lazy" />
                    ) : (
                      <span aria-hidden className="flex h-11 w-11 shrink-0 items-center justify-center rounded-lg bg-[#007A74] text-base font-bold text-white">
                        {org.name.trim().slice(0, 1).toUpperCase() || "?"}
                      </span>
                    )}
                    <span className="min-w-0">
                      <span className="block truncate font-semibold">{org.name}</span>
                      <span className="block truncate text-xs text-faint">/org/{org.slug}</span>
                    </span>
                  </span>
                  <span className="mt-3 flex flex-wrap items-center gap-1.5">
                    <Badge tone="teal">{org.myRole}</Badge>
                    <Badge>{org.visibility}</Badge>
                    <Badge>
                      <Users size={11} aria-hidden className="mr-1" />
                      {org.memberCount} {org.memberCount === 1 ? "member" : "members"}
                    </Badge>
                  </span>
                </button>
              );
            })}
          </div>
        )}
      </section>

      {/* Selected organization detail */}
      {selected && (
        <section aria-label={`${selected.name} settings`} className="space-y-6">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h2 className="min-w-0 truncate font-serif text-2xl tracking-tight">{selected.name}</h2>
            <div className="flex flex-wrap items-center gap-2">
              <Badge tone="teal">You are {selected.myRole}</Badge>
              {selected.visibility === "PUBLIC" && (
                <Link href={`/org/${selected.slug}`}
                  className="btn-ghost px-3.5 py-1.5 text-[13px]">
                  Public page <ExternalLink size={13} aria-hidden />
                </Link>
              )}
            </div>
          </div>
          {detailLoading && <Spinner label="Loading members…" />}

          {canEdit ? (
            <form onSubmit={onSaveEdit} className="card space-y-4 p-5 sm:p-6">
              <h3 className="font-serif text-lg tracking-tight">Organization profile</h3>
              <OrgFields idPrefix="edit-org" form={editForm} setForm={setEditForm}
                slugVisibilityLocked={!canAdmin} />
              <button type="submit" className="btn-primary" disabled={busy === "edit"}>
                {busy === "edit" ? "Saving…" : "Save changes"}
              </button>
            </form>
          ) : (
            <div className="card p-5 sm:p-6">
              <h3 className="font-serif text-lg tracking-tight">Organization profile</h3>
              <p className="mt-1 text-sm text-muted">
                Your role ({selected.myRole.toLowerCase()}) is read-only here. An editor,
                admin or owner can change the profile.
              </p>
              {selected.description && (
                <p className="mt-3 whitespace-pre-line text-sm leading-relaxed text-muted">
                  {selected.description}
                </p>
              )}
            </div>
          )}

          {/* Members */}
          <div className="card p-5 sm:p-6">
            <h3 className="flex items-center gap-2 font-serif text-lg tracking-tight">
              <Users size={18} aria-hidden className="text-[#007A74]" /> Members
              <Badge>{members.length}</Badge>
            </h3>
            {members.length === 0 && !detailLoading ? (
              <p className="mt-2 text-sm text-muted">No members loaded.</p>
            ) : (
              <ul className="mt-4 space-y-2.5">
                {members.map((member) => {
                  const isSelf = user?.username === member.username;
                  const manageable = !isSelf && (
                    isOwner ||
                    (selected.myRole === "ADMIN" && RANK[member.role] < RANK.ADMIN));
                  const roleOptions = isOwner
                    ? ALL_ROLES
                    : INVITABLE_ROLES.filter((r) => RANK[r] < RANK.ADMIN);
                  const confirmKey = `remove-${member.userId}`;
                  return (
                    <li key={member.userId}
                      className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-line px-4 py-3">
                      <div className="min-w-0">
                        <p className="truncate text-sm font-semibold">
                          {member.displayName?.trim() || `@${member.username}`}
                          {isSelf && <span className="ml-1.5 font-normal text-faint">(you)</span>}
                        </p>
                        <p className="text-xs text-muted">
                          @{member.username}
                          {member.joinedAt ? ` · joined ${fmtDate(member.joinedAt)}` : ""}
                        </p>
                      </div>
                      <div className="flex shrink-0 flex-wrap items-center gap-2">
                        {manageable ? (
                          <>
                            <label className="sr-only" htmlFor={`role-${member.userId}`}>
                              Role for @{member.username}
                            </label>
                            <select id={`role-${member.userId}`} value={member.role}
                              disabled={busy !== null}
                              className="rounded-lg border border-line bg-raised px-2 py-1.5 text-[13px] font-medium"
                              onChange={(e) => {
                                const role = e.target.value as OrganizationRole;
                                void run(`role-${member.userId}`, async () => {
                                  await organizationsApi.updateMemberRole(selected.id, member.userId, role);
                                  await refreshKeepingSelection();
                                  return `@${member.username} is now ${role.toLowerCase()}.`;
                                });
                              }}>
                              {roleOptions.map((r) => <option key={r} value={r}>{r}</option>)}
                            </select>
                            {confirm === confirmKey ? (
                              <>
                                <button type="button" disabled={busy !== null}
                                  className="rounded-lg bg-danger px-3 py-1.5 text-[13px] font-semibold text-white disabled:opacity-50"
                                  onClick={() => void run(confirmKey, async () => {
                                    await organizationsApi.removeMember(selected.id, member.userId);
                                    setConfirm(null);
                                    await refreshKeepingSelection();
                                    return `@${member.username} removed from ${selected.name}.`;
                                  })}>
                                  Confirm remove
                                </button>
                                <button type="button" className="btn-ghost px-3 py-1.5 text-[13px]"
                                  onClick={() => setConfirm(null)}>Cancel</button>
                              </>
                            ) : (
                              <button type="button" disabled={busy !== null}
                                className="btn-ghost px-3 py-1.5 text-[13px] text-danger disabled:opacity-50"
                                onClick={() => setConfirm(confirmKey)}>
                                <UserMinus size={14} aria-hidden /> Remove
                              </button>
                            )}
                          </>
                        ) : (
                          <Badge tone={member.role === "OWNER" ? "teal" : "muted"}>{member.role}</Badge>
                        )}
                      </div>
                    </li>
                  );
                })}
              </ul>
            )}
            <p className="mt-3 text-xs leading-relaxed text-faint">
              Owners manage everyone. Admins manage members below admin and cannot grant
              admin or owner. Your own role changes via transfer ownership or leaving.
            </p>
          </div>

          {/* Invites (admin+) */}
          {canAdmin && (
            <div className="card space-y-5 p-5 sm:p-6">
              <h3 className="flex items-center gap-2 font-serif text-lg tracking-tight">
                <Mail size={18} aria-hidden className="text-[#007A74]" /> Invite members
              </h3>
              <form onSubmit={onInvite} className="space-y-3">
                <div className="flex flex-wrap gap-2" role="group" aria-label="Invite by">
                  {(["username", "email"] as const).map((mode) => (
                    <button key={mode} type="button" aria-pressed={inviteMode === mode}
                      onClick={() => setInviteMode(mode)}
                      className={`rounded-lg px-3.5 py-1.5 text-[13px] font-semibold ${
                        inviteMode === mode
                          ? "bg-[#007A74] text-white"
                          : "border border-line bg-raised text-muted hover:text-ink"}`}>
                      By {mode}
                    </button>
                  ))}
                </div>
                <div className="grid gap-3 sm:grid-cols-[1fr_auto_auto] sm:items-end">
                  <Field label={inviteMode === "username" ? "Username" : "Email"}
                    htmlFor="invite-target"
                    hint="The person must already have an account. Invites expire in 7 days.">
                    <input id="invite-target" required value={inviteTarget}
                      onChange={(e) => setInviteTarget(e.target.value)} className="input"
                      type={inviteMode === "email" ? "email" : "text"}
                      placeholder={inviteMode === "username" ? "username" : "person@example.com"}
                      autoCapitalize="none" autoCorrect="off" />
                  </Field>
                  <Field label="Role" htmlFor="invite-role">
                    <select id="invite-role" value={inviteRole}
                      onChange={(e) => setInviteRole(e.target.value as OrganizationRole)}
                      className="input">
                      {INVITABLE_ROLES.map((r) => <option key={r} value={r}>{r}</option>)}
                    </select>
                  </Field>
                  <button type="submit" className="btn-primary" disabled={busy === "invite"}>
                    {busy === "invite" ? "Inviting…" : "Send invite"}
                  </button>
                </div>
              </form>

              {createdToken && (
                <div className="rounded-xl border border-[#007A74]/50 bg-accent-soft p-4">
                  <p className="flex items-center gap-2 text-sm font-semibold">
                    <ShieldCheck size={16} aria-hidden className="text-[#007A74]" />
                    Invite token — shown only once
                  </p>
                  <p className="mt-1 text-xs leading-relaxed text-muted">
                    Share it with the invited person if they prefer accepting by token.
                    It cannot be shown again; revoke and re-invite if it is lost.
                  </p>
                  <div className="mt-3 flex flex-col gap-2 sm:flex-row">
                    <input readOnly value={createdToken} aria-label="Invite token"
                      onFocus={(e) => e.target.select()}
                      className="input min-w-0 flex-1 font-mono text-xs" />
                    <button type="button" onClick={() => void copyToken()}
                      className="btn-primary shrink-0 px-4 py-2 text-[13px]">
                      {tokenCopied ? <Check size={14} aria-hidden /> : <Copy size={14} aria-hidden />}
                      {tokenCopied ? "Copied" : "Copy token"}
                    </button>
                    <button type="button" onClick={() => setCreatedToken(null)}
                      className="btn-ghost shrink-0 px-4 py-2 text-[13px]">Dismiss</button>
                  </div>
                </div>
              )}

              <div>
                <h4 className="text-sm font-semibold">Organization invites</h4>
                {orgInvites.length === 0 ? (
                  <p className="mt-1.5 text-sm text-muted">No invites sent yet.</p>
                ) : (
                  <ul className="mt-3 space-y-2.5">
                    {orgInvites.map((invite) => (
                      <li key={invite.id}
                        className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-line px-4 py-3">
                        <div className="min-w-0">
                          <p className="truncate text-sm font-semibold">@{invite.invitedUsername}</p>
                          <p className="text-xs text-muted">
                            {invite.role.toLowerCase()} · invited by @{invite.invitedByUsername}
                            {invite.expiresAt ? ` · expires ${fmtDate(invite.expiresAt)}` : ""}
                          </p>
                        </div>
                        <div className="flex shrink-0 items-center gap-2">
                          <Badge tone={invite.status === "PENDING" ? "teal" : "muted"}>
                            {invite.status}
                          </Badge>
                          {invite.status === "PENDING" && (
                            <button type="button" disabled={busy !== null}
                              className="btn-ghost px-3 py-1.5 text-[13px] text-danger disabled:opacity-50"
                              onClick={() => { if (window.confirm(`Revoke the invite for @${invite.invitedUsername}?`)) void run(`revoke-${invite.id}`, async () => {
                                await organizationsApi.revokeInvite(selected.id, invite.id);
                                const invites = await organizationsApi.invites(selected.id);
                                setOrgInvites(Array.isArray(invites) ? invites : []);
                                return `Invite for @${invite.invitedUsername} revoked.`;
                              }); }}>
                              Revoke
                            </button>
                          )}
                        </div>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            </div>
          )}

          {/* Ownership / danger zone */}
          <div className="card space-y-5 border-danger/40 p-5 sm:p-6">
            <h3 className="font-serif text-lg tracking-tight">Membership &amp; ownership</h3>

            {isOwner && (
              <div className="space-y-2">
                <p className="text-sm font-semibold">Transfer ownership</p>
                <p className="text-xs leading-relaxed text-muted">
                  The selected member becomes owner and you become admin. This takes
                  effect immediately.
                </p>
                <div className="flex flex-col gap-2 sm:flex-row sm:items-center">
                  <label className="sr-only" htmlFor="transfer-to">New owner</label>
                  <select id="transfer-to" value={transferTo}
                    onChange={(e) => { setTransferTo(e.target.value); setConfirm(null); }}
                    className="input min-w-0 flex-1">
                    <option value="">Select a member…</option>
                    {members
                      .filter((m) => m.username !== user?.username)
                      .map((m) => (
                        <option key={m.userId} value={m.userId}>
                          @{m.username} ({m.role.toLowerCase()})
                        </option>
                      ))}
                  </select>
                  {confirm === "transfer" ? (
                    <>
                      <button type="button" disabled={busy !== null || !transferTo}
                        className="rounded-lg bg-danger px-4 py-2.5 text-sm font-semibold text-white disabled:opacity-50"
                        onClick={() => void run("transfer", async () => {
                          const updated = await organizationsApi.transferOwnership(selected.id, transferTo);
                          setConfirm(null);
                          setOrgs((prev) => prev.map((o) => (o.id === updated.id ? updated : o)));
                          await refreshKeepingSelection();
                          return `Ownership of “${selected.name}” transferred. You are now admin.`;
                        })}>
                        Confirm transfer
                      </button>
                      <button type="button" className="btn-ghost" onClick={() => setConfirm(null)}>
                        Cancel
                      </button>
                    </>
                  ) : (
                    <button type="button" disabled={!transferTo}
                      className="btn-ghost shrink-0 disabled:opacity-50"
                      onClick={() => setConfirm("transfer")}>
                      Transfer ownership
                    </button>
                  )}
                </div>
              </div>
            )}

            <div className="flex flex-wrap items-center justify-between gap-3 border-t border-line pt-4">
              <div className="min-w-0">
                <p className="text-sm font-semibold">Leave organization</p>
                <p className="text-xs text-muted">
                  {isOwner
                    ? "A sole owner cannot leave — transfer ownership or delete the organization first."
                    : "You lose access immediately. An admin can invite you back."}
                </p>
              </div>
              {confirm === "leave" ? (
                <span className="flex shrink-0 gap-2">
                  <button type="button" disabled={busy !== null}
                    className="rounded-lg bg-danger px-4 py-2 text-sm font-semibold text-white disabled:opacity-50"
                    onClick={() => void run("leave", async () => {
                      await organizationsApi.leave(selected.id);
                      setConfirm(null);
                      setSelectedId(null);
                      await loadAll();
                      return `You left “${selected.name}”.`;
                    })}>
                    Confirm leave
                  </button>
                  <button type="button" className="btn-ghost px-4 py-2" onClick={() => setConfirm(null)}>
                    Cancel
                  </button>
                </span>
              ) : (
                <button type="button" className="btn-ghost shrink-0 text-danger"
                  onClick={() => setConfirm("leave")}>
                  <LogOut size={14} aria-hidden /> Leave
                </button>
              )}
            </div>

            {isOwner && (
              <div className="space-y-2 border-t border-line pt-4">
                <p className="text-sm font-semibold text-danger">Delete organization</p>
                <p className="text-xs leading-relaxed text-muted">
                  Permanently deletes the organization, its memberships and invites.
                  Type <span className="font-mono font-semibold">{selected.slug}</span> to confirm.
                </p>
                <div className="flex flex-col gap-2 sm:flex-row sm:items-center">
                  <label className="sr-only" htmlFor="delete-slug">Type the slug to confirm deletion</label>
                  <input id="delete-slug" value={deleteSlug}
                    onChange={(e) => setDeleteSlug(e.target.value)}
                    className="input min-w-0 flex-1" placeholder={selected.slug}
                    autoCapitalize="none" autoCorrect="off" />
                  <button type="button"
                    disabled={busy !== null || deleteSlug.trim() !== selected.slug}
                    className="inline-flex shrink-0 items-center justify-center gap-2 rounded-lg bg-danger px-4 py-2.5 text-sm font-semibold text-white disabled:opacity-50"
                    onClick={() => void run("delete", async () => {
                      await organizationsApi.remove(selected.id);
                      setSelectedId(null);
                      setDeleteSlug("");
                      await loadAll();
                      return `Organization “${selected.name}” deleted.`;
                    })}>
                    <Trash2 size={14} aria-hidden /> Delete organization
                  </button>
                </div>
              </div>
            )}
          </div>
        </section>
      )}
    </div>
  );
}
