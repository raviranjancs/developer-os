// Regression: /dashboard/business crashed for accounts with no business.
// Run: node src/lib/business.test.mjs   (Node >= 22 strips TS types)
import assert from "node:assert/strict";
import { normalizeBusiness } from "./business.ts";

// Backend NON_NULL envelope with data omitted (no business yet).
assert.equal(normalizeBusiness({ success: true, message: "Operation successful", timestamp: "2026-12-28T00:00:00Z" }), null);
assert.equal(normalizeBusiness(null), null);
assert.equal(normalizeBusiness(undefined), null);
assert.equal(normalizeBusiness({}), null);
assert.equal(normalizeBusiness("nope"), null);
assert.equal(normalizeBusiness({ id: "1", slug: "x" }), null); // no name

// Partial payload: missing child lists / hours / sections never crash.
const partial = normalizeBusiness({ id: "1", slug: "my-biz", name: "My Biz" });
assert.deepEqual(partial.services, []);
assert.deepEqual(partial.products, []);
assert.deepEqual(partial.gallery, []);
assert.deepEqual(partial.testimonials, []);
assert.deepEqual(partial.hours, []);
assert.equal(partial.sections.length, 8);
assert.equal(partial.published, false);

// Malformed sections/hours filtered, defaults merged, order preserved.
const messy = normalizeBusiness({
  id: "1", slug: "my-biz", name: "My Biz", published: true,
  sections: [{ key: "products", visible: false }, null, { visible: true }, { key: "about" }],
  hours: [{ day: "Mon", time: "9-5" }, { day: 3 }, "x"],
  services: [{ id: "s1", title: "Cut" }],
});
assert.equal(messy.sections[0].key, "products");
assert.equal(messy.sections[0].visible, false);
assert.equal(messy.sections.length, 8);
assert.deepEqual(messy.hours, [{ day: "Mon", time: "9-5" }]);
assert.equal(messy.services.length, 1);

console.log("business: empty-state normalization cases pass");
