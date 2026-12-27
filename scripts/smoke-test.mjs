#!/usr/bin/env node
/**
 * Shilp end-to-end smoke test against a running backend.
 *
 * Usage:
 *   SHILP_API_BASE_URL=http://localhost:8080 node scripts/smoke-test.mjs
 *
 * Flow: health -> register -> login -> create profile/project ->
 * publish -> fetch public /u/{username} API -> unpublish -> public 404.
 * Uses a throwaway random user; safe to re-run. Exits non-zero on failure.
 * Requires Node 18+ (global fetch). No dependencies.
 */
const BASE = (process.env.SHILP_API_BASE_URL || "http://localhost:8080").replace(/\/$/, "");
const suffix = Math.random().toString(36).slice(2, 10);
const username = `smoke_${suffix}`;
const email = `${username}@example.invalid`;
const password = `Smoke-${suffix}-Passw0rd!`;

let step = 0;
function ok(name) {
  step += 1;
  console.log(`ok ${step} - ${name}`);
}
function fail(name, detail) {
  console.error(`FAIL - ${name}: ${detail}`);
  process.exit(1);
}

async function req(method, path, { token, body } = {}) {
  const res = await fetch(`${BASE}${path}`, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch { /* non-JSON */ }
  return { status: res.status, json, text };
}
// APIs may wrap payloads in { data: ... } or return them directly.
const unwrap = (j) => (j && typeof j === "object" && "data" in j ? j.data : j);

// 1. Health
{
  const r = await req("GET", "/actuator/health");
  if (r.status !== 200) fail("health", `expected 200, got ${r.status} ${r.text.slice(0, 200)}`);
  ok("backend health");
}

// 2. Register
{
  const r = await req("POST", "/api/v1/auth/register", {
    body: { username, email, password, displayName: "Smoke Test" },
  });
  if (![200, 201].includes(r.status)) fail("register", `${r.status} ${r.text.slice(0, 300)}`);
  ok(`register ${username}`);
}

// 3. Login
let token;
{
  const r = await req("POST", "/api/v1/auth/login", { body: { username, email, password } });
  if (r.status !== 200) fail("login", `${r.status} ${r.text.slice(0, 300)}`);
  const data = unwrap(r.json) || {};
  token = data.accessToken || data.token || data.access_token;
  if (!token) fail("login", `no access token in response keys: ${Object.keys(data)}`);
  ok("login");
}

// 4. Profile + project (draft)
{
  const r = await req("PUT", "/api/v1/me/profile", {
    token,
    body: { fullName: "Smoke Test", headline: "Smoke tester", bio: "Created by smoke-test.mjs" },
  });
  if (r.status !== 200) fail("put profile", `${r.status} ${r.text.slice(0, 300)}`);
  ok("create profile");

  const p = await req("POST", "/api/v1/me/projects", {
    token,
    body: { title: "Smoke Project", description: "Smoke test project", technologies: ["Java"] },
  });
  if (![200, 201].includes(p.status)) fail("create project", `${p.status} ${p.text.slice(0, 300)}`);
  ok("create project");
}

// 5. Public page must 404 before publish
{
  const r = await req("GET", `/api/v1/public/u/${username}`);
  if (r.status !== 404) fail("unpublished is private", `expected 404, got ${r.status}`);
  ok("unpublished portfolio is not public");
}

// 6. Publish, then public page serves the snapshot
{
  const r = await req("POST", "/api/v1/me/portfolio/publish", { token, body: {} });
  if (r.status !== 200) fail("publish", `${r.status} ${r.text.slice(0, 300)}`);
  ok("publish");

  const pub = await req("GET", `/api/v1/public/u/${username}`);
  if (pub.status !== 200) fail("public page", `${pub.status} ${pub.text.slice(0, 300)}`);
  if (!JSON.stringify(pub.json).includes("Smoke Test")) fail("public page", "profile name missing from public payload");
  ok(`public /u/${username} serves published snapshot`);
}

// 7. Unpublish -> 404 again
{
  const r = await req("POST", "/api/v1/me/portfolio/unpublish", { token, body: {} });
  if (r.status !== 200) fail("unpublish", `${r.status} ${r.text.slice(0, 300)}`);
  const pub = await req("GET", `/api/v1/public/u/${username}`);
  if (pub.status !== 404) fail("unpublished 404", `expected 404, got ${pub.status}`);
  ok("unpublish removes public page");
}

console.log(`\nSmoke test passed (${step} checks) against ${BASE}`);
