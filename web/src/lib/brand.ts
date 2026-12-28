/**
 * Central brand configuration (VEYRA Phase 1).
 * The platform name is provisional: change it in ONE place via
 * NEXT_PUBLIC_BRAND_NAME / NEXT_PUBLIC_BRAND_TAGLINE at build time
 * (e.g. NEXT_PUBLIC_BRAND_NAME=Shilp restores the previous brand).
 * Never hard-code the brand name in components — import `brand`.
 */
export const brand = {
  name: process.env.NEXT_PUBLIC_BRAND_NAME?.trim() || "VEYRA",
  tagline:
    process.env.NEXT_PUBLIC_BRAND_TAGLINE?.trim() ||
    "Your Work. Your Identity. Your Network.",
  /** Previous working name, kept for migration notes / redirects only. */
  legacyName: "Shilp",
} as const;
