// VEYRA Phase 5 payload normalization cases.
// Run: node src/lib/services.test.mjs   (Node >= 22 strips TS types)
import assert from "node:assert/strict";
import {
  SEARCH_FILTERS,
  collectPreferenceToggles,
  normalizeEntitlements,
  normalizeNotificationPreferences,
  normalizeSearchPage,
  normalizeSuggestions,
  safeSearchUrl,
  searchTypeLabel,
  setPreferenceValue,
} from "./services.ts";

/* search: the specified envelope-data shape */
const page = normalizeSearchPage(
  {
    items: [
      { type: "PEOPLE", id: "1", title: "Ada", subtitle: "@ada", description: "Engineer", imageUrl: "https://cdn.example/a.png", url: "/u/ada" },
      { type: "ORGANIZATIONS", id: "2", title: "Studio", subtitle: null, url: "/org/studio" },
      { type: "POSTS", id: "3", title: "", url: "/posts/3" }, // no title -> dropped
      null,
    ],
    page: 1,
    size: 2,
    total: 5,
  },
  { page: 0, size: 20 },
);
assert.equal(page.items.length, 2);
assert.equal(page.items[0].url, "/u/ada");
assert.equal(page.page, 1);
assert.equal(page.total, 5);
assert.equal(page.totalPages, 3);

/* search: malformed payloads degrade, unsafe URLs never become links */
assert.deepEqual(normalizeSearchPage(null, { page: 0, size: 20 }).items, []);
assert.equal(normalizeSearchPage(undefined, { page: 2, size: 10 }).page, 2);
assert.equal(safeSearchUrl("javascript:alert(1)"), "");
assert.equal(safeSearchUrl("//evil.example/x"), "");
assert.equal(safeSearchUrl("https://example.com/x"), "https://example.com/x");
assert.equal(safeSearchUrl("/u/ada"), "/u/ada");

/* search: businesses filter + result linking to /b/{slug} */
assert.ok(SEARCH_FILTERS.some((f) => f.value === "BUSINESSES" && f.label === "Businesses"));
assert.equal(searchTypeLabel("BUSINESSES"), "Business");
const bizPage = normalizeSearchPage(
  { items: [{ type: "BUSINESSES", id: "9", title: "Studio", subtitle: "@studio", url: "/b/studio" }], total: 1 },
  { page: 0, size: 20 },
);
assert.equal(bizPage.items[0].type, "BUSINESSES");
assert.equal(bizPage.items[0].url, "/b/studio");

/* suggestions: every plausible shape, deduped */
assert.deepEqual(normalizeSuggestions(["ada", "Ada", "studio"]), ["ada", "studio"]);
assert.deepEqual(
  normalizeSuggestions({ suggestions: [{ title: "ada" }, { label: "studio" }] }),
  ["ada", "studio"],
);
assert.deepEqual(normalizeSuggestions({ items: [{ query: "rust" }] }), ["rust"]);
assert.deepEqual(normalizeSuggestions(null), []);

/* notification preferences: flat, nested and array forms */
const flat = normalizeNotificationPreferences({
  emailNotifications: true,
  marketingEmails: false,
  userId: "u1",
});
assert.deepEqual(
  collectPreferenceToggles(flat).map((t) => [t.label, t.value]),
  [["Email notifications", true], ["Marketing emails", false]],
);
const toggled = setPreferenceValue(flat, ["marketingEmails"], true);
assert.equal(toggled.marketingEmails, true);
assert.equal(flat.marketingEmails, false); // original untouched
assert.equal(toggled.userId, "u1"); // unknown fields round-trip

const nested = { channels: { email: true, inApp: false }, mentions: true };
assert.deepEqual(
  collectPreferenceToggles(nested).map((t) => t.path.join(".")),
  ["channels.email", "channels.inApp", "mentions"],
);
assert.equal(setPreferenceValue(nested, ["channels", "inApp"], true).channels.inApp, true);

const arrayForm = normalizeNotificationPreferences({
  emailDeliveryConfigured: false,
  preferences: [
    { category: "CONTACT", inAppEnabled: true, emailEnabled: false },
    { category: "SOCIAL", inAppEnabled: true, emailEnabled: true },
  ],
});
assert.deepEqual(
  collectPreferenceToggles(arrayForm).map((t) => t.label),
  ["Contact — In-app", "Contact — Email", "Social — In-app", "Social — Email"],
);
// emailDeliveryConfigured is server state, never a toggle.
assert.equal(arrayForm.emailDeliveryConfigured, false);
assert.equal(
  setPreferenceValue(arrayForm, ["preferences", 0, "emailEnabled"], true)
    .preferences[0].emailEnabled,
  true,
);

/* empty preferences -> defaults offered, not a blank form */
assert.ok(collectPreferenceToggles(normalizeNotificationPreferences(null)).length > 0);
assert.ok(collectPreferenceToggles(normalizeNotificationPreferences({})).length > 0);

/* entitlements: list, wrapper+limits, boolean map */
const list = normalizeEntitlements([
  { key: "ai-generations", status: "ACTIVE", limit: 100, used: 25 },
  { templateKey: "technical-engineer", source: "ONE_TIME_PURCHASE", status: "ACTIVE" },
]);
assert.equal(list.items.length, 2);
assert.equal(list.items[0].label, "Ai generations");
assert.equal(list.items[0].remaining, 75);

const wrapped = normalizeEntitlements({
  plan: "pro-monthly",
  entitlements: [{ feature: "premium", status: "ACTIVE", expiresAt: "2027-01-01" }],
  limits: { portfolios: 5, aiGenerations: { limit: 1000, used: 10 } },
});
assert.equal(wrapped.plan, "pro-monthly");
assert.equal(wrapped.items.length, 3);
assert.equal(wrapped.items[2].remaining, 990);

assert.deepEqual(
  normalizeEntitlements({ premium: true, aiStudio: false }).items.map((e) => e.status),
  ["ACTIVE", "INACTIVE"],
);

/* the exact backend MeEntitlementsDto shape */
const me = normalizeEntitlements({
  plan: "FREE",
  premium: false,
  limits: { portfolios: 1, aiDaily: 10, aiMonthly: 100 },
  usage: { portfolios: 1, portfoliosRemaining: 0 },
  features: [
    { key: "MULTIPLE_PORTFOLIOS", enabled: false },
    { key: "PREMIUM_TEMPLATES", enabled: true },
  ],
  templateEntitlements: [
    { templateKey: "technical-engineer", source: "ONE_TIME_PURCHASE", expiresAt: null },
  ],
  subscription: null,
});
assert.equal(me.plan, "FREE");
const byKey = Object.fromEntries(me.items.map((e) => [e.key, e]));
assert.equal(byKey.MULTIPLE_PORTFOLIOS.status, "INACTIVE");
assert.equal(byKey.PREMIUM_TEMPLATES.status, "ACTIVE");
assert.equal(byKey.portfolios.label, "Portfolios");
assert.equal(byKey.portfolios.used, 1);
assert.equal(byKey.portfolios.remaining, 0);
assert.equal(byKey.aiMonthly.label, "AI generations / month");
assert.equal(byKey.aiMonthly.limit, 100);
assert.equal(byKey["template:technical-engineer"].label, "Technical engineer template");
assert.deepEqual(normalizeEntitlements(null), { items: [] });

console.log("services: search/preferences/entitlements normalization cases pass");
