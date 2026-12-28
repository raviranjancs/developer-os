// XSS URL-allowlist cases. Run: node src/lib/safe-url.test.mjs
// (Node >= 22 strips TS types, same as the other src/lib/*.test.mjs.)
import assert from "node:assert/strict";
import {
  jsonLdScriptContent,
  safeHttpUrl,
  safeImageUrl,
  safeInternalPath,
  safeMapEmbedUrl,
} from "./safe-url.ts";

// safeHttpUrl: plain links pass, dangerous schemes/credentials do not.
assert.equal(safeHttpUrl("https://example.com/a?b=1"), "https://example.com/a?b=1");
assert.equal(safeHttpUrl(" http://example.com "), "http://example.com/");
for (const bad of [
  "javascript:alert(1)",
  "JaVaScRiPt:alert(1)",
  "java\tscript:alert(1)",
  "data:text/html,<script>alert(1)</script>",
  "//evil.example/path",
  "/relative/path",
  "https://trusted.example@evil.example/",
  "https://user:pass@example.com/",
  "https://exa mple.com/",
  "",
  null,
  undefined,
]) {
  assert.equal(safeHttpUrl(bad), null, `safeHttpUrl(${String(bad)})`);
}

// safeImageUrl: raster data URIs (avatars) yes, SVG/HTML data URIs no.
assert.equal(safeImageUrl("https://cdn.example/a.png"), "https://cdn.example/a.png");
assert.ok(safeImageUrl("data:image/webp;base64,UklGRg=="));
assert.equal(safeImageUrl("data:image/svg+xml;base64,PHN2Zz48L3N2Zz4="), null);
assert.equal(safeImageUrl("data:text/html;base64,PHNjcmlwdD4="), null);
assert.equal(safeImageUrl("javascript:alert(1)"), null);

// safeInternalPath: same-origin only, no protocol-relative/backslash.
assert.equal(safeInternalPath("/u/alice"), "/u/alice");
assert.equal(safeInternalPath("/search?q=a%20b"), "/search?q=a%20b");
for (const bad of ["//evil.example", "/\\evil.example", "https://evil.example", "u/alice", "", null]) {
  assert.equal(safeInternalPath(bad), null, `safeInternalPath(${String(bad)})`);
}

// safeMapEmbedUrl: Google Maps embeds only.
assert.ok(safeMapEmbedUrl("https://www.google.com/maps/embed?pb=abc"));
assert.ok(safeMapEmbedUrl("https://maps.google.com/maps?q=Delhi&output=embed"));
for (const bad of [
  "https://www.google.com.evil.example/maps/embed",
  "https://evil.example/maps/embed",
  "http://www.google.com/maps/embed?pb=abc",
  "javascript:alert(1)",
  "https://www.google.com/search?q=x",
  null,
]) {
  assert.equal(safeMapEmbedUrl(bad), null, `safeMapEmbedUrl(${String(bad)})`);
}

// jsonLdScriptContent: a stored </script> can never close the element,
// and the result is still valid JSON with the original value.
const payload = { name: '</script><script>alert(1)</script> & \u2028line' };
const serialized = jsonLdScriptContent(payload);
assert.ok(!serialized.includes("</script>"));
assert.ok(!serialized.includes("<"));
assert.deepEqual(JSON.parse(serialized), payload);

console.log("safe-url: XSS allowlist + JSON-LD escaping cases pass");
