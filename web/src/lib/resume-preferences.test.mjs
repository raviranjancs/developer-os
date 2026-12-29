// Phase 8A resume-preference normalization. Run: npm test
// (Node >= 22 strips TS types, same as the other src/lib/*.test.mjs.)
import assert from "node:assert/strict";
import {
  DEFAULT_RESUME_ORDER,
  normalizeResumePreferences,
} from "./resume-preferences.ts";

// Absent / malformed payloads fall back to classic + default order.
for (const raw of [null, undefined, "modern", 42, []]) {
  const prefs = normalizeResumePreferences(raw);
  assert.equal(prefs.template, "classic");
  assert.deepEqual(prefs.sectionOrder, DEFAULT_RESUME_ORDER);
  assert.deepEqual(prefs.hiddenSections, []);
}

// Valid payload round-trips; case is normalized.
assert.deepEqual(
  normalizeResumePreferences({
    template: "MODERN",
    sectionOrder: ["projects", "summary", "skills", "experience", "education", "credentials"],
    hiddenSections: ["education"],
  }),
  {
    template: "modern",
    sectionOrder: ["projects", "summary", "skills", "experience", "education", "credentials"],
    hiddenSections: ["education"],
  },
);

// Unknown template, unknown/duplicate keys dropped; missing sections
// appended in default order so nothing silently disappears.
const partial = normalizeResumePreferences({
  template: "fancy",
  sectionOrder: ["skills", "skills", "bogus", "summary"],
  hiddenSections: ["skills", "nope", "skills"],
});
assert.equal(partial.template, "classic");
assert.deepEqual(partial.sectionOrder, [
  "skills",
  "summary",
  "experience",
  "projects",
  "education",
  "credentials",
]);
assert.deepEqual(partial.hiddenSections, ["skills"]);
