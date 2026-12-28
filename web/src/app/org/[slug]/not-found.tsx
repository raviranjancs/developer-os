import Link from "next/link";
import { brand } from "@/lib/brand";

export default function OrganizationNotFound() {
  return (
    <main className="flex min-h-screen w-full items-center justify-center bg-bg px-5 text-ink">
      <div className="max-w-md text-center">
        <p className="eyebrow">{brand.name} organizations</p>
        <h1 className="mt-3 text-3xl font-bold tracking-tight">Organization not found</h1>
        <p className="mt-3 text-sm leading-relaxed text-muted">
          This organization does not exist, or it is private and only visible
          to its members.
        </p>
        <Link href="/" className="btn-primary mt-6 inline-block px-5 py-2.5">
          Back to {brand.name}
        </Link>
      </div>
    </main>
  );
}
