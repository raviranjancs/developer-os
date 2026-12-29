import type { Business, BusinessSection } from "./api";

export const DEFAULT_BUSINESS_SECTIONS: BusinessSection[] = [
  "about", "services", "products", "gallery",
  "testimonials", "hours", "map", "enquiry",
].map((key) => ({ key, visible: true }));

const isRecord = (v: unknown): v is Record<string, unknown> =>
  typeof v === "object" && v !== null && !Array.isArray(v);
const str = (v: unknown): string | null => (typeof v === "string" && v ? v : null);
const arr = <T,>(v: unknown): T[] => (Array.isArray(v) ? (v as T[]) : []);

/**
 * Null-safe Business payload normalization.
 *
 * Root cause of the empty-state crash: the backend ApiResponse is
 * @JsonInclude(NON_NULL), so "no business yet" returns
 * { success: true, message: "…", timestamp: "…" } with NO data key.
 * The generic envelope unwrapper then handed that envelope object to
 * the editor as if it were a Business; `sections` was undefined and
 * `form.sections.map(...)` threw a client exception.
 *
 * Anything without a real id + slug + name is "no business" (null).
 * Child lists, hours and sections are always arrays afterwards, and
 * sections are merged with the defaults so old/partial payloads can
 * never crash the editor.
 */
export function normalizeBusiness(raw: unknown): Business | null {
  if (!isRecord(raw)) return null;
  const id = str(raw.id);
  const slug = str(raw.slug);
  const name = str(raw.name);
  if (!id || !slug || !name) return null;

  const rawSections = arr<Partial<BusinessSection>>(raw.sections)
    .filter((s) => isRecord(s) && typeof s.key === "string");
  const seen = new Set(rawSections.map((s) => s.key));
  const sections: BusinessSection[] = [
    ...rawSections.map((s) => ({ key: s.key as string, visible: s.visible !== false })),
    ...DEFAULT_BUSINESS_SECTIONS.filter((s) => !seen.has(s.key)),
  ];

  const hours = arr<{ day?: unknown; time?: unknown }>(raw.hours)
    .filter((h) => isRecord(h) && typeof h.day === "string" && typeof h.time === "string")
    .map((h) => ({ day: h.day as string, time: h.time as string }));

  return {
    id, slug, name,
    tagline: str(raw.tagline), about: str(raw.about),
    email: str(raw.email), phone: str(raw.phone), whatsapp: str(raw.whatsapp),
    address: str(raw.address), mapEmbedUrl: str(raw.mapEmbedUrl),
    hours, sections,
    published: raw.published === true,
    publishedAt: str(raw.publishedAt),
    services: arr(raw.services), products: arr(raw.products),
    gallery: arr(raw.gallery), testimonials: arr(raw.testimonials),
    organizationId: str(raw.organizationId),
    organizationName: str(raw.organizationName),
    organizationSlug: str(raw.organizationSlug),
    organization: isRecord(raw.organization) && str(raw.organization.name)
      ? { name: str(raw.organization.name) as string,
          slug: str(raw.organization.slug) ?? "" }
      : null,
    accessRole: str(raw.accessRole) ?? undefined,
    canEdit: raw.canEdit !== false,
    canPublish: raw.canPublish !== false,
  } as Business;
}
