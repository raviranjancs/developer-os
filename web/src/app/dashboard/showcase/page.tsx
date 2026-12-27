"use client";

import { useEffect, useState, type FormEvent } from "react";
import { compact, meApi, type Profile } from "@/lib/api";
import { Alert, Field, PageHeading, Spinner } from "@/components/ui";
import { CrudSection } from "@/components/crud";
import { PublishControls } from "@/components/publish-controls";

const emptyProfile = {
  fullName: "",
  headline: "",
  bio: "",
  avatarUrl: "",
  location: "",
  email: "",
  currentFocus: "",
  resumeUrl: "",
  availableForHire: false,
  emailPublic: false,
};

function ProfileForm() {
  const [form, setForm] = useState(emptyProfile);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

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
    (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) =>
      setForm((f) => ({
        ...f,
        [key]: e.target.type === "checkbox" ? (e.target as HTMLInputElement).checked : e.target.value,
      }));

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const { availableForHire, emailPublic, email, ...rest } = form;
      await meApi.putProfile({
        ...compact(Object.fromEntries(Object.entries(rest).map(([k, v]) => [k, v.trim()]))),
        // Email is sent even when blank so clearing the field clears it
        // server-side; it is only shown publicly when emailPublic is on.
        email: email.trim(),
        availableForHire,
        emailPublic,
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
        <Field label="Bio" htmlFor="bio">
          <textarea id="bio" rows={5} value={form.bio} onChange={set("bio")} className="input resize-y" placeholder="A short paragraph about your work, your craft, and what you care about." />
        </Field>
        <Field label="Current focus" htmlFor="currentFocus" hint="What you are building or learning right now.">
          <input id="currentFocus" value={form.currentFocus} onChange={set("currentFocus")} className="input" placeholder="Building Shilp, a multi-user portfolio platform" />
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Avatar URL" htmlFor="avatarUrl">
            <input id="avatarUrl" type="url" value={form.avatarUrl} onChange={set("avatarUrl")} className="input" placeholder="https://…" />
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
      <div id="projects" className="scroll-mt-24" />
      <ProfileForm />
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
          { key: "slug", label: "Slug", half: true, placeholder: "shilp", hint: "URL-friendly identifier for this project." },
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
