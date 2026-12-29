"use client";
import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { ArrowDown, ArrowUp, Eye, EyeOff, Pencil, Plus, Trash2, X } from "lucide-react";
import {
  businessApi, organizationsApi, type Business, type BusinessAnalytics,
  type BusinessEnquiry, type BusinessInput, type BusinessSummary,
  type Organization,
} from "@/lib/api";
import { DEFAULT_BUSINESS_SECTIONS } from "@/lib/business";
import { Alert, Field, PageHeading, Spinner } from "@/components/ui";

const SECTION_LABELS: Record<string, string> = {
  about: "About", services: "Services", products: "Products", gallery: "Gallery",
  testimonials: "Testimonials", hours: "Business hours", map: "Map & address", enquiry: "Enquiry form",
};
const empty: BusinessInput = { slug: "", name: "", tagline: null, about: null, email: null,
  phone: null, whatsapp: null, address: null, mapEmbedUrl: null, hours: [],
  sections: DEFAULT_BUSINESS_SECTIONS };

function ListEditor<T extends { id: string }>({ title, items, fields, onAdd, onUpdate, onRemove, onMove, readOnly }: {
  title: string; items: T[]; readOnly?: boolean;
  fields: { key: string; label: string; type?: string }[];
  onAdd: (v: Record<string, unknown>) => Promise<void>;
  onUpdate: (id: string, v: Record<string, unknown>) => Promise<void>;
  onRemove: (id: string) => Promise<void>;
  onMove: (id: string, dir: -1 | 1) => Promise<void>;
}) {
  const [draft, setDraft] = useState<Record<string, string>>({});
  const [editingId, setEditingId] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const labelOf = (item: T) => String((item as Record<string, unknown>)[fields[0].key] ?? title);
  const startEdit = (item: T) => {
    setEditingId(item.id);
    setDraft(Object.fromEntries(fields.map((f) => {
      const v = (item as Record<string, unknown>)[f.key];
      return [f.key, v == null ? "" : String(v)];
    })));
  };
  const cancelEdit = () => { setEditingId(null); setDraft({}); };
  return (
    <section className="rounded-2xl border border-line bg-surface p-5">
      <h2 className="text-lg font-semibold">{title}</h2>
      <ul className="mt-3 space-y-2">
        {items.map((item, i) => (
          <li key={item.id} className="flex items-center gap-2 rounded-xl border border-line px-3 py-2 text-sm">
            <span className="min-w-0 flex-1 truncate">
              {String((item as Record<string, unknown>)[fields[0].key] ?? "")}
              {(item as Record<string, unknown>).price != null &&
                ` — ${(item as Record<string, unknown>).currency ?? "INR"} ${(item as Record<string, unknown>).price}`}
            </span>
            <button type="button" aria-label="Move up" disabled={readOnly || i === 0} className="btn-ghost px-2 py-1 disabled:opacity-40"
              onClick={() => void onMove(item.id, -1)}><ArrowUp size={15} /></button>
            <button type="button" aria-label="Move down" disabled={readOnly || i === items.length - 1} className="btn-ghost px-2 py-1 disabled:opacity-40"
              onClick={() => void onMove(item.id, 1)}><ArrowDown size={15} /></button>
            <button type="button" disabled={readOnly} aria-label={`Edit ${labelOf(item)}`} className="btn-ghost px-2 py-1 disabled:opacity-40"
              onClick={() => startEdit(item)}><Pencil size={15} /></button>
            <button type="button" disabled={readOnly} aria-label={`Delete ${labelOf(item)}`} className="btn-ghost px-2 py-1 disabled:opacity-40"
              onClick={() => { if (window.confirm(`Delete "${labelOf(item)}"? This cannot be undone.`)) void onRemove(item.id); }}><Trash2 size={15} /></button>
          </li>))}
        {items.length === 0 && <li className="text-sm text-muted">Nothing added yet — this section stays hidden on the public page.</li>}
      </ul>
      {!readOnly && <><div className="mt-4 grid gap-3 sm:grid-cols-2">
        {fields.map((f) => (
          <Field key={f.key} label={f.label} htmlFor={`${title}-${f.key}`}>
            <input id={`${title}-${f.key}`} className="input w-full" type={f.type ?? "text"}
              value={draft[f.key] ?? ""} onChange={(e) => setDraft({ ...draft, [f.key]: e.target.value })} />
          </Field>))}
      </div>
      <div className="mt-3 flex flex-wrap gap-2">
        <button type="button" disabled={busy} className="btn-primary inline-flex items-center gap-1.5 px-4 py-2 text-sm disabled:opacity-50"
          onClick={async () => { setBusy(true);
            const v: Record<string, unknown> = { ...draft };
            if (v.price) v.price = Number(v.price);
            if (v.rating) v.rating = Number(v.rating);
            try {
              if (editingId) { await onUpdate(editingId, v); cancelEdit(); }
              else { await onAdd(v); setDraft({}); }
            } finally { setBusy(false); } }}>
          {editingId ? <><Pencil size={15} /> Save changes</> : <><Plus size={15} /> Add</>}
        </button>
        {editingId && (
          <button type="button" disabled={busy} className="btn-ghost inline-flex items-center gap-1.5 px-4 py-2 text-sm"
            onClick={cancelEdit}><X size={15} /> Cancel edit</button>)}
      </div>
      {editingId && <p className="mt-2 text-xs text-muted">Editing — save, then re-publish to update the live page.</p>}</>}
    </section>
  );
}

export default function BusinessPage() {
  const [biz, setBiz] = useState<Business | null>(null);
  const [form, setForm] = useState<BusinessInput>(empty);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [accessible, setAccessible] = useState<BusinessSummary[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [orgs, setOrgs] = useState<Organization[]>([]);
  const [linkOrgId, setLinkOrgId] = useState("");
  const [enquiries, setEnquiries] = useState<BusinessEnquiry[] | null>(null);
  const [analytics, setAnalytics] = useState<BusinessAnalytics | null>(null);

  const load = useCallback(async (keepId?: string | null) => {
    const list = await businessApi.list().catch(() => [] as BusinessSummary[]);
    setAccessible(list);
    const wanted = keepId ?? selectedId;
    const pick = list.find((x) => x.id === wanted)
      ?? list.find((x) => x.accessRole === "OWNER") ?? list[0] ?? null;
    setSelectedId(pick?.id ?? null);
    const b = pick ? await businessApi.getById(pick.id) : await businessApi.get();
    organizationsApi.list().then(setOrgs).catch(() => setOrgs([]));
    if (b?.id) {
      businessApi.enquiries(b.id).then(setEnquiries).catch(() => setEnquiries(null));
      businessApi.analytics(b.id).then(setAnalytics).catch(() => setAnalytics(null));
    } else { setEnquiries(null); setAnalytics(null); }
    setBiz(b);
    // Empty state (no business yet): keep the blank create form.
    setForm(b ? { slug: b.slug ?? "", name: b.name ?? "", tagline: b.tagline, about: b.about,
      email: b.email, phone: b.phone, whatsapp: b.whatsapp, address: b.address,
      mapEmbedUrl: b.mapEmbedUrl, hours: Array.isArray(b.hours) ? b.hours : [],
      sections: Array.isArray(b.sections) && b.sections.length ? b.sections : DEFAULT_BUSINESS_SECTIONS }
      : empty);
  }, [selectedId]);
  useEffect(() => { load().catch((e) => setError(e instanceof Error ? e.message : "Load failed"))
    .finally(() => setLoading(false)); }, [load]);

  async function run(fn: () => Promise<unknown>, msg?: string) {
    setBusy(true); setError(null); setNotice(null);
    try { await fn(); await load(selectedId); if (msg) setNotice(msg); }
    catch (e) { setError(e instanceof Error ? e.message : "Something went wrong"); }
    finally { setBusy(false); }
  }
  const move = (kind: "services" | "products" | "gallery" | "testimonials") =>
    async (id: string, dir: -1 | 1) => {
      if (!biz) return;
      const ids = (biz[kind] ?? []).map((x) => x.id);
      const i = ids.indexOf(id), j = i + dir;
      if (j < 0 || j >= ids.length) return;
      [ids[i], ids[j]] = [ids[j], ids[i]];
      await run(() => businessApi.reorderById(biz.id, kind, ids));
    };
  const set = (k: keyof BusinessInput, v: string) =>
    setForm({ ...form, [k]: v === "" ? null : v });

  const readOnly = Boolean(biz && biz.canEdit === false);
  const canPublish = !biz || biz.canPublish !== false;
  const isOwner = !biz || biz.accessRole === "OWNER" || !biz.accessRole;
  const children = biz ? businessApi.children(biz.id) : null;
  const linkableOrgs = orgs.filter(
    (o) => o.myRole === "OWNER" || o.myRole === "ADMIN");
  const pipeline = ["NEW", "CONTACTED", "CLOSED", "REJECTED"] as const;

  if (loading) return <Spinner label="Loading business portfolio…" />;
  return (
    <main className="mx-auto w-full max-w-5xl space-y-6 px-4 py-6 sm:px-6">
      <PageHeading eyebrow="Business" title={biz ? "Business Portfolio" : "Create Business Portfolio"}
        description="A separate public page for your business at /b/business-name. Enquiries land in your dashboard inbox."
        action={biz?.published ? (
          <Link href={`/b/${biz.slug}`} target="_blank" className="btn-primary px-4 py-2 text-sm">
            View live /b/{biz.slug}</Link>) : undefined} />
      {!biz && !error && (
        <div role="status" className="rounded-xl border border-line bg-surface px-4 py-3 text-sm text-muted">
          No business portfolio yet — fill in your business name below and create one.
          It starts as a draft; publish when ready.</div>)}
      {error && <Alert kind="error">{error}</Alert>}
      {notice && <Alert kind="success">{notice}</Alert>}
      {accessible.length > 1 && (
        <section className="rounded-2xl border border-line bg-surface p-5">
          <Field label="Business workspace" htmlFor="b-workspace"
            hint="Your own business plus businesses linked to your organizations.">
            <select id="b-workspace" className="input w-full" value={selectedId ?? ""}
              onChange={(e) => { setSelectedId(e.target.value);
                void load(e.target.value).catch((err) =>
                  setError(err instanceof Error ? err.message : "Load failed")); }}>
              {accessible.map((x) => (
                <option key={x.id} value={x.id}>
                  {x.name} — {x.accessRole}
                  {x.organizationName ? ` · ${x.organizationName}` : ""}
                </option>))}
            </select>
          </Field>
        </section>)}
      {biz && !isOwner && (
        <div role="status" className="rounded-xl border border-line bg-surface px-4 py-3 text-sm text-muted">
          Team access via {biz.organizationName ?? "your organization"} — your role is{" "}
          <strong>{biz.accessRole}</strong>.{" "}
          {readOnly ? "You can view this business and its analytics; editing needs EDITOR or above."
            : canPublish ? "You can edit and publish."
            : "You can edit content and enquiries; publishing needs ADMIN or above."}
        </div>)}

      <section className="rounded-2xl border border-line bg-surface p-5">
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Business name *" htmlFor="b-name">
            <input id="b-name" className="input w-full" value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })} /></Field>
          <Field label="Public URL slug" htmlFor="b-slug" hint="Leave blank to generate from the name.">
            <input id="b-slug" className="input w-full" value={form.slug} placeholder="my-business"
              onChange={(e) => setForm({ ...form, slug: e.target.value })} /></Field>
          <Field label="Tagline" htmlFor="b-tag">
            <input id="b-tag" className="input w-full" value={form.tagline ?? ""} onChange={(e) => set("tagline", e.target.value)} /></Field>
          <Field label="Email" htmlFor="b-email">
            <input id="b-email" className="input w-full" type="email" value={form.email ?? ""} onChange={(e) => set("email", e.target.value)} /></Field>
          <Field label="Phone" htmlFor="b-phone">
            <input id="b-phone" className="input w-full" value={form.phone ?? ""} onChange={(e) => set("phone", e.target.value)} /></Field>
          <Field label="WhatsApp number (with country code)" htmlFor="b-wa">
            <input id="b-wa" className="input w-full" value={form.whatsapp ?? ""} placeholder="919876543210"
              onChange={(e) => set("whatsapp", e.target.value)} /></Field>
          <Field label="Address" htmlFor="b-addr">
            <input id="b-addr" className="input w-full" value={form.address ?? ""} onChange={(e) => set("address", e.target.value)} /></Field>
          <Field label="Google Maps embed URL" htmlFor="b-map" hint="Google Maps → Share → Embed a map → copy the src URL.">
            <input id="b-map" className="input w-full" value={form.mapEmbedUrl ?? ""} onChange={(e) => set("mapEmbedUrl", e.target.value)} /></Field>
        </div>
        <div className="mt-4">
          <Field label="About" htmlFor="b-about">
            <textarea id="b-about" className="input w-full" rows={4} value={form.about ?? ""}
              onChange={(e) => set("about", e.target.value)} /></Field>
        </div>
        <div className="mt-4">
          <p className="label">Business hours (one per line: Day: time)</p>
          <textarea className="input w-full" rows={4} aria-label="Business hours"
            value={(form.hours ?? []).map((h) => `${h.day}: ${h.time}`).join("\n")}
            placeholder={"Mon–Sat: 10 AM – 8 PM\nSunday: Closed"}
            onChange={(e) => setForm({ ...form, hours: e.target.value.split("\n")
              .map((l) => { const [day, ...rest] = l.split(":"); return { day: day.trim(), time: rest.join(":").trim() }; })
              .filter((h) => h.day && h.time) })} />
        </div>
        <div className="mt-5">
          <p className="label">Sections — show/hide and reorder</p>
          <ul className="space-y-2">
            {(form.sections ?? DEFAULT_BUSINESS_SECTIONS).map((s, i) => (
              <li key={s.key} className="flex items-center gap-2 rounded-xl border border-line px-3 py-2 text-sm">
                <span className="flex-1">{SECTION_LABELS[s.key] ?? s.key}</span>
                <button type="button" className="btn-ghost px-2 py-1" aria-label={s.visible ? "Hide section" : "Show section"}
                  onClick={() => setForm({ ...form, sections: form.sections.map((x) =>
                    x.key === s.key ? { ...x, visible: !x.visible } : x) })}>
                  {s.visible ? <Eye size={15} /> : <EyeOff size={15} />}</button>
                <button type="button" className="btn-ghost px-2 py-1 disabled:opacity-40" aria-label="Move section up" disabled={i === 0}
                  onClick={() => { const a = [...form.sections]; [a[i - 1], a[i]] = [a[i], a[i - 1]]; setForm({ ...form, sections: a }); }}>
                  <ArrowUp size={15} /></button>
                <button type="button" className="btn-ghost px-2 py-1 disabled:opacity-40" aria-label="Move section down"
                  disabled={i === form.sections.length - 1}
                  onClick={() => { const a = [...form.sections]; [a[i + 1], a[i]] = [a[i], a[i + 1]]; setForm({ ...form, sections: a }); }}>
                  <ArrowDown size={15} /></button>
              </li>))}
          </ul>
        </div>
        <div className="mt-5 flex flex-wrap gap-3">
          {!readOnly && (
          <button type="button" disabled={busy} className="btn-primary px-5 py-2.5 text-sm disabled:opacity-50"
            onClick={() => void run(() => biz ? businessApi.updateById(biz.id, form) : businessApi.create(form),
              biz ? "Saved. Re-publish to update the live page." : "Business portfolio created as draft.")}>
            {biz ? "Save changes" : "Create Business Portfolio"}</button>)}
          {biz && canPublish && (biz.published ? (
            <button type="button" disabled={busy} className="btn-ghost px-5 py-2.5 text-sm"
              onClick={() => void run(() => businessApi.unpublishById(biz.id), "Unpublished.")}>Unpublish</button>
          ) : (
            <button type="button" disabled={busy} className="btn-ghost px-5 py-2.5 text-sm"
              onClick={() => void run(async () => { await businessApi.updateById(biz.id, form); await businessApi.publishById(biz.id); },
                "Published. Your business page is live.")}>Publish</button>))}
          {biz?.published && canPublish && (
            <button type="button" disabled={busy} className="btn-ghost px-5 py-2.5 text-sm"
              onClick={() => void run(async () => { await businessApi.updateById(biz.id, form); await businessApi.publishById(biz.id); },
                "Re-published with latest changes.")}>Save &amp; re-publish</button>)}
          {biz && <Link href={`/b/${biz.slug}`} target="_blank" className="btn-ghost px-5 py-2.5 text-sm">
            Live preview</Link>}
          {biz && isOwner && (
            <button type="button" disabled={busy} className="btn-ghost px-5 py-2.5 text-sm text-red-600"
              onClick={() => { if (window.confirm(`Delete business portfolio "${biz.name}" and all its services, products, gallery and testimonials? This cannot be undone.`))
                void run(() => businessApi.remove(), "Business portfolio deleted."); }}>
              Delete business</button>)}
        </div>
        {biz && <p className="mt-3 text-xs text-muted">
          {biz.published ? `Live at /b/${biz.slug}` : "Draft — not public yet. Publish to go live."}</p>}
      </section>

      {biz && canPublish && (
        <section className="rounded-2xl border border-line bg-surface p-5">
          <h2 className="text-lg font-semibold">Organization</h2>
          {biz.organizationId ? (
            <div className="mt-2 flex flex-wrap items-center gap-3 text-sm">
              <p className="text-muted">
                Linked to <strong className="text-ink">{biz.organizationName}</strong>
                {biz.organizationSlug ? <> (/org/{biz.organizationSlug})</> : null}.
                Organization EDITORs can edit, ADMINs can publish; MEMBERs and
                VIEWERs are read-only. Personal and organization data stay separate.
              </p>
              <button type="button" disabled={busy} className="btn-ghost px-4 py-2 text-sm"
                onClick={() => { if (window.confirm("Unlink this business from the organization? Team access will stop."))
                  void run(() => businessApi.unlinkOrganization(biz.id), "Organization unlinked."); }}>
                Unlink</button>
            </div>
          ) : (
            <div className="mt-2 space-y-3">
              <p className="text-sm text-muted">
                Link an organization you own or administer so your team can help
                edit this business. One business per organization.
              </p>
              {linkableOrgs.length ? (
                <div className="flex flex-wrap items-end gap-3">
                  <Field label="Organization" htmlFor="b-org">
                    <select id="b-org" className="input" value={linkOrgId}
                      onChange={(e) => setLinkOrgId(e.target.value)}>
                      <option value="">Choose organization…</option>
                      {linkableOrgs.map((o) => (
                        <option key={o.id} value={o.id}>{o.name} ({o.myRole})</option>))}
                    </select>
                  </Field>
                  <button type="button" disabled={busy || !linkOrgId}
                    className="btn-primary px-4 py-2 text-sm disabled:opacity-50"
                    onClick={() => void run(
                      () => businessApi.linkOrganization(biz.id, linkOrgId),
                      "Organization linked. Your team now has role-based access.")}>
                    Link organization</button>
                </div>
              ) : (
                <p className="text-sm text-muted">
                  No organization where you are OWNER or ADMIN yet — create one
                  under Organizations first.</p>)}
            </div>)}
        </section>)}

      {biz && analytics && (
        <section className="rounded-2xl border border-line bg-surface p-5">
          <h2 className="text-lg font-semibold">Business analytics</h2>
          <p className="mt-1 text-sm text-muted">
            Last {analytics.days} days, from real page-view beacons and enquiries.
          </p>
          <div className="mt-4 grid gap-3 sm:grid-cols-4">
            {[
              ["Page views", String(analytics.totalViews)],
              ["Enquiries", String(analytics.enquiriesInWindow)],
              ["Enquiry rate", analytics.conversionRate == null
                ? "—" : `${Math.round(analytics.conversionRate * 100)}%`],
              ["Services / products", `${analytics.services} / ${analytics.products}`],
            ].map(([label, value]) => (
              <div key={label} className="rounded-xl border border-line px-4 py-3">
                <p className="text-2xl font-bold">{value}</p>
                <p className="text-xs uppercase tracking-wide text-muted">{label}</p>
              </div>))}
          </div>
          {analytics.totalViews === 0 && (
            <p className="mt-3 text-sm text-muted">
              No page views recorded yet — publish the page and share /b/{biz.slug}.</p>)}
          <div className="mt-4 flex h-20 items-end gap-1" aria-hidden>
            {analytics.series.map((d) => {
              const max = Math.max(1, ...analytics.series.map((x) => x.views));
              return <div key={d.date} title={`${d.date}: ${d.views}`}
                className="min-w-1 flex-1 rounded-t bg-[#007A74]"
                style={{ height: `${Math.max(4, (d.views / max) * 100)}%` }} />;
            })}
          </div>
          {analytics.topReferrers.length > 0 && (
            <p className="mt-3 text-sm text-muted">
              Top referrers: {analytics.topReferrers
                .map((r) => `${r.referrer} (${r.views})`).join(", ")}
            </p>)}
        </section>)}

      {biz && enquiries && (
        <section className="rounded-2xl border border-line bg-surface p-5">
          <h2 className="text-lg font-semibold">Enquiry pipeline</h2>
          <p className="mt-1 text-sm text-muted">
            New → Contacted → Closed. Visible to the owner and organization
            EDITORs and above.
          </p>
          <div className="mt-3 flex flex-wrap gap-2 text-sm">
            {pipeline.map((st) => (
              <span key={st} className="rounded-full border border-line px-3 py-1">
                {st.charAt(0) + st.slice(1).toLowerCase()}:{" "}
                {enquiries.filter((e) => e.status === st).length}
              </span>))}
          </div>
          {enquiries.length === 0 ? (
            <p className="mt-4 text-sm text-muted">
              No enquiries yet — they will appear here from your public page.</p>
          ) : (
            <ul className="mt-4 space-y-3">
              {enquiries.map((e) => (
                <li key={e.id} className="rounded-xl border border-line px-4 py-3">
                  <div className="flex flex-wrap items-start justify-between gap-3">
                    <div className="min-w-0">
                      <p className="font-semibold">{e.name}{" "}
                        <a className="text-sm font-normal text-muted" href={`mailto:${e.email}`}>{e.email}</a>
                      </p>
                      {e.subject && <p className="text-sm font-medium">{e.subject}</p>}
                      <p className="mt-1 whitespace-pre-line text-sm text-muted">{e.message}</p>
                      <p className="mt-1 text-xs text-faint">
                        {new Date(e.createdAt).toLocaleString()}</p>
                    </div>
                    <label className="text-sm">
                      <span className="label">Status</span>
                      <select className="input" value={e.status}
                        aria-label={`Status for enquiry from ${e.name}`}
                        onChange={(ev) => void run(
                          () => businessApi.updateEnquiryStatus(biz.id, e.id, ev.target.value),
                          "Enquiry status updated.")}>
                        {!pipeline.includes(e.status as typeof pipeline[number]) && (
                          <option value={e.status}>{e.status}</option>)}
                        {pipeline.map((st) => (
                          <option key={st} value={st}>
                            {st.charAt(0) + st.slice(1).toLowerCase()}</option>))}
                      </select>
                    </label>
                  </div>
                </li>))}
            </ul>)}
        </section>)}

      {biz && children && (<>
        <ListEditor title="Services" items={biz.services ?? []}
          fields={[{ key: "title", label: "Service title *" }, { key: "priceText", label: "Price text (e.g. From ₹999)" },
            { key: "description", label: "Description" }]}
          onAdd={(v) => run(() => children.services.add(v))} onUpdate={(id, v) => run(() => children.services.update(id, v), "Saved. Re-publish to update the live page.")} onRemove={(id) => run(() => children.services.remove(id))}
          onMove={move("services")} readOnly={readOnly} />
        <ListEditor title="Products" items={biz.products ?? []}
          fields={[{ key: "name", label: "Product name *" }, { key: "price", label: "Price", type: "number" },
            { key: "currency", label: "Currency (INR)" }, { key: "imageUrl", label: "Image URL" },
            { key: "description", label: "Description" }]}
          onAdd={(v) => run(() => children.products.add(v))} onUpdate={(id, v) => run(() => children.products.update(id, v), "Saved. Re-publish to update the live page.")} onRemove={(id) => run(() => children.products.remove(id))}
          onMove={move("products")} readOnly={readOnly} />
        <ListEditor title="Gallery" items={biz.gallery ?? []}
          fields={[{ key: "imageUrl", label: "Image URL *" }, { key: "caption", label: "Caption" }]}
          onAdd={(v) => run(() => children.gallery.add(v))} onUpdate={(id, v) => run(() => children.gallery.update(id, v), "Saved. Re-publish to update the live page.")} onRemove={(id) => run(() => children.gallery.remove(id))}
          onMove={move("gallery")} readOnly={readOnly} />
        <ListEditor title="Testimonials" items={biz.testimonials ?? []}
          fields={[{ key: "author", label: "Author *" }, { key: "role", label: "Role / company" },
            { key: "quote", label: "Quote *" }, { key: "rating", label: "Rating 1–5", type: "number" }]}
          onAdd={(v) => run(() => children.testimonials.add(v))} onUpdate={(id, v) => run(() => children.testimonials.update(id, v), "Saved. Re-publish to update the live page.")} onRemove={(id) => run(() => children.testimonials.remove(id))}
          onMove={move("testimonials")} readOnly={readOnly} />
      </>)}
    </main>
  );
}
