/**
 * Single choke point for turning user-supplied strings into href/src.
 *
 * User content is rendered as React text everywhere (never HTML), so the
 * remaining XSS surface is URL schemes: a stored `javascript:`/`data:`
 * link, a protocol-relative `//evil` "internal" path, an arbitrary
 * iframe embed, or a `</script>` breakout inside JSON-LD. Everything
 * that renders a stored URL should go through one of these helpers —
 * do not hand-roll `/^https?:\/\//` checks at call sites.
 *
 * Parsing with `new URL` (instead of a prefix regex) also rejects
 * embedded credentials (`https://trusted.example@evil.example/` renders
 * as a trusted-looking link) and control-character smuggling
 * (`java\tscript:`), which browsers strip before resolving.
 */

function parseHttpUrl(url: string | null | undefined): URL | null {
  if (!url) return null;
  const trimmed = url.trim();
  // Reject whitespace/control chars anywhere: browsers strip some of
  // them, which is exactly how scheme smuggling works.
  if (!trimmed || /[\s\u0000-\u001f\u007f]/.test(trimmed)) return null;
  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    return null;
  }
  if (parsed.protocol !== "http:" && parsed.protocol !== "https:") return null;
  if (!parsed.hostname) return null;
  if (parsed.username || parsed.password) return null;
  return parsed;
}

/** Only absolute http(s) URLs without credentials become links. */
export function safeHttpUrl(url: string | null | undefined): string | null {
  return parseHttpUrl(url)?.toString() ?? null;
}

/**
 * Image sources additionally allow raster `data:image/` URIs (uploaded
 * avatars are stored that way). SVG data URIs are excluded: harmless in
 * an <img>, but there is no legitimate producer of them here. Never use
 * this for links — only for <img src>.
 */
export function safeImageUrl(url: string | null | undefined): string | null {
  if (!url) return null;
  const trimmed = url.trim();
  if (/^data:image\/(?:png|jpe?g|webp|gif);base64,[a-z0-9+/=\s]+$/i.test(trimmed)) {
    return trimmed;
  }
  return safeHttpUrl(trimmed);
}

/**
 * Same-origin path from stored/API data (search results, notifications).
 * Rejects protocol-relative `//host`, backslash tricks (`/\host`, which
 * some browsers normalise to `//host`), and control characters.
 */
export function safeInternalPath(path: string | null | undefined): string | null {
  if (!path) return null;
  const trimmed = path.trim();
  if (!trimmed.startsWith("/") || trimmed.startsWith("//")) return null;
  if (/[\\\s\u0000-\u001f\u007f]/.test(trimmed)) return null;
  return trimmed;
}

/**
 * Business map embeds: only Google Maps embed URLs may be iframed.
 * Anything else (arbitrary sites, `javascript:`, look-alike hosts such
 * as `google.com.evil.example`) is dropped, and the CSP `frame-src`
 * in next.config.mjs enforces the same allowlist at the browser.
 */
export function safeMapEmbedUrl(url: string | null | undefined): string | null {
  const parsed = parseHttpUrl(url);
  if (!parsed || parsed.protocol !== "https:") return null;
  const host = parsed.hostname.toLowerCase();
  const isGoogleMaps =
    (host === "www.google.com" || host === "google.com" || host === "maps.google.com") &&
    (parsed.pathname.startsWith("/maps/embed") || parsed.pathname === "/maps");
  return isGoogleMaps ? parsed.toString() : null;
}

/**
 * Serialize a value for an inline `<script type="application/ld+json">`.
 * JSON.stringify alone does NOT stop `</script>` inside a user string
 * from closing the element; unicode-escaping <, >, & and the JS line
 * separators makes breakout impossible while keeping valid JSON.
 */
export function jsonLdScriptContent(value: unknown): string {
  return JSON.stringify(value)
    .replace(/</g, "\\u003c")
    .replace(/>/g, "\\u003e")
    .replace(/&/g, "\\u0026")
    .replace(/\u2028/g, "\\u2028")
    .replace(/\u2029/g, "\\u2029");
}
