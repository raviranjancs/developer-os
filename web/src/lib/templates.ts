import type { TemplateDto, ThemeOptions } from "@/lib/api";

/**
 * Phase 5 template catalogue helpers.
 *
 * FALLBACK_TEMPLATES mirrors the backend seed exactly (keys, names,
 * categories, pricing). It is used only when the templates API is
 * unreachable — e.g. `next build` or local dev without a backend — so
 * the landing page and gallery degrade to an honest, accurate list
 * instead of a blank page. Entitlement/selection are never faked:
 * fallback entries are neither entitled nor selected.
 */
export const FALLBACK_TEMPLATES: TemplateDto[] = [
  {
    key: "showcase-default",
    name: "Showcase Default",
    category: "Signature",
    description:
      "The original Shilp Showcase design: a bold, sectioned portfolio with featured projects, experience, skills and contact.",
    previewImageUrl: null,
    pricingType: "FREE",
    priceAmount: null,
    currency: "INR",
    status: "PUBLISHED",
    version: 1,
    compatibility: "Showcase sections v1",
    sortOrder: 1,
    entitled: false,
    selected: false,
  },
  {
    key: "minimal-developer",
    name: "Minimal Developer",
    category: "Minimal",
    description:
      "A clean, text-first layout that puts your work and words front and centre with minimal decoration.",
    previewImageUrl: null,
    pricingType: "FREE",
    priceAmount: null,
    currency: "INR",
    status: "PUBLISHED",
    version: 1,
    compatibility: "Showcase sections v1",
    sortOrder: 2,
    entitled: false,
    selected: false,
  },
  {
    key: "modern-professional",
    name: "Modern Professional",
    category: "Professional",
    description:
      "A polished corporate layout with clear hierarchy, suited to job applications and client work.",
    previewImageUrl: null,
    pricingType: "FREE",
    priceAmount: null,
    currency: "INR",
    status: "PUBLISHED",
    version: 1,
    compatibility: "Showcase sections v1",
    sortOrder: 3,
    entitled: false,
    selected: false,
  },
  {
    key: "editorial",
    name: "Editorial",
    category: "Editorial",
    description:
      "A magazine-inspired layout with large typography and generous whitespace. One-time purchase template.",
    previewImageUrl: null,
    pricingType: "ONE_TIME",
    priceAmount: 499,
    currency: "INR",
    status: "PUBLISHED",
    version: 1,
    compatibility: "Showcase sections v1",
    sortOrder: 4,
    entitled: false,
    selected: false,
  },
  {
    key: "technical-engineer",
    name: "Technical Engineer",
    category: "Technical",
    description:
      "A dense, detail-forward layout for engineers: projects, stack and achievements at a glance. Subscription template.",
    previewImageUrl: null,
    pricingType: "SUBSCRIPTION",
    priceAmount: 199,
    currency: "INR",
    status: "PUBLISHED",
    version: 1,
    compatibility: "Showcase sections v1",
    sortOrder: 5,
    entitled: false,
    selected: false,
  },
  {
    key: "oneaios-developer",
    name: "OneAIOS Developer",
    category: "Developer",
    description:
      "Dark developer panels with numbered mono sections and a terminal motif, inspired by the original OneAIOS portfolio.",
    previewImageUrl: null,
    pricingType: "FREE",
    priceAmount: null,
    currency: "INR",
    status: "PUBLISHED",
    version: 1,
    compatibility: "Showcase sections v1",
    sortOrder: 6,
    entitled: false,
    selected: false,
  },
];

export function isPremium(template: TemplateDto): boolean {
  return template.pricingType !== "FREE";
}

/** Honest pricing label: "Free", "₹499 one-time", "₹199/mo subscription". */
export function pricingLabel(template: TemplateDto): string {
  if (template.pricingType === "FREE") return "Free";
  const amount = template.priceAmount;
  const symbol = template.currency === "INR" ? "₹" : `${template.currency} `;
  const price = amount != null ? `${symbol}${amount}` : symbol.trim();
  return template.pricingType === "ONE_TIME"
    ? `${price} one-time`
    : `${price}/mo subscription`;
}

/* ------------------------------------------------------------------ theme */

export const ACCENTS = [
  { key: "ink", label: "Ink", swatch: "#292019" },
  { key: "teal", label: "Teal", swatch: "#0f766e" },
  { key: "amber", label: "Amber", swatch: "#b45309" },
  { key: "crimson", label: "Crimson", swatch: "#be123c" },
  { key: "forest", label: "Forest", swatch: "#156534" },
  { key: "slate", label: "Slate", swatch: "#334155" },
] as const;

export type AccentKey = (typeof ACCENTS)[number]["key"];

export const MODES = [
  { key: "auto", label: "Auto" },
  { key: "light", label: "Light" },
  { key: "dark", label: "Dark" },
] as const;

export type ModeKey = (typeof MODES)[number]["key"];

/**
 * Resolve an accent from themeOptions to a known key.
 * Absent accent keeps the site default (undefined); a present but
 * unknown accent falls back to ink, per the Phase 5 contract.
 */
export function normalizeAccent(accent: string | null | undefined): AccentKey | undefined {
  if (!accent) return undefined;
  const match = ACCENTS.find((a) => a.key === accent.toLowerCase());
  return match ? match.key : "ink";
}

export function normalizeMode(mode: string | null | undefined): ModeKey {
  const match = MODES.find((m) => m.key === mode?.toLowerCase());
  return match ? match.key : "auto";
}

/** Accent/mode for pickers, defaulting to ink/auto when unset. */
export function pickerTheme(theme: ThemeOptions | null | undefined): {
  accent: AccentKey;
  mode: ModeKey;
} {
  return {
    accent: normalizeAccent(theme?.accent) ?? "ink",
    mode: normalizeMode(theme?.mode),
  };
}
