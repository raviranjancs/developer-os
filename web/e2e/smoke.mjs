/**
 * Zero-dependency smoke E2E (no Playwright/Cypress install needed).
 *
 *   npm run build && npm run test:e2e          # spawns `next start`
 *   BASE_URL=https://example.com npm run test:e2e   # checks a deployment
 *
 * Covers what must never regress silently: public routes render without
 * a backend, security headers/CSP framing policy are present and split
 * correctly between app routes (DENY) and public pages (SAMEORIGIN),
 * and the a11y basics (lang, skip link, #main-content target) exist.
 * It does NOT drive a browser — for interaction flows (signup, publish)
 * add Playwright later; keep this as the fast gate in CI.
 */
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { existsSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const webRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const PORT = process.env.E2E_PORT ?? "3100";
let base = process.env.BASE_URL?.replace(/\/$/, "");
let server = null;

async function waitForServer(url, timeoutMs = 60_000) {
  const deadline = Date.now() + timeoutMs;
  for (;;) {
    try {
      const res = await fetch(url, { signal: AbortSignal.timeout(2000) });
      if (res.status < 500) return;
    } catch { /* not up yet */ }
    if (Date.now() > deadline) throw new Error(`server did not start at ${url}`);
    await new Promise((r) => setTimeout(r, 500));
  }
}

if (!base) {
  assert.ok(
    existsSync(path.join(webRoot, ".next", "BUILD_ID")),
    "no production build found — run `npm run build` first (or set BASE_URL)",
  );
  base = `http://127.0.0.1:${PORT}`;
  server = spawn(
    process.execPath,
    [path.join(webRoot, "node_modules/next/dist/bin/next"), "start", "-p", PORT],
    { cwd: webRoot, stdio: ["ignore", "pipe", "pipe"], env: { ...process.env, NODE_ENV: "production" } },
  );
  server.stderr.on("data", (d) => process.stderr.write(`[next] ${d}`));
}

let checks = 0;
function check(name, fn) {
  fn();
  checks += 1;
  console.log(`  ok ${name}`);
}

try {
  await waitForServer(`${base}/`);

  // Public routes render (backend may be down; these must not need it).
  for (const route of ["/", "/login", "/signup", "/privacy", "/terms", "/search", "/robots.txt", "/sitemap.xml"]) {
    const res = await fetch(`${base}${route}`);
    check(`GET ${route} -> 200`, () => assert.equal(res.status, 200));
    if (route === "/") {
      const html = await res.text();
      const csp = res.headers.get("content-security-policy") ?? "";
      check("CSP present with frame-ancestors 'none' on /", () =>
        assert.match(csp, /frame-ancestors 'none'/));
      check("CSP locks object/base/form/frame sources", () => {
        assert.match(csp, /object-src 'none'/);
        assert.match(csp, /base-uri 'self'/);
        assert.match(csp, /form-action 'self'/);
        assert.match(csp, /frame-src 'self' https:\/\/www\.google\.com/);
      });
      check("hardening headers on /", () => {
        assert.equal(res.headers.get("x-frame-options"), "DENY");
        assert.equal(res.headers.get("x-content-type-options"), "nosniff");
        assert.equal(res.headers.get("referrer-policy"), "strict-origin-when-cross-origin");
        assert.equal(res.headers.get("cross-origin-opener-policy"), "same-origin");
        assert.match(res.headers.get("permissions-policy") ?? "", /camera=\(\)/);
        assert.equal(res.headers.get("x-powered-by"), null);
      });
      check("a11y basics on / (lang, skip link, main target)", () => {
        assert.match(html, /<html[^>]+lang="en"/);
        assert.match(html, /href="#main-content"[^>]*>\s*Skip to main content/);
        assert.match(html, /id="main-content"/);
      });
    }
  }

  // Public portfolio path: framing is SAMEORIGIN (Live Preview iframe),
  // even when the user does not exist (404) — policy is per-path.
  const pub = await fetch(`${base}/u/__e2e_nonexistent_user__`);
  // 404 when the backend answers, 500 (error boundary) when it is down;
  // either way the per-path framing policy must hold.
  check("GET /u/<missing> is 404/500 with SAMEORIGIN framing", () => {
    assert.ok(pub.status === 404 || pub.status === 500, `status ${pub.status}`);
    assert.equal(pub.headers.get("x-frame-options"), "SAMEORIGIN");
    assert.match(pub.headers.get("content-security-policy") ?? "", /frame-ancestors 'self'/);
  });

  // Auth-gated area must not be frameable either.
  const dash = await fetch(`${base}/dashboard`, { redirect: "manual" });
  check("/dashboard framing stays DENY", () =>
    assert.equal(dash.headers.get("x-frame-options"), "DENY"));

  console.log(`e2e smoke: ${checks} checks pass against ${base}`);
} finally {
  if (server) server.kill("SIGTERM");
}
