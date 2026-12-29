import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { ArrowLeft } from "lucide-react";
import { brand } from "@/lib/brand";
import { Markdown } from "@/components/markdown";
import { ThemeToggle } from "@/components/theme";
import {
  SITE_URL,
  fetchPublicArticle,
  truncate,
} from "@/lib/public-portfolio";
import { isNoindexUsername } from "@/lib/test-accounts";
import { jsonLdScriptContent, safeHttpUrl } from "@/lib/safe-url";

/**
 * Phase 8A — public article page at /u/{username}/articles/{slug},
 * mirroring the backend route GET /api/v1/public/u/{username}/
 * articles/{slug}. Read live (not from the published snapshot), so
 * publishing/unpublishing in Writing Studio applies immediately.
 * Draft/archived/private articles are 404 from the backend and render
 * notFound() here — indistinguishable from a missing article.
 * Content renders through the safe markdown renderer (no raw HTML).
 */

interface PageProps {
  params: Promise<{ username: string; slug: string }>;
}

export const revalidate = 30;

function formatDate(value: string | null | undefined): string | null {
  if (!value) return null;
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return null;
  return date.toLocaleDateString("en-US", {
    year: "numeric",
    month: "long",
    day: "numeric",
    timeZone: "UTC",
  });
}

export async function generateMetadata({ params }: PageProps): Promise<Metadata> {
  const { username, slug } = await params;
  let article = null;
  try {
    article = await fetchPublicArticle(username, slug);
  } catch {
    article = null;
  }
  if (!article) {
    return {
      title: "Article not found",
      description: "This article does not exist or is not published.",
      robots: { index: false, follow: false },
    };
  }
  const author = article.authorUsername || username;
  const title = `${article.title} — @${author} | ${brand.name}`;
  const description = truncate(
    article.summary?.trim() ||
      article.content?.replace(/[#>*`\-]/g, " ").trim() ||
      article.title,
    160,
  );
  const canonical = `/u/${encodeURIComponent(author)}/articles/${encodeURIComponent(article.slug)}`;
  const cover = safeHttpUrl(article.coverImageUrl);
  return {
    title: { absolute: title },
    description,
    authors: [{ name: `@${author}`, url: `/u/${encodeURIComponent(author)}` }],
    alternates: { canonical },
    robots: isNoindexUsername(author)
      ? { index: false, follow: false }
      : { index: true, follow: true },
    openGraph: {
      type: "article",
      title,
      description,
      url: canonical,
      siteName: brand.name,
      locale: "en_US",
      ...(article.publishedAt ? { publishedTime: article.publishedAt } : {}),
      ...(article.tags && article.tags.length > 0 ? { tags: article.tags } : {}),
      ...(cover ? { images: [{ url: cover, alt: article.title }] } : {}),
    },
    twitter: {
      card: cover ? "summary_large_image" : "summary",
      title,
      description,
      ...(cover ? { images: [cover] } : {}),
    },
  };
}

export default async function PublicArticlePage({ params }: PageProps) {
  const { username, slug } = await params;
  const article = await fetchPublicArticle(username, slug);
  if (!article) notFound();

  const author = article.authorUsername || username;
  const cover = safeHttpUrl(article.coverImageUrl);
  const published = formatDate(article.publishedAt);
  const meta = [
    published,
    article.readingTimeMinutes
      ? `${article.readingTimeMinutes} min read`
      : null,
  ]
    .filter(Boolean)
    .join(" · ");
  const tags = (article.tags ?? []).filter(Boolean);

  const articleJsonLd = {
    "@context": "https://schema.org",
    "@type": "Article",
    headline: article.title,
    ...(article.summary ? { description: truncate(article.summary, 200) } : {}),
    ...(cover ? { image: cover } : {}),
    ...(article.publishedAt ? { datePublished: article.publishedAt } : {}),
    ...(article.updatedAt ? { dateModified: article.updatedAt } : {}),
    author: {
      "@type": "Person",
      name: `@${author}`,
      url: `${SITE_URL}/u/${encodeURIComponent(author)}`,
    },
    mainEntityOfPage: `${SITE_URL}/u/${encodeURIComponent(author)}/articles/${encodeURIComponent(article.slug)}`,
  };

  return (
    <div className="public-shell min-h-screen font-sans">
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{ __html: jsonLdScriptContent(articleJsonLd) }}
      />
      <main
        id="main-content"
        tabIndex={-1}
        className="mx-auto w-full max-w-3xl animate-fade-up px-4 pb-20 pt-8 sm:px-6 sm:pt-12"
      >
        <div className="mb-8 flex flex-wrap items-center justify-between gap-3">
          <Link
            href={`/u/${encodeURIComponent(author)}#writing`}
            className="inline-flex items-center gap-1.5 rounded-full border border-line px-4 py-2 text-sm font-semibold text-ink transition hover:border-slate-500"
          >
            <ArrowLeft size={15} aria-hidden /> @{author}
          </Link>
          <ThemeToggle />
        </div>

        <article>
          {cover && (
            // eslint-disable-next-line @next/next/no-img-element
            <img
              src={cover}
              alt={`Cover image for ${article.title}`}
              width={1280}
              height={720}
              className="mb-8 aspect-video w-full rounded-xl border border-line object-cover"
            />
          )}
          <h1 className="text-3xl font-bold tracking-tight sm:text-4xl">
            {article.title}
          </h1>
          {article.summary && (
            <p className="mt-3 text-lg leading-relaxed text-muted">
              {article.summary}
            </p>
          )}
          {(meta || tags.length > 0) && (
            <div className="mt-5 flex flex-wrap items-center gap-x-3 gap-y-2 border-y border-line py-3">
              {meta && <p className="text-sm text-muted">{meta}</p>}
              {tags.length > 0 && (
                <ul className="flex flex-wrap gap-1.5" aria-label="Tags">
                  {tags.map((tag) => (
                    <li
                      key={tag}
                      className="rounded-full bg-accent/10 px-2.5 py-0.5 text-xs font-medium text-accent"
                    >
                      {tag}
                    </li>
                  ))}
                </ul>
              )}
            </div>
          )}
          {article.content?.trim() ? (
            <Markdown text={article.content} className="mt-8 text-base" />
          ) : (
            <p className="mt-8 text-muted">This article has no content yet.</p>
          )}
        </article>

        <p className="mt-14 break-words text-center text-xs text-faint">
          Written by{" "}
          <Link
            href={`/u/${encodeURIComponent(author)}`}
            className="transition hover:text-accent"
          >
            @{author}
          </Link>{" "}
          ·{" "}
          <a href="/" className="transition hover:text-accent">
            Powered by {brand.name}
          </a>
        </p>
      </main>
    </div>
  );
}
