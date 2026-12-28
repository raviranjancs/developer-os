// Phase 16 regression test: exactly one sidebar item active.
// Run: node src/lib/nav-active.test.mjs   (Node >= 22 strips TS types)
import assert from "node:assert/strict";
import { activeNavHref } from "./nav-active.ts";

const hrefs = [
  "/dashboard",
  "/dashboard/showcase",
  "/dashboard/preview",
  "/dashboard/showcase#projects",
  "/dashboard/showcase#project-editor",
  "/dashboard/lab",
  "/dashboard/integrations?provider=GFG",
  "/dashboard/integrations?provider=LEETCODE",
  "/dashboard/integrations?provider=GITHUB",
  "/dashboard/activity",
  "/dashboard/integrations",
  "/dashboard/inbox",
];

const at = (pathname, search = "", hash = "") =>
  activeNavHref(hrefs, { pathname, search, hash });

// The reported bug: GitHub must select ONLY GitHub Sync.
assert.equal(at("/dashboard/integrations", "?provider=GITHUB"), "/dashboard/integrations?provider=GITHUB");
assert.equal(at("/dashboard/integrations", "?provider=GFG"), "/dashboard/integrations?provider=GFG");
assert.equal(at("/dashboard/integrations", "?provider=LEETCODE"), "/dashboard/integrations?provider=LEETCODE");
// Integration Hub only when no provider selected.
assert.equal(at("/dashboard/integrations"), "/dashboard/integrations");
// Showcase family: hash items win over plain Profile & Bio.
assert.equal(at("/dashboard/showcase"), "/dashboard/showcase");
assert.equal(at("/dashboard/showcase", "", "#projects"), "/dashboard/showcase#projects");
assert.equal(at("/dashboard/showcase", "", "#project-editor"), "/dashboard/showcase#project-editor");
// Dashboard exact only; other pages single match; unknown = none.
assert.equal(at("/dashboard"), "/dashboard");
assert.equal(at("/dashboard/lab"), "/dashboard/lab");
assert.equal(at("/dashboard/education"), null);

console.log("nav-active: all exactly-one-active cases pass");
