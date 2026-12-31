"use client";

/** Shared bits for global search surfaces (/search page + ⌘K palette). */
import {
  Briefcase,
  Building2,
  FileText,
  FolderKanban,
  LayoutGrid,
  PenLine,
  Search,
  User,
  type LucideIcon,
} from "lucide-react";
import { searchTypeLabel } from "@/lib/api";

const TYPE_ICONS: Record<string, LucideIcon> = {
  PEOPLE: User,
  ORGANIZATIONS: Building2,
  BUSINESSES: Briefcase,
  PROJECTS: FolderKanban,
  POSTS: PenLine,
  ARTICLES: FileText,
  USER: User,
  PROFILE: User,
  PORTFOLIO: LayoutGrid,
  BUSINESS: Briefcase,
  ORGANIZATION: Building2,
  ORG: Building2,
  POST: PenLine,
  PROJECT: FolderKanban,
  ARTICLE: FileText,
};

export function SearchTypeIcon({ type, size = 17 }: { type: string; size?: number }) {
  const Icon = TYPE_ICONS[type.trim().toUpperCase()] ?? Search;
  return <Icon size={size} aria-hidden className="shrink-0" />;
}

export function SearchTypeBadge({ type }: { type: string }) {
  return (
    <span className="shrink-0 rounded-full border border-line bg-raised px-2 py-0.5 font-mono text-[10px] font-semibold uppercase tracking-wider text-muted">
      {searchTypeLabel(type)}
    </span>
  );
}
