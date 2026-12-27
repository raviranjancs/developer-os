import type { Entitlement, TemplateDto } from "@/lib/api";
import { FALLBACK_TEMPLATES } from "@/lib/templates";

/**
 * Phase 6 billing display helpers. Money always comes from the server:
 * template `priceAmount` (major units) for catalogue labels, and
 * transaction/checkout `amountMinor` (minor units) for anything charged.
 * Nothing here computes a price.
 */

/** Format a server amount in minor units, e.g. (49900, "INR") -> "₹499". */
export function formatMinor(amountMinor: number, currency: string): string {
  try {
    return new Intl.NumberFormat("en-IN", {
      style: "currency",
      currency: currency || "INR",
      maximumFractionDigits: amountMinor % 100 === 0 ? 0 : 2,
    }).format(amountMinor / 100);
  } catch {
    return `${currency} ${(amountMinor / 100).toFixed(2)}`;
  }
}

/** "2026-12-27T…" -> "27 Dec 2026"; null/invalid -> null. */
export function formatDate(value: string | null | undefined): string | null {
  if (!value) return null;
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return null;
  return new Intl.DateTimeFormat("en-IN", {
    day: "numeric",
    month: "short",
    year: "numeric",
  }).format(date);
}

/** "ONE_TIME_PURCHASE" -> "One-time purchase"-ish label for badges/text. */
export function humanize(value: string | null | undefined): string {
  if (!value) return "—";
  return value
    .toLowerCase()
    .replace(/[_-]/g, " ")
    .replace(/\b\w/g, (c) => c.toUpperCase());
}

/** Plan display name: "pro-monthly" -> "Pro", anything else humanized. */
export function planLabel(planKey: string | null | undefined): string {
  if (!planKey) return "Free";
  return planKey.toLowerCase().startsWith("pro") ? "Pro" : humanize(planKey);
}

const SUCCESS_STATUSES = new Set([
  "ACTIVE",
  "PAID",
  "SUCCESS",
  "SUCCEEDED",
  "COMPLETED",
  "GRANTED",
]);
const PENDING_STATUSES = new Set([
  "PENDING",
  "CREATED",
  "PROCESSING",
  "INITIATED",
  "TRIALING",
  "PAST_DUE",
]);
const FAILED_STATUSES = new Set([
  "FAILED",
  "CANCELLED",
  "CANCELED",
  "EXPIRED",
  "REFUNDED",
  "REVOKED",
  "INACTIVE",
]);

export function isSuccessStatus(status: string | null | undefined): boolean {
  return SUCCESS_STATUSES.has((status ?? "").toUpperCase());
}

export function isPendingStatus(status: string | null | undefined): boolean {
  return PENDING_STATUSES.has((status ?? "").toUpperCase());
}

/** Badge classes for a billing status, matching the gallery's badge style. */
export function statusBadgeClass(status: string | null | undefined): string {
  const s = (status ?? "").toUpperCase();
  if (SUCCESS_STATUSES.has(s)) return "border-success/40 bg-success/10 text-success";
  if (PENDING_STATUSES.has(s)) return "border-accent/40 bg-accent-soft text-accent";
  if (FAILED_STATUSES.has(s)) return "border-danger/40 bg-danger/10 text-danger";
  return "";
}

/** An entitlement currently grants access (active and not past expiry). */
export function entitlementActive(entitlement: Entitlement): boolean {
  if (!isSuccessStatus(entitlement.status)) return false;
  if (!entitlement.expiresAt) return true;
  const expiry = new Date(entitlement.expiresAt).getTime();
  return Number.isNaN(expiry) || expiry > Date.now();
}

/** Template display name from a loaded catalogue, else the seeded one. */
export function templateName(
  templateKey: string | null | undefined,
  catalogue?: TemplateDto[] | null,
): string {
  if (!templateKey) return "—";
  const match =
    catalogue?.find((t) => t.key === templateKey) ??
    FALLBACK_TEMPLATES.find((t) => t.key === templateKey);
  return match?.name ?? humanize(templateKey);
}
