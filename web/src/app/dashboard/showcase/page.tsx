"use client";

import { useEffect, useRef, useState, type FormEvent } from "react";
import { ImageUp, Trash2 } from "lucide-react";
import { compact, meApi, type Profile } from "@/lib/api";
import { formatBytes, prepareAvatarFile } from "@/lib/image-resize";
import { Alert, Field, PageHeading, Spinner } from "@/components/ui";
import { CrudSection } from "@/components/crud";
import { PublishControls } from "@/components/publish-controls";
import { ProjectSubresources } from "@/components/project-subresources";

const emptyProfile = {
  fullName: "",
  headline: "",
  bio: "",
  avatarUrl: "",
  location: "",
  email: "",
  currentFocus: "",
  resumeUrl: "",
  coverImageUrl: "",
  profileVisibility: "PUBLIC" as "PUBLIC" | "PRIVATE",
  availableForHire: false,
  emailPublic: false,
};

function ProfileForm() {
  const [form, setForm] = useState(emptyProfile);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [avatarFile, setAvatarFile] = useState<File | null>(null);
  const [avatarPreview, setAvatarPreview] = useState<string | null>(null);
  const [avatarBusy, setAvatarBusy] = useState(false);
  const [avatarPreparing, setAvatarPreparing] = useState(false);
  const [avatarError, setAvatarError] = useState<string | null>(null);
  const [avatarInfo, setAvatarInfo] = useState<string | null>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    meApi
      .getProfile()
      .then((p: Profile) =>
        setForm({
          fullName: p.fullName ?? "",
          headline: p.headline ?? "",
          bio: p.bio ?? "",
          avatarUrl: p.avatarUrl ?? "",
          location: p.location ?? "",
          email: p.email ?? "",
          currentFocus: p.currentFocus ?? "",
          resumeUrl: p.resumeUrl ?? "",
          coverImageUrl: p.coverImageUrl ?? "",
          profileVisibility: p.profileVisibility ?? "PUBLIC",
          availableForHire: Boolean(p.availableForHire),
          emailPublic: Boolean(p.emailPublic),
        }),
      )
      .catch((e: unknown) =>
        setError(e instanceof Error ? e.message : "Could not load your profile."),
      )
      .finally(() => setLoading(false));
  }, []);

  const set =
    (key: keyof typeof form) =>
    (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) =>
      setForm((f) => ({
        ...f,
        [key]: e.target.type === "checkbox" ? (e.target as HTMLInputElement).checked : e.target.value,
      }));

  function clearAvatarPick() {
    setAvatarFile(null);
    setAvatarInfo(null);
    setAvatarPreview((prev) => {
      if (prev) URL.revokeObjectURL(prev);
      return null;
    });
    if (fileInputRef.current) fileInputRef.current.value = "";
  }

  // Phase 20: validate, then resize/compress to max 512px WebP/JPEG
  // on the client (strips EXIF too) before the existing multipart
  // upload. The preview shows exactly the file that will be sent.
  async function onPickAvatar(file: File | null) {
    setAvatarError(null);
    if (!file) {
      clearAvatarPick();
      return;
    }
    setAvatarPreparing(true);
    try {
      const prepared = await prepareAvatarFile(file);
      setAvatarFile(prepared.file);
      setAvatarPreview((prev) => {
        if (prev) URL.revokeObjectURL(prev);
        return URL.createObjectURL(prepared.file);
      });
      setAvatarInfo(
        prepared.resized
          ? `Ready: ${prepared.width}×${prepared.height}px, ${formatBytes(prepared.file.size)} (shrunk from ${formatBytes(file.size)}).`
          : `Ready: ${formatBytes(prepared.file.size)}.`,
      );
    } catch (err) {
      clearAvatarPick();
      setAvatarError(
        err instanceof Error ? err.message : "That image could not be read — pick a JPG, PNG or WebP.",
      );
    } finally {
      setAvatarPreparing(false);
    }
  }

  useEffect(
    () => () => {
      if (avatarPreview) URL.revokeObjectURL(avatarPreview);
    },
    // Revoke only on unmount; replacement revokes in onPickAvatar.
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [],
  );

  async function uploadAvatar() {
    if (!avatarFile) return;
    setAvatarBusy(true);
    setError(null);
    setNotice(null);
    try {
      const profile = await meApi.uploadAvatar(avatarFile);
      setForm((f) => ({ ...f, avatarUrl: profile.avatarUrl ?? f.avatarUrl }));
      clearAvatarPick();
      setNotice("Profile picture uploaded. Re-publish to show it on your public page.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not upload your profile picture.");
    } finally {
      setAvatarBusy(false);
    }
  }

  async function deleteAvatar() {
    setAvatarBusy(true);
    setError(null);
    setNotice(null);
    try {
      const profile = await meApi.deleteAvatar();
      setForm((f) => ({ ...f, avatarUrl: profile?.avatarUrl ?? "" }));
      clearAvatarPick();
      setNotice("Profile picture removed.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not remove your profile picture.");
    } finally {
      setAvatarBusy(false);
    }
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const { availableForHire, emailPublic, email, avatarUrl, profileVisibility, ...rest } = form;
      await meApi.putProfile({
        // Send cleared fields as "" so clearing actually clears
        // server-side (compact() silently kept the old value).
        ...Object.fromEntries(Object.entries(rest).map(([k, v]) => [k, v.trim()])),
        // An uploaded picture is stored as a data: URI and managed by
        // the avatar endpoint — never round-trip it through this form.
        // A typed http(s) URL (or clearing the field) is sent as-is.
        ...(avatarUrl.trim().startsWith("data:")
          ? {}
          : { avatarUrl: avatarUrl.trim() }),
        // Email is sent even when blank so clearing the field clears it
        // server-side; it is only shown publicly when emailPublic is on.
        email: email.trim(),
        availableForHire,
        emailPublic,
        profileVisibility,
      });
      setNotice("Profile saved.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not save your profile.");
    } finally {
      setSaving(false);
    }
  }

  if (loading) return <Spinner label="Loading your profile…" />;

  return (
    <section aria-label="Profile">
      <h2 className="font-serif text-2xl tracking-tight">Profile</h2>
      <p className="mt-1 max-w-lg text-sm leading-relaxed text-muted">
        The masthead of your public page: who you are, what you do, and what
        you are focused on now.
      </p>
      <form onSubmit={onSubmit} className="card mt-5 space-y-4 p-5 sm:p-6">
        {error && <Alert kind="error">{error}</Alert>}
        {notice && <Alert kind="success">{notice}</Alert>}
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Full name" htmlFor="fullName">
            <input id="fullName" value={form.fullName} onChange={set("fullName")} className="input" placeholder="Your full name" autoComplete="name" />
          </Field>
          <Field label="Location" htmlFor="location">
            <input id="location" value={form.location} onChange={set("location")} className="input" placeholder="City, Country" />
          </Field>
        </div>
        <Field label="Headline" htmlFor="headline" hint="One line: what you build, and for whom.">
          <input id="headline" value={form.headline} onChange={set("headline")} className="input" placeholder="Backend engineer crafting reliable APIs" />
        </Field>
        <Field label="Cover image URL" htmlFor="coverImageUrl" hint="Banner across the top of your public page. Leave blank for no cover.">
          <input id="coverImageUrl" type="url" value={form.coverImageUrl} onChange={set("coverImageUrl")} className="input" placeholder="https://…" />
        </Field>
        {/^https?:\/\//i.test(form.coverImageUrl.trim()) && (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={form.coverImageUrl.trim()} alt="Cover preview" className="h-32 w-full rounded-xl border border-line object-cover" loading="lazy" />
        )}
        <Field label="Profile visibility" htmlFor="profileVisibility" hint="Private hides your public page, activity, Ask AI and contact form — visitors see “not found”. Your dashboard is unaffected.">
          <select id="profileVisibility" value={form.profileVisibility} onChange={set("profileVisibility")} className="input">
            <option value="PUBLIC">Public — anyone can view my page</option>
            <option value="PRIVATE">Private — hidden from the public</option>
          </select>
        </Field>
        <Field label="Bio" htmlFor="bio">
          <textarea id="bio" rows={5} value={form.bio} onChange={set("bio")} className="input resize-y" placeholder="A short paragraph about your work, your craft, and what you care about." />
        </Field>
        <Field label="Current focus" htmlFor="currentFocus" hint="What you are building or learning right now.">
          <input id="currentFocus" value={form.currentFocus} onChange={set("currentFocus")} className="input" placeholder="Building Shilp, a multi-user portfolio platform" />
        </Field>
        <div className="rounded-lg border border-line p-4">
          <p className="label">Profile picture</p>
          <div className="flex flex-wrap items-center gap-4">
            {avatarPreview ||
            (/^https?:\/\//i.test(form.avatarUrl) || form.avatarUrl.startsWith("data:image/")) ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img
                src={avatarPreview ?? form.avatarUrl}
                alt="Your profile picture"
                width={72}
                height={72}
                decoding="async"
                className="h-[72px] w-[72px] shrink-0 rounded-full border border-line object-cover"
              />
            ) : (
              <div
                aria-hidden
                className="flex h-[72px] w-[72px] items-center justify-center rounded-full border border-line bg-accent-soft font-serif text-2xl text-accent"
              >
                {(form.fullName.trim()[0] ?? "?").toUpperCase()}
              </div>
            )}
            <div className="min-w-0 flex-1 basis-56 space-y-2.5">
              <input
                ref={fileInputRef}
                id="avatarFile"
                type="file"
                accept="image/jpeg,image/png,image/webp"
                aria-label="Choose a profile picture to upload"
                onChange={(e) => void onPickAvatar(e.target.files?.[0] ?? null)}
                aria-describedby="avatarFile-hint"
                className="block w-full min-w-0 text-sm text-muted file:mr-3 file:rounded file:border file:border-line file:bg-surface file:px-3 file:py-1.5 file:text-sm file:font-medium file:text-ink"
              />
              <div className="flex flex-wrap gap-2.5">
                <button
                  type="button"
                  onClick={() => void uploadAvatar()}
                  disabled={!avatarFile || avatarBusy || avatarPreparing}
                  className="btn-ghost px-3.5 py-2 disabled:opacity-50"
                >
                  <ImageUp size={15} aria-hidden />
                  {avatarPreparing ? "Preparing image…" : avatarBusy ? "Uploading…" : "Upload picture"}
                </button>
                {form.avatarUrl && (
                  <button
                    type="button"
                    onClick={() => { if (window.confirm("Remove your profile picture?")) void deleteAvatar(); }}
                    disabled={avatarBusy}
                    className="btn-ghost px-3.5 py-2 text-danger hover:border-danger/50 disabled:opacity-50"
                  >
                    <Trash2 size={15} aria-hidden /> Remove picture
                  </button>
                )}
              </div>
              {avatarError && (
                <p role="alert" className="break-words text-xs font-medium leading-relaxed text-danger">
                  {avatarError}
                </p>
              )}
              {avatarInfo && !avatarError && (
                <p role="status" className="break-words text-xs leading-relaxed text-success">
                  {avatarInfo}
                </p>
              )}
              <p id="avatarFile-hint" className="text-xs leading-relaxed text-faint">
                JPG, PNG or WebP, up to 10 MB. It is resized to at most
                512px and compressed in your browser before upload, or
                paste an Avatar URL below instead. The picture shows in
                the dashboard and, after publishing, on your public page.
              </p>
            </div>
          </div>
        </div>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Avatar URL" htmlFor="avatarUrl" hint="Used when no picture is uploaded.">
            <input
              id="avatarUrl"
              type="text"
              inputMode="url"
              value={form.avatarUrl.startsWith("data:") ? "" : form.avatarUrl}
              onChange={set("avatarUrl")}
              className="input"
              placeholder={form.avatarUrl.startsWith("data:") ? "Uploaded picture in use" : "https://…"}
            />
          </Field>
          <Field label="Resume URL" htmlFor="resumeUrl">
            <input id="resumeUrl" type="url" value={form.resumeUrl} onChange={set("resumeUrl")} className="input" placeholder="https://…" />
          </Field>
        </div>
        <Field
          label="Public contact email"
          htmlFor="email"
          hint="Shown on your public page only if you turn on the toggle below. Visitors can always reach you through the contact form instead."
        >
          <input id="email" type="email" value={form.email} onChange={set("email")} className="input" placeholder="you@example.com" autoComplete="email" />
        </Field>
        <label htmlFor="emailPublic" className="flex cursor-pointer items-center gap-2.5 text-sm font-medium">
          <input
            id="emailPublic"
            type="checkbox"
            checked={form.emailPublic}
            onChange={set("emailPublic")}
            className="h-4 w-4 accent-[rgb(var(--accent))]"
          />
          Show this email on my public page
        </label>
        <label htmlFor="availableForHire" className="flex cursor-pointer items-center gap-2.5 text-sm font-medium">
          <input
            id="availableForHire"
            type="checkbox"
            checked={form.availableForHire}
            onChange={set("availableForHire")}
            className="h-4 w-4 accent-[rgb(var(--accent))]"
          />
          Available for hire
        </label>
        <button type="submit" className="btn-primary" disabled={saving}>
          {saving ? "Saving…" : "Save profile"}
        </button>
      </form>
    </section>
  );
}

export default function ShowcasePage() {
  return (
    <div className="space-y-14">
      <PageHeading
        eyebrow="Admin Panel"
        title="Profile & Bio"
        description="Profile, projects, and social links. Everything here feeds your public page at your username — preview the draft, then publish when it is ready."
      />
      <PublishControls />
      <ProfileForm />
      <div id="projects" className="scroll-mt-24" />
      <CrudSection
        segment="projects"
        title="Projects"
        description="The proof itself. Lead with outcomes; link the demo and the code."
        addLabel="Add project"
        emptyText="No projects yet. Add the first piece of work you want to be known for."
        titleKeys={["title"]}
        subtitleKeys={["category", "status", "shortSummary"]}
        fields={[
          { key: "title", label: "Title", required: true, placeholder: "Shilp — multi-user portfolio platform" },
          { key: "category", label: "Category", half: true, placeholder: "Web platform" },
          { key: "shortSummary", label: "Short summary", placeholder: "One sentence on what it is and why it matters." },
          { key: "fullDescription", label: "Full description", type: "textarea", placeholder: "The story: problem, approach, stack, outcome." },
          { key: "featuredImageUrl", label: "Featured image URL", type: "url", half: true, placeholder: "https://…" },
          { key: "liveDemoUrl", label: "Live demo URL", type: "url", half: true, placeholder: "https://…" },
          { key: "githubRepoUrl", label: "GitHub repository URL", type: "url", half: true, placeholder: "https://github.com/…" },
          { key: "displayOrder", label: "Display order", type: "number", half: true, placeholder: "1", hint: "Lower numbers appear first." },
          { key: "featured", label: "Featured project", type: "checkbox", half: true },
        ]}
      />
      <div id="project-editor" className="scroll-mt-24" />
      <ProjectSubresources />
      <CrudSection
        segment="social-links"
        title="Social links"
        description="Where else your work lives — GitHub, LinkedIn, your blog, and beyond."
        addLabel="Add social link"
        emptyText="No social links yet. Add GitHub or LinkedIn so visitors can follow your work."
        titleKeys={["platform", "handle"]}
        subtitleKeys={["platform", "url"]}
        fields={[
          { key: "platform", label: "Platform", required: true, half: true, placeholder: "GitHub" },
          { key: "handle", label: "Handle", half: true, placeholder: "@you" },
          { key: "url", label: "URL", type: "url", required: true, placeholder: "https://…" },
          { key: "displayOrder", label: "Display order", type: "number", half: true, placeholder: "1" },
        ]}
      />
    </div>
  );
}
