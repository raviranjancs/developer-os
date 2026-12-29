import type { Metadata } from "next";
import { brand } from "@/lib/brand";
import { notFound } from "next/navigation";
import { Clock, Mail, MapPin, MessageCircle, Phone, Star } from "lucide-react";
import { API_BASE, type Business } from "@/lib/api";
import { SITE_URL } from "@/lib/public-portfolio";
import { ThemeToggle } from "@/components/theme";
import { EnquiryForm } from "./enquiry-form";
import { AnalyticsBeacon } from "@/components/analytics-beacon";
import { jsonLdScriptContent, safeImageUrl, safeMapEmbedUrl } from "@/lib/safe-url";

export const revalidate = 60;
type PublicBusiness = Omit<Business, "id" | "published" | "publishedAt">;

async function fetchBusiness(slug: string): Promise<PublicBusiness | null> {
  const res = await fetch(`${API_BASE}/api/v1/public/b/${encodeURIComponent(slug)}`, {
    headers: { Accept: "application/json" }, next: { revalidate: 60 },
    signal: AbortSignal.timeout(8000),
  }).catch(() => null);
  if (!res) throw new Error("Business page temporarily unavailable");
  if (res.status === 404) return null;
  if (!res.ok) throw new Error("Business page temporarily unavailable");
  const body = await res.json().catch(() => null);
  return (body?.data as PublicBusiness) ?? null;
}

export async function generateMetadata(
  { params }: { params: Promise<{ slug: string }> }): Promise<Metadata> {
  const { slug } = await params;
  const b = await fetchBusiness(slug).catch(() => null);
  if (!b) return { title: `Business not found — ${brand.name}`, robots: { index: false } };
  const desc = b.tagline || b.about?.slice(0, 160) || `${b.name} on ${brand.name}`;
  const image = safeImageUrl(b.products?.find((p) => p.imageUrl)?.imageUrl)
    ?? safeImageUrl(b.gallery?.[0]?.imageUrl);
  return {
    title: `${b.name} — ${brand.name}`, description: desc,
    alternates: { canonical: `${SITE_URL}/b/${b.slug}` },
    robots: { index: true, follow: true },
    openGraph: {
      title: b.name, description: desc, url: `${SITE_URL}/b/${b.slug}`,
      type: "website", siteName: brand.name,
      ...(image ? { images: [{ url: image, alt: b.name }] } : {}),
    },
    twitter: {
      card: image ? "summary_large_image" : "summary",
      title: b.name, description: desc,
      ...(image ? { images: [image] } : {}),
    },
  };
}

function price(p: { price: number | null; currency: string | null }) {
  if (p.price == null) return null;
  try {
    return new Intl.NumberFormat("en-IN", { style: "currency",
      currency: p.currency || "INR", maximumFractionDigits: 2 }).format(p.price);
  } catch { return `${p.currency ?? "INR"} ${p.price}`; }
}

export default async function BusinessPublicPage(
  { params }: { params: Promise<{ slug: string }> }) {
  const { slug } = await params;
  const b = await fetchBusiness(slug);
  if (!b) notFound();
  const url = `${SITE_URL}/b/${b.slug}`;
  const ratings = (b.testimonials ?? []).filter((t) => t.rating != null);
  const jsonLd = {
    "@context": "https://schema.org",
    "@type": "LocalBusiness",
    name: b.name, url,
    ...(b.tagline || b.about ? { description: b.tagline || b.about } : {}),
    ...(b.email ? { email: b.email } : {}),
    ...(b.phone ? { telephone: b.phone } : {}),
    ...(b.address ? { address: b.address } : {}),
    ...(b.organization?.slug
      ? { parentOrganization: {
          "@type": "Organization", name: b.organization.name,
          url: `${SITE_URL}/org/${b.organization.slug}` } }
      : {}),
    ...(b.services?.length
      ? { makesOffer: b.services.map((sv) => ({
          "@type": "Offer",
          itemOffered: { "@type": "Service", name: sv.title,
            ...(sv.description ? { description: sv.description } : {}) },
        })) }
      : {}),
    ...(ratings.length
      ? { aggregateRating: {
          "@type": "AggregateRating",
          ratingValue: (ratings.reduce((n, t) => n + (t.rating ?? 0), 0)
            / ratings.length).toFixed(1),
          reviewCount: ratings.length } }
      : {}),
  };
  const visible = new Map((b.sections ?? []).map((s) => [s.key, s.visible]));
  const order = (b.sections ?? []).map((s) => s.key);
  const show = (key: string, hasData: boolean) => visible.get(key) !== false && hasData;

  const sections: Record<string, React.ReactNode> = {
    about: show("about", Boolean(b.about)) && (
      <section key="about" id="about"><h2 className="text-2xl font-semibold">About</h2>
        <p className="mt-3 max-w-prose whitespace-pre-line leading-relaxed text-muted">{b.about}</p></section>),
    services: show("services", b.services?.length > 0) && (
      <section key="services" id="services"><h2 className="text-2xl font-semibold">Services</h2>
        <div className="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
          {b.services.map((s) => (
            <article key={s.id} className="rounded-xl border border-line bg-surface p-5">
              <h3 className="font-semibold">{s.title}</h3>
              {s.description && <p className="mt-2 text-sm leading-relaxed text-muted">{s.description}</p>}
              {s.priceText && <p className="mt-3 font-semibold text-[#007A74]">{s.priceText}</p>}
            </article>))}
        </div></section>),
    products: show("products", b.products?.length > 0) && (
      <section key="products" id="products"><h2 className="text-2xl font-semibold">Products</h2>
        <div className="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
          {b.products.map((p) => (
            <article key={p.id} className="overflow-hidden rounded-xl border border-line bg-surface">
              {safeImageUrl(p.imageUrl) && // eslint-disable-next-line @next/next/no-img-element
                <img src={safeImageUrl(p.imageUrl) ?? undefined} alt={p.name} width={800} height={352} decoding="async" className="h-44 w-full object-cover" loading="lazy" />}
              <div className="p-5"><h3 className="font-semibold">{p.name}</h3>
                {p.description && <p className="mt-2 text-sm leading-relaxed text-muted">{p.description}</p>}
                {price(p) && <p className="mt-3 text-lg font-bold text-[#007A74]">{price(p)}</p>}
              </div></article>))}
        </div></section>),
    gallery: show("gallery", b.gallery?.length > 0) && (
      <section key="gallery" id="gallery"><h2 className="text-2xl font-semibold">Gallery</h2>
        <div className="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
          {b.gallery.map((g) => (
            <figure key={g.id} className="overflow-hidden rounded-xl border border-line bg-surface">
              {/* eslint-disable-next-line @next/next/no-img-element */}
              {safeImageUrl(g.imageUrl) && <img src={safeImageUrl(g.imageUrl) ?? undefined} alt={g.caption ?? b.name} width={800} height={448} decoding="async" className="h-56 w-full object-cover" loading="lazy" />}
              {g.caption && <figcaption className="p-3 text-sm text-muted">{g.caption}</figcaption>}
            </figure>))}
        </div></section>),
    testimonials: show("testimonials", b.testimonials?.length > 0) && (
      <section key="testimonials" id="testimonials"><h2 className="text-2xl font-semibold">Testimonials</h2>
        <div className="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {b.testimonials.map((t) => (
            <blockquote key={t.id} className="rounded-xl border border-line bg-surface p-5">
              {t.rating != null && <p className="flex gap-0.5 text-amber-500" aria-label={`${t.rating} of 5 stars`}>
                {Array.from({ length: t.rating }).map((_, i) => <Star key={i} size={15} fill="currentColor" />)}</p>}
              <p className="mt-2 leading-relaxed">“{t.quote}”</p>
              <footer className="mt-3 text-sm text-muted">{t.author}{t.role ? ` · ${t.role}` : ""}</footer>
            </blockquote>))}
        </div></section>),
    hours: show("hours", Boolean(b.hours?.length)) && (
      <section key="hours" id="hours"><h2 className="flex items-center gap-2 text-2xl font-semibold">
        <Clock size={22} /> Business hours</h2>
        <dl className="mt-4 max-w-md space-y-2">
          {b.hours!.map((h, i) => (
            <div key={i} className="flex justify-between gap-4 border-b border-line pb-2 text-sm">
              <dt className="font-medium">{h.day}</dt><dd className="text-muted">{h.time}</dd></div>))}
        </dl></section>),
    map: show("map", Boolean(b.address || b.mapEmbedUrl)) && (
      <section key="map" id="map"><h2 className="flex items-center gap-2 text-2xl font-semibold">
        <MapPin size={22} /> Visit us</h2>
        {b.address && <p className="mt-3 max-w-prose text-muted">{b.address}</p>}
        {safeMapEmbedUrl(b.mapEmbedUrl) && <iframe title={`Map — ${b.name}`} src={safeMapEmbedUrl(b.mapEmbedUrl) ?? undefined} loading="lazy"
          sandbox="allow-scripts allow-same-origin allow-popups"
          className="mt-4 h-80 w-full rounded-xl border border-line" referrerPolicy="no-referrer-when-downgrade" />}
        {b.address && <a className="mt-3 inline-block text-sm font-medium text-[#007A74]"
          href={`https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(b.address)}`}
          target="_blank" rel="noreferrer">Open in Google Maps ↗</a>}
      </section>),
    enquiry: show("enquiry", true) && (
      <section key="enquiry" id="enquiry"><h2 className="text-2xl font-semibold">Send an enquiry</h2>
        <div className="mt-5"><EnquiryForm slug={b.slug} businessName={b.name} /></div></section>),
  };

  return (
    <main id="main-content" tabIndex={-1} className="min-h-screen w-full overflow-x-clip bg-bg text-ink">
      <script type="application/ld+json"
        dangerouslySetInnerHTML={{ __html: jsonLdScriptContent(jsonLd) }} />
      <AnalyticsBeacon pageType="BUSINESS" slug={b.slug} />
      <header className="sticky top-0 z-40 border-b border-line bg-bg/90 backdrop-blur">
        <div className="flex w-full items-center justify-between gap-4 px-6 py-4 lg:px-12">
          <span className="min-w-0 truncate text-lg font-bold">{b.name}</span>
          <div className="flex items-center gap-3">
            {b.phone && <a href={`tel:${b.phone}`} className="hidden items-center gap-1.5 text-sm sm:flex">
              <Phone size={15} /> {b.phone}</a>}
            <ThemeToggle />
            <a href="#enquiry" className="btn-primary px-4 py-2 text-sm">Enquire</a>
          </div>
        </div>
      </header>
      <div className="w-full px-6 py-12 lg:px-12">
        <p className="eyebrow">/b/{b.slug}</p>
        <h1 className="mt-3 break-words text-4xl font-bold tracking-tight sm:text-5xl">{b.name}</h1>
        {b.tagline && <p className="mt-4 max-w-prose text-lg leading-relaxed text-muted">{b.tagline}</p>}
        {b.organization?.slug && (
          <p className="mt-3 text-sm text-muted">
            Part of{" "}
            <a href={`/org/${b.organization.slug}`}
              className="font-medium text-[#007A74] hover:underline">
              {b.organization.name}</a>
          </p>)}
        <div className="mt-6 flex flex-wrap gap-3 text-sm">
          {b.whatsapp && <a href={`https://wa.me/${b.whatsapp.replace(/\D/g, "")}`} target="_blank" rel="noreferrer"
            className="inline-flex items-center gap-2 rounded-full bg-[#25D366] px-5 py-2.5 font-semibold text-white">
            <MessageCircle size={16} /> WhatsApp us</a>}
          {b.email && <a href={`mailto:${b.email}`}
            className="inline-flex items-center gap-2 rounded-full border border-line px-5 py-2.5 font-medium">
            <Mail size={16} /> {b.email}</a>}
          {b.phone && <a href={`tel:${b.phone}`}
            className="inline-flex items-center gap-2 rounded-full border border-line px-5 py-2.5 font-medium">
            <Phone size={16} /> {b.phone}</a>}
        </div>
      </div>
      <div className="w-full space-y-16 px-6 pb-20 lg:px-12">
        {(order.length ? order : Object.keys(sections)).map((k) => sections[k])}
      </div>
      <footer className="border-t border-line px-6 py-8 text-sm text-muted lg:px-12">
        {b.name} · Powered by {brand.name}
      </footer>
      {b.whatsapp && (
        <a href={`https://wa.me/${b.whatsapp.replace(/\D/g, "")}`} target="_blank" rel="noreferrer" aria-label="Chat on WhatsApp"
          className="fixed bottom-6 right-6 z-50 flex h-14 w-14 items-center justify-center rounded-full bg-[#25D366] text-white shadow-lg">
          <MessageCircle size={26} /></a>)}
    </main>
  );
}
