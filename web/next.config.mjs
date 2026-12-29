/**
 * Security headers for every route (Phase 8).
 *
 * CSP notes — kept compatible with how this app actually works:
 *  - script-src needs 'unsafe-inline': Next.js hydration payloads and
 *    the inline theme-init script in the root layout are inline.
 *    ('unsafe-eval' is added in development only, for React Refresh.)
 *  - style-src needs 'unsafe-inline' for inline style attributes
 *    (progress bars, chart widths, template accents).
 *  - img-src allows https: because avatar/project images are
 *    user-supplied URLs on arbitrary hosts.
 *  - connect-src allows the configured API origin
 *    (NEXT_PUBLIC_API_BASE_URL, resolved at build time like the rest
 *    of the NEXT_PUBLIC_* values) so browser fetches to the backend
 *    work when it is not same-origin.
 *  - Framing is denied by default to prevent clickjacking. The only
 *    exception is the public portfolio/business pages (/u/* and the
 *    future /b/*), which the dashboard Live Preview embeds in an
 *    iframe. Those pages may be framed by this same origin only
 *    (frame-ancestors 'self' + X-Frame-Options: SAMEORIGIN); every
 *    other route — dashboard, auth, landing — stays DENY/'none'.
 */
const isDev = process.env.NODE_ENV === "development";

function apiOrigin() {
  try {
    return new URL(process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080").origin;
  } catch {
    return "http://localhost:8080";
  }
}

function contentSecurityPolicy(frameAncestors) {
  return [
    "default-src 'self'",
    `script-src 'self' 'unsafe-inline'${isDev ? " 'unsafe-eval'" : ""}`,
    "style-src 'self' 'unsafe-inline'",
    "img-src 'self' data: blob: https:",
    "font-src 'self' data:",
    `connect-src 'self' ${apiOrigin()}${isDev ? " ws: wss:" : ""}`,
    "object-src 'none'",
    // Only same-origin (Live Preview), Google Maps embeds, and blob:
    // URLs created by this origin (LaTeX PDF preview) may be iframed;
    // matches safeMapEmbedUrl in src/lib/safe-url.ts. Without
    // frame-src this fell back to default-src 'self' and the business
    // map embed was silently blocked.
    "frame-src 'self' blob: https://www.google.com https://maps.google.com",
    "worker-src 'self' blob:",
    "manifest-src 'self'",
    "base-uri 'self'",
    "form-action 'self'",
    `frame-ancestors ${frameAncestors}`,
  ].join("; ");
}

function securityHeaders(frameAncestors, xFrameOptions) {
  return [
    { key: "Content-Security-Policy", value: contentSecurityPolicy(frameAncestors) },
    { key: "X-Content-Type-Options", value: "nosniff" },
    { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
    { key: "X-Frame-Options", value: xFrameOptions },
    {
      key: "Permissions-Policy",
      value: "camera=(), microphone=(), geolocation=(), payment=()",
    },
    // Isolate the browsing context from cross-origin openers/popups.
    { key: "Cross-Origin-Opener-Policy", value: "same-origin" },
    // Ignored by browsers over plain HTTP (local dev); no
    // includeSubDomains/preload so a new domain is not locked in.
    { key: "Strict-Transport-Security", value: "max-age=31536000" },
  ];
}

const denyFramingHeaders = securityHeaders("'none'", "DENY");
const sameOriginFramingHeaders = securityHeaders("'self'", "SAMEORIGIN");

/** @type {import('next').NextConfig} */
const nextConfig = {
  reactStrictMode: true,
  poweredByHeader: false,
  async headers() {
    return [
      // Public pages the dashboard Live Preview iframes: same-origin
      // framing only, so third-party sites still cannot embed them.
      { source: "/u/:path*", headers: sameOriginFramingHeaders },
      { source: "/b/:path*", headers: sameOriginFramingHeaders },
      // Everything else (dashboard, auth, landing, ...) stays DENY.
      // The negative lookahead keeps this rule disjoint from the two
      // public-page rules above, so no response ever carries both a
      // DENY and a SAMEORIGIN framing policy.
      { source: "/((?!u/|b/).*)", headers: denyFramingHeaders },
    ];
  },
};
export default nextConfig;
