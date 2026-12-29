/**
 * Phase 8A — resume template/layout preferences (pure helpers).
 *
 * Backend contract: GET/PUT /api/v1/me/resume-preferences with
 * { template: "classic"|"modern"|"minimal", sectionOrder: string[],
 *   hiddenSections: string[] } over the six resume-sheet sections,
 * scoped to the active portfolio (X-Portfolio-Id). GET returns
 * defaults when nothing is saved yet.
 *
 * normalizeResumePreferences is defensive: unknown templates fall back
 * to classic, unknown/duplicate section keys are dropped, and sections
 * missing from the order are appended in default order — so a partial
 * or legacy payload can never break the sheet.
 */

export type ResumeTemplate = "classic" | "modern" | "minimal";

export type ResumeSectionKey =
  | "summary"
  | "skills"
  | "experience"
  | "projects"
  | "education"
  | "credentials";

export const RESUME_SECTION_KEYS: ResumeSectionKey[] = [
  "summary",
  "skills",
  "experience",
  "projects",
  "education",
  "credentials",
];

export const DEFAULT_RESUME_ORDER: ResumeSectionKey[] = [...RESUME_SECTION_KEYS];

export interface ResumePreferences {
  template: ResumeTemplate;
  sectionOrder: ResumeSectionKey[];
  hiddenSections: ResumeSectionKey[];
}

export const DEFAULT_RESUME_PREFERENCES: ResumePreferences = {
  template: "classic",
  sectionOrder: [...DEFAULT_RESUME_ORDER],
  hiddenSections: [],
};

const TEMPLATES: readonly string[] = ["classic", "modern", "minimal"];

function knownKeys(value: unknown): ResumeSectionKey[] {
  if (!Array.isArray(value)) return [];
  const seen = new Set<string>();
  const keys: ResumeSectionKey[] = [];
  for (const item of value) {
    if (typeof item !== "string") continue;
    const key = item.trim().toLowerCase();
    if (!(RESUME_SECTION_KEYS as readonly string[]).includes(key)) continue;
    if (seen.has(key)) continue;
    seen.add(key);
    keys.push(key as ResumeSectionKey);
  }
  return keys;
}

/** Coerce any backend/snapshot payload into safe preferences. */
export function normalizeResumePreferences(raw: unknown): ResumePreferences {
  if (!raw || typeof raw !== "object") {
    return {
      template: "classic",
      sectionOrder: [...DEFAULT_RESUME_ORDER],
      hiddenSections: [],
    };
  }
  const record = raw as Record<string, unknown>;
  const template =
    typeof record.template === "string" &&
    TEMPLATES.includes(record.template.trim().toLowerCase())
      ? (record.template.trim().toLowerCase() as ResumeTemplate)
      : "classic";
  const order = knownKeys(record.sectionOrder);
  for (const key of DEFAULT_RESUME_ORDER) {
    if (!order.includes(key)) order.push(key);
  }
  return {
    template,
    sectionOrder: order,
    hiddenSections: knownKeys(record.hiddenSections),
  };
}
