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
 *  - frame-ancestors 'none' (+ X-Frame-Options) prevents clickjacking;
 *    nothing in Shilp is meant to be iframed.
 */
const isDev = process.env.NODE_ENV === "development";

function apiOrigin() {
  try {
    return new URL(process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080").origin;
  } catch {
    return "http://localhost:8080";
  }
}

const contentSecurityPolicy = [
  "default-src 'self'",
  `script-src 'self' 'unsafe-inline'${isDev ? " 'unsafe-eval'" : ""}`,
  "style-src 'self' 'unsafe-inline'",
  "img-src 'self' data: blob: https:",
  "font-src 'self' data:",
  `connect-src 'self' ${apiOrigin()}${isDev ? " ws: wss:" : ""}`,
  "object-src 'none'",
  "base-uri 'self'",
  "form-action 'self'",
  "frame-ancestors 'none'",
].join("; ");

const securityHeaders = [
  { key: "Content-Security-Policy", value: contentSecurityPolicy },
  { key: "X-Content-Type-Options", value: "nosniff" },
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  { key: "X-Frame-Options", value: "DENY" },
  {
    key: "Permissions-Policy",
    value: "camera=(), microphone=(), geolocation=(), payment=()",
  },
  // Ignored by browsers over plain HTTP (local dev); no
  // includeSubDomains/preload so a new domain is not locked in.
  { key: "Strict-Transport-Security", value: "max-age=31536000" },
];

/** @type {import('next').NextConfig} */
const nextConfig = {
  reactStrictMode: true,
  async headers() {
    return [{ source: "/(.*)", headers: securityHeaders }];
  },
};
export default nextConfig;
