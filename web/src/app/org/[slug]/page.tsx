import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Globe, Mail, MapPin, Users } from "lucide-react";
import { brand } from "@/lib/brand";
import { API_BASE, type PublicOrganization } from "@/lib/api";
import { SITE_URL } from "@/lib/public-portfolio";
import { ThemeToggle } from "@/components/theme";
import { jsonLdScriptContent, safeHttpUrl } from "@/lib/safe-url";

export const revalidate = 60;

const httpUrl = safeHttpUrl;

async function fetchOrg(slug: string): Promise<PublicOrganization | null> {
  const res = await fetch(
    `${API_BASE}/api/v1/public/org/${encodeURIComponent(slug)}`,
    {
      headers: { Accept: "application/json" },
      next: { revalidate: 60 },
      signal: AbortSignal.timeout(8000),
    },
  ).catch(() => null);
  if (!res) throw new Error("Organization page temporarily unavailable");
  // PRIVATE organizations are 404 too — indistinguishable from missing.
  if (res.status === 404) return null;
  if (!res.ok) throw new Error("Organization page temporarily unavailable");
  const body = await res.json().catch(() => null);
  return (body?.data as PublicOrganization) ?? null;
}

export async function generateMetadata(
  { params }: { params: Promise<{ slug: string }> },
): Promise<Metadata> {
  const { slug } = await params;
  const org = await fetchOrg(slug).catch(() => null);
  if (!org) {
    return {
      title: `Organization not found — ${brand.name}`,
      robots: { index: false, follow: false },
    };
  }
  const description =
    org.description?.trim().slice(0, 160) ||
    `${org.name} on ${brand.name} — ${org.memberCount} ${
      org.memberCount === 1 ? "member" : "members"
    }.`;
  const url = `${SITE_URL}/org/${org.slug}`;
  const image = httpUrl(org.coverImageUrl) ?? httpUrl(org.logoUrl);
  return {
    title: `${org.name} — ${brand.name}`,
    description,
    alternates: { canonical: url },
    openGraph: {
      title: org.name,
      description,
      url,
      siteName: brand.name,
      type: "website",
      ...(image ? { images: [{ url: image, alt: org.name }] } : {}),
    },
    twitter: {
      card: image ? "summary_large_image" : "summary",
      title: org.name,
      description,
      ...(image ? { images: [image] } : {}),
    },
  };
}

export default async function OrganizationPublicPage(
  { params }: { params: Promise<{ slug: string }> },
) {
  const { slug } = await params;
  const org = await fetchOrg(slug);
  if (!org) notFound();

  const cover = httpUrl(org.coverImageUrl);
  const logo = httpUrl(org.logoUrl);
  const website = httpUrl(org.websiteUrl);
  const url = `${SITE_URL}/org/${org.slug}`;
  const jsonLd = {
    "@context": "https://schema.org",
    "@type": "Organization",
    name: org.name,
    url,
    ...(org.description?.trim() ? { description: org.description.trim() } : {}),
    ...(logo ? { logo } : {}),
    ...(website ? { sameAs: [website] } : {}),
    ...(org.email ? { email: org.email } : {}),
    ...(org.location ? { address: org.location } : {}),
  };

  return (
    <main id="main-content" tabIndex={-1} className="min-h-screen w-full overflow-x-clip bg-bg text-ink">
      <script
        type="application/ld+json"
        // Escaped: org name/description are user text and must never
        // be able to close this <script> element (see @/lib/safe-url).
        dangerouslySetInnerHTML={{ __html: jsonLdScriptContent(jsonLd) }}
      />
      <header className="sticky top-0 z-40 border-b border-line bg-bg/90 backdrop-blur">
        <div className="flex w-full items-center justify-between gap-4 px-5 py-3.5 sm:px-8 lg:px-12">
          <Link href="/" className="flex min-w-0 items-center gap-2.5">
            <span aria-hidden className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-[#007A74] text-sm font-bold text-white">
              V
            </span>
            <span className="truncate text-sm font-semibold tracking-tight">{brand.name}</span>
          </Link>
          <div className="flex shrink-0 items-center gap-2">
            <ThemeToggle />
            <Link href="/dashboard/organizations" className="btn-primary px-4 py-2 text-sm">
              Your organizations
            </Link>
          </div>
        </div>
      </header>

      {/* Full-width cover */}
      {cover ? (
        // eslint-disable-next-line @next/next/no-img-element
        <img src={cover} alt="" width={1600} height={640} decoding="async" fetchPriority="high" className="h-44 w-full object-cover sm:h-64 lg:h-80" />
      ) : (
        <div aria-hidden className="h-28 w-full bg-[#007A74] sm:h-40" />
      )}

      <div className="w-full px-5 pb-16 sm:px-8 lg:px-12">
        <div className="-mt-10 flex flex-wrap items-end gap-4 sm:-mt-14">
          {logo ? (
            // eslint-disable-next-line @next/next/no-img-element
            <img
              src={logo}
              alt={`${org.name} logo`} width={224} height={224} decoding="async"
              className="h-20 w-20 shrink-0 rounded-2xl border-4 border-bg bg-surface object-cover sm:h-28 sm:w-28"
            />
          ) : (
            <span
              aria-hidden
              className="flex h-20 w-20 shrink-0 items-center justify-center rounded-2xl border-4 border-bg bg-[#007A74] text-3xl font-bold text-white sm:h-28 sm:w-28 sm:text-4xl"
            >
              {org.name.trim().slice(0, 1).toUpperCase() || "?"}
            </span>
          )}
          <div className="min-w-0 pb-1">
            <p className="eyebrow">/org/{org.slug}</p>
            <h1 className="mt-1 break-words text-3xl font-bold tracking-tight [overflow-wrap:anywhere] sm:text-5xl">
              {org.name}
            </h1>
          </div>
        </div>

        <div className="mt-6 flex flex-wrap items-center gap-2 text-sm">
          <span className="inline-flex items-center gap-1.5 rounded-full bg-[#007A74] px-3.5 py-1.5 font-semibold text-white">
            <Users size={14} aria-hidden />
            {org.memberCount} {org.memberCount === 1 ? "member" : "members"}
          </span>
          {org.location && (
            <span className="inline-flex items-center gap-1.5 rounded-full border border-line px-3.5 py-1.5 font-medium text-muted">
              <MapPin size={14} aria-hidden /> {org.location}
            </span>
          )}
          {website && (
            <a
              href={website}
              target="_blank"
              rel="noreferrer"
              className="inline-flex max-w-full items-center gap-1.5 rounded-full border border-line px-3.5 py-1.5 font-medium text-[#007A74] hover:underline"
            >
              <Globe size={14} aria-hidden className="shrink-0" />
              <span className="truncate">{website.replace(/^https?:\/\//i, "")}</span>
            </a>
          )}
          {org.email && (
            <a
              href={`mailto:${org.email}`}
              className="inline-flex max-w-full items-center gap-1.5 rounded-full border border-line px-3.5 py-1.5 font-medium hover:text-[#007A74]"
            >
              <Mail size={14} aria-hidden className="shrink-0" />
              <span className="truncate">{org.email}</span>
            </a>
          )}
        </div>

        {org.description?.trim() && (
          <section aria-label={`About ${org.name}`} className="mt-10 max-w-3xl">
            <h2 className="text-2xl font-semibold tracking-tight">About</h2>
            <p className="mt-3 whitespace-pre-line leading-relaxed text-muted">
              {org.description.trim()}
            </p>
          </section>
        )}
      </div>

      <footer className="border-t border-line px-5 py-8 text-sm text-muted sm:px-8 lg:px-12">
        {org.name} · Powered by {brand.name}
      </footer>
    </main>
  );
}
