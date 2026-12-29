// X-Portfolio-Id scoping: content /me paths carry the header;
// portfolios/billing/auth/business/social/org never do.
// Run: node src/lib/active-portfolio.test.mjs   (Node >= 22 strips TS types)
import assert from "node:assert/strict";
import {
  isLockedPortfolio,
  isPortfolioContentPath,
  isReservedPortfolioSlug,
} from "./active-portfolio.ts";

// Content requests -> header.
for (const path of [
  "/api/v1/me",
  "/api/v1/me/profile",
  "/api/v1/me/profile/avatar",
  "/api/v1/me/projects",
  "/api/v1/me/projects/abc/milestones",
  "/api/v1/me/experiences",
  "/api/v1/me/skills",
  "/api/v1/me/social-links", // profile links are content, not social graph
  "/api/v1/me/articles",
  "/api/v1/me/portfolio",
  "/api/v1/me/portfolio/preview?template=modern",
  "/api/v1/me/template",
  "/api/v1/me/homepage-sections",
  "/api/v1/me/site-settings",
  "/api/v1/me/integrations/GITHUB/sync",
  "/api/v1/me/inbox?page=0&size=20",
]) {
  assert.equal(isPortfolioContentPath(path), true, path);
}

// Account-level / non-/me requests -> no header.
for (const path of [
  "/api/v1/me/portfolios",
  "/api/v1/me/portfolios/abc/publish",
  "/api/v1/me/billing",
  "/api/v1/me/billing/checkout",
  "/api/v1/me/account/username",
  "/api/v1/me/business",
  "/api/v1/me/business/services/abc",
  "/api/v1/me/organizations",
  "/api/v1/me/organization-invites/abc/accept",
  "/api/v1/me/posts",
  "/api/v1/me/posts/abc/like",
  "/api/v1/me/saved-posts",
  "/api/v1/me/follows/someone",
  "/api/v1/me/comments/abc",
  "/api/v1/me/social/autoshare",
  "/api/v1/me/latex-documents",
  "/api/v1/me/latex-documents/abc/compile",
  "/api/v1/auth/login",
  "/api/v1/auth/refresh",
  "/api/v1/public/u/someone/design",
  "/api/v1/templates",
  "/api/v1/super-admin/overview",
]) {
  assert.equal(isPortfolioContentPath(path), false, path);
}

// LOCKED in either DTO spelling.
assert.equal(isLockedPortfolio({ status: "LOCKED" }), true);
assert.equal(isLockedPortfolio({ locked: true, status: "PUBLISHED" }), true);
assert.equal(isLockedPortfolio({ locked: false, status: "DRAFT" }), false);
assert.equal(isLockedPortfolio({ status: "PUBLISHED" }), false);
assert.equal(isLockedPortfolio({}), false);

// Reserved child-route slugs, case-insensitive.
assert.equal(isReservedPortfolioSlug("resume"), true);
assert.equal(isReservedPortfolioSlug("Resume"), true);
assert.equal(isReservedPortfolioSlug("posts"), true);
assert.equal(isReservedPortfolioSlug("design"), false);

console.log("active-portfolio: header scoping / locked / reserved cases pass");
