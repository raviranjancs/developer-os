import type { Metadata } from "next";
import { Suspense } from "react";
import { brand } from "@/lib/brand";
import { SiteFooter, SiteHeader, Spinner } from "@/components/ui";
import { SearchClient } from "./search-client";

export const metadata: Metadata = {
  title: "Search",
  description: `Search people, portfolios, businesses, organizations, posts, projects and articles on ${brand.name}.`,
  alternates: { canonical: "/search" },
};

export default function SearchPage() {
  return (
    <div className="flex min-h-screen flex-col bg-bg text-ink">
      <SiteHeader />
      <main id="main-content" tabIndex={-1} className="flex-1">
        <Suspense
          fallback={
            <div className="mx-auto w-full max-w-3xl px-5 py-14">
              <Spinner label="Loading search…" />
            </div>
          }
        >
          <SearchClient />
        </Suspense>
      </main>
      <SiteFooter />
    </div>
  );
}
