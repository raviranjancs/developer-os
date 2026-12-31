/**
 * VEYRA Phase 5 service payloads — pure normalizers for the search,
 * notification-preferences, entitlements and analytics-beacon APIs.
 *
 * The assumed backend contracts are:
 *   GET  /api/v1/public/search?q&type&page&size
 *        -> data { items: [{ type, id, title, subtitle, url }], page, size, total }
 *   GET  /api/v1/public/search/suggestions?q
 *   GET|PUT /api/v1/me/notification-preferences
 *   POST /api/v1/public/analytics/beacon
 *   GET  /api/v1/me/entitlements
 *
 * Only the search page shape is fully specified, so the other
 * normalizers accept the plausible variants (bare arrays, wrapper
 * objects, alternate field names) and degrade to empty/default
 * instead of crashing — the same defensive pattern as analytics and
 * business normalization. Nothing here invents data: unknown fields
 * are dropped, missing numbers stay absent.
 */

const isRecord = (v: unknown): v is Record<string, unknown> =>
  typeof v === "object" && v !== null && !Array.isArray(v);

const str = (v: unknown): string =>
  typeof v === "string" ? v.trim() : v == null ? "" : String(v).trim();

const num = (v: unknown): number | undefined => {
  const n = typeof v === "number" ? v : Number(v);
  return Number.isFinite(n) && n >= 0 ? n : undefined;
};

/** "emailNotifications" / "EMAIL_NOTIFICATIONS" -> "Email notifications". */
export function humanizeKey(key: string): string {
  const words = key
    .replace(/([a-z0-9])([A-Z])/g, "$1 $2")
    .replace(/[_-]+/g, " ")
    .trim()
    .toLowerCase();
  return words ? words.charAt(0).toUpperCase() + words.slice(1) : key;
}

/* ---------------------------------------------------------- public search */

export interface SearchResultItem {
  type: string;
  id: string;
  title: string;
  subtitle: string;
  description: string;
  /** Safe image URL (internal path or http(s)); "" when none. */
  imageUrl: string;
  /** Safe href (internal path or http(s)); "" when the API gave none. */
  url: string;
}

export interface SearchPage {
  items: SearchResultItem[];
  page: number;
  size: number;
  total: number;
  totalPages: number;
}

/** Filter chips for /search; "" means no type filter is sent. */
export const SEARCH_FILTERS: { value: string; label: string }[] = [
  { value: "", label: "All" },
  { value: "PEOPLE", label: "People" },
  { value: "ORGANIZATIONS", label: "Organizations" },
  { value: "BUSINESSES", label: "Businesses" },
  { value: "PROJECTS", label: "Projects" },
  { value: "POSTS", label: "Posts" },
  { value: "ARTICLES", label: "Articles" },
];

const TYPE_LABELS: Record<string, string> = {
  PEOPLE: "Person",
  ORGANIZATIONS: "Organization",
  BUSINESSES: "Business",
  PROJECTS: "Project",
  POSTS: "Post",
  ARTICLES: "Article",
  USER: "Person",
  PROFILE: "Person",
  PORTFOLIO: "Portfolio",
  BUSINESS: "Business",
  ORGANIZATION: "Organization",
  ORG: "Organization",
  POST: "Post",
  PROJECT: "Project",
  ARTICLE: "Article",
};

export function searchTypeLabel(type: string): string {
  return TYPE_LABELS[type.trim().toUpperCase()] ?? humanizeKey(type || "Result");
}

/**
 * Only same-site paths and http(s) URLs may become links — a search
 * payload must never smuggle a javascript: href into the page.
 */
export function safeSearchUrl(url: unknown): string {
  const value = str(url);
  if (!value) return "";
  if (value.startsWith("/") && !value.startsWith("//")) return value;
  if (/^https?:\/\//i.test(value)) return value;
  return "";
}

function normalizeSearchItem(raw: unknown): SearchResultItem | null {
  if (!isRecord(raw)) return null;
  const title = str(raw.title) || str(raw.name) || str(raw.label);
  if (!title) return null;
  return {
    type: str(raw.type) || "RESULT",
    id: str(raw.id),
    title,
    subtitle: str(raw.subtitle) || str(raw.headline),
    description: str(raw.description),
    imageUrl: safeSearchUrl(raw.imageUrl) || safeSearchUrl(raw.avatarUrl),
    url: safeSearchUrl(raw.url) || safeSearchUrl(raw.href) || safeSearchUrl(raw.path),
  };
}

export function normalizeSearchPage(
  raw: unknown,
  fallback: { page: number; size: number },
): SearchPage {
  const body = isRecord(raw) ? raw : {};
  const rawItems = Array.isArray(raw)
    ? raw
    : Array.isArray(body.items)
      ? body.items
      : Array.isArray(body.content)
        ? body.content
        : Array.isArray(body.results)
          ? body.results
          : [];
  const items = rawItems
    .map(normalizeSearchItem)
    .filter((item): item is SearchResultItem => item !== null);
  const size = num(body.size) ?? num(body.pageSize) ?? fallback.size;
  const page = num(body.page) ?? num(body.pageNumber) ?? fallback.page;
  const total =
    num(body.total) ?? num(body.totalElements) ?? num(body.totalCount) ?? items.length;
  const totalPages =
    num(body.totalPages) ?? (size > 0 ? Math.max(1, Math.ceil(total / size)) : 1);
  return { items, page, size, total, totalPages };
}

/** Suggestions: string list, object list, or a wrapper around either. */
export function normalizeSuggestions(raw: unknown): string[] {
  const list = Array.isArray(raw)
    ? raw
    : isRecord(raw)
      ? [raw.items, raw.suggestions, raw.results].find(Array.isArray) ?? []
      : [];
  const seen = new Set<string>();
  const out: string[] = [];
  for (const entry of list as unknown[]) {
    const value = isRecord(entry)
      ? str(entry.title) || str(entry.label) || str(entry.text) ||
        str(entry.value) || str(entry.query) || str(entry.name)
      : str(entry);
    const key = value.toLowerCase();
    if (value && !seen.has(key)) {
      seen.add(key);
      out.push(value);
    }
  }
  return out.slice(0, 8);
}

/* ------------------------------------------------- notification preferences */

/**
 * The preferences payload is treated as an opaque record: the UI
 * renders a toggle for every boolean leaf (top level, one nested
 * level, or per-row in an array form) and PUTs the whole record back
 * with only the toggled leaves changed, so fields the frontend does
 * not know about round-trip untouched.
 */
export type NotificationPreferences = Record<string, unknown>;

export interface PreferenceToggle {
  /** Path into the payload, e.g. ["emailNotifications"] or ["channels","email"]. */
  path: (string | number)[];
  label: string;
  description?: string;
  group?: string;
  value: boolean;
}

const PREFERENCE_DESCRIPTIONS: Record<string, string> = {
  emailnotifications: "Send notifications to your email address.",
  emailenabled: "Send notifications to your email address.",
  email: "Send notifications to your email address.",
  inappnotifications: "Show notifications in the dashboard bell.",
  inappenabled: "Show notifications in the dashboard bell.",
  inapp: "Show notifications in the dashboard bell.",
  pushnotifications: "Push notifications on supported devices.",
  pushenabled: "Push notifications on supported devices.",
  push: "Push notifications on supported devices.",
  marketingemails: "Occasional product and marketing emails.",
  marketing: "Occasional product and marketing emails.",
  productupdates: "News about new features and changes.",
  weeklydigest: "A weekly summary of activity on your pages.",
  mentions: "When someone mentions you.",
  follows: "When someone follows you.",
  comments: "When someone comments on your posts.",
  enquiries: "When a visitor sends an enquiry or contact message.",
  inquiries: "When a visitor sends an enquiry or contact message.",
  organizationinvites: "When you are invited to an organization.",
  securityalerts: "Important account and security alerts.",
};

const descriptionFor = (key: string): string | undefined =>
  PREFERENCE_DESCRIPTIONS[key.replace(/[^a-z]/gi, "").toLowerCase()];

const SKIP_KEYS = new Set([
  "id", "userid", "createdat", "updatedat", "version",
  // Server state, not a user preference: shown as a notice instead.
  "emaildeliveryconfigured",
]);

const CATEGORY_DESCRIPTIONS: Record<string, string> = {
  CONTACT: "Contact-form messages and business enquiries.",
  ORGANIZATION: "Organization invites and membership changes.",
  PUBLISH: "Publishing and public-page updates.",
  ACCOUNT: "Account, username and security notices.",
  SOCIAL: "Follows, comments and mentions.",
  BILLING: "Subscription, payment and entitlement notices.",
  SYSTEM: "Platform and system notices.",
};

const CHANNEL_LABELS: Record<string, string> = {
  inAppEnabled: "In-app",
  emailEnabled: "Email",
  enabled: "",
};

/** Shown (unsaved) when the backend has no preferences stored yet. */
export const DEFAULT_NOTIFICATION_PREFERENCES: NotificationPreferences = {
  preferences: Object.keys(CATEGORY_DESCRIPTIONS).map((category) => ({
    category,
    inAppEnabled: true,
    emailEnabled: true,
  })),
};

export function normalizeNotificationPreferences(
  raw: unknown,
): NotificationPreferences {
  if (Array.isArray(raw)) return { preferences: raw };
  if (!isRecord(raw)) return { ...DEFAULT_NOTIFICATION_PREFERENCES };
  const inner = isRecord(raw.preferences) || Array.isArray(raw.preferences)
    ? raw
    : raw;
  if (collectPreferenceToggles(inner).length === 0) {
    // Empty/unknown payload: offer the defaults rather than a blank form.
    return { ...DEFAULT_NOTIFICATION_PREFERENCES };
  }
  return inner;
}

export function collectPreferenceToggles(
  prefs: NotificationPreferences,
): PreferenceToggle[] {
  const toggles: PreferenceToggle[] = [];

  const walkObject = (
    obj: Record<string, unknown>,
    prefix: (string | number)[],
    group?: string,
  ) => {
    for (const [key, value] of Object.entries(obj)) {
      if (SKIP_KEYS.has(key.replace(/[^a-z]/gi, "").toLowerCase())) continue;
      if (typeof value === "boolean") {
        toggles.push({
          path: [...prefix, key],
          label: humanizeKey(key),
          description: descriptionFor(key),
          group,
          value,
        });
      } else if (isRecord(value) && prefix.length === 0) {
        walkObject(value, [key], humanizeKey(key));
      } else if (Array.isArray(value) && prefix.length === 0) {
        value.forEach((row, index) => {
          if (!isRecord(row)) return;
          const category = str(row.category);
          const rowLabel =
            str(row.label) || str(row.name) ||
            humanizeKey(str(row.key) || category || str(row.type) || `Item ${index + 1}`);
          for (const [rowKey, rowValue] of Object.entries(row)) {
            if (typeof rowValue !== "boolean") continue;
            const channel = CHANNEL_LABELS[rowKey] ?? humanizeKey(rowKey);
            toggles.push({
              path: [key, index, rowKey],
              label: channel ? `${rowLabel} — ${channel}` : rowLabel,
              description:
                str(row.description) ||
                CATEGORY_DESCRIPTIONS[category.toUpperCase()] ||
                descriptionFor(rowKey),
              group: key === "preferences" ? undefined : humanizeKey(key),
              value: rowValue,
            });
          }
        });
      }
    }
  };

  walkObject(prefs, []);
  return toggles;
}

/** Immutable set of one toggle leaf; everything else is preserved. */
export function setPreferenceValue(
  prefs: NotificationPreferences,
  path: (string | number)[],
  value: boolean,
): NotificationPreferences {
  const clone = JSON.parse(JSON.stringify(prefs)) as Record<string, unknown>;
  let node: unknown = clone;
  for (const segment of path.slice(0, -1)) {
    node = (node as Record<string | number, unknown>)[segment];
    if (node == null || typeof node !== "object") return prefs;
  }
  (node as Record<string | number, unknown>)[path[path.length - 1]] = value;
  return clone;
}

/* ------------------------------------------------------------- entitlements */

export interface FeatureEntitlement {
  key: string;
  label: string;
  description?: string;
  source?: string;
  status?: string;
  grantedAt?: string;
  expiresAt?: string;
  limit?: number;
  used?: number;
  remaining?: number;
}

export interface EntitlementsSummary {
  plan?: string;
  items: FeatureEntitlement[];
}

function normalizeEntitlement(raw: unknown): FeatureEntitlement | null {
  if (!isRecord(raw)) return null;
  const key =
    str(raw.key) || str(raw.feature) || str(raw.templateKey) ||
    str(raw.planKey) || str(raw.name) || str(raw.id);
  const label =
    str(raw.label) || str(raw.title) || str(raw.displayName) ||
    (key ? humanizeKey(key) : "");
  if (!label) return null;
  const limit = num(raw.limit) ?? num(raw.max) ?? num(raw.quota) ?? num(raw.allowance);
  const used = num(raw.used) ?? num(raw.usage) ?? num(raw.consumed);
  const remaining =
    num(raw.remaining) ??
    (limit !== undefined && used !== undefined ? Math.max(0, limit - used) : undefined);
  return {
    key: key || label,
    label,
    description: str(raw.description) || undefined,
    source: str(raw.source) || undefined,
    status:
      str(raw.status) ||
      (typeof raw.enabled === "boolean"
        ? raw.enabled
          ? "ACTIVE"
          : "INACTIVE"
        : undefined),
    grantedAt: str(raw.grantedAt) || str(raw.createdAt) || undefined,
    expiresAt: str(raw.expiresAt) || str(raw.currentPeriodEnd) || undefined,
    limit,
    used,
    remaining,
  };
}

export function normalizeEntitlements(raw: unknown): EntitlementsSummary {
  if (Array.isArray(raw)) {
    return {
      items: raw
        .map(normalizeEntitlement)
        .filter((e): e is FeatureEntitlement => e !== null),
    };
  }
  if (!isRecord(raw)) return { items: [] };

  const plan =
    str(raw.plan) || str(raw.planKey) || str(raw.planName) || undefined;
  const list = [raw.entitlements, raw.features, raw.items].find(Array.isArray);
  const items = (list ?? [])
    .map(normalizeEntitlement)
    .filter((e): e is FeatureEntitlement => e !== null);

  // { limits: { portfolios, aiDaily, aiMonthly }, usage: {...} } form.
  if (isRecord(raw.limits)) {
    const LIMIT_LABELS: Record<string, string> = {
      portfolios: "Portfolios",
      aiDaily: "AI generations / day",
      aiMonthly: "AI generations / month",
      orgMembers: "Organization members",
      businessProducts: "Business products",
    };
    const usage = isRecord(raw.usage) ? raw.usage : {};
    for (const [key, value] of Object.entries(raw.limits)) {
      const entry = isRecord(value)
        ? normalizeEntitlement({ key, ...value })
        : normalizeEntitlement({ key, limit: value });
      if (!entry || items.some((e) => e.key === entry.key)) continue;
      entry.label = LIMIT_LABELS[key] ?? entry.label;
      // Portfolio usage is the one usage figure the API reports.
      if (key === "portfolios") {
        entry.used = num(usage.portfolios) ?? entry.used;
        entry.remaining =
          num(usage.portfoliosRemaining) ??
          (entry.limit !== undefined && entry.used !== undefined
            ? Math.max(0, entry.limit - entry.used)
            : entry.remaining);
      }
      items.push(entry);
    }
  }
  // { templateEntitlements: [{ templateKey, source, expiresAt }] } form.
  if (Array.isArray(raw.templateEntitlements)) {
    for (const rawEntry of raw.templateEntitlements) {
      const entry = normalizeEntitlement(rawEntry);
      if (!entry) continue;
      entry.key = `template:${entry.key}`;
      entry.label = `${entry.label} template`;
      entry.status = entry.status ?? "ACTIVE";
      if (!items.some((e) => e.key === entry.key)) items.push(entry);
    }
  }
  // Boolean feature map form: { premium: true, aiStudio: false }.
  if (items.length === 0) {
    for (const [key, value] of Object.entries(raw)) {
      if (typeof value !== "boolean") continue;
      items.push({
        key,
        label: humanizeKey(key),
        status: value ? "ACTIVE" : "INACTIVE",
      });
    }
  }
  return { plan, items };
}

/* --------------------------------------------------------- analytics beacon */

export interface AnalyticsBeaconPayload {
  eventType: "PAGE_VIEW" | "PROFILE_VIEW";
  /** Site path being viewed (query/fragment never sent). */
  pageSlug: string;
  /** Public portfolio owner, for /u pages. */
  username?: string;
  /** Referrer origin+path; the backend strips anything more. */
  referrer?: string;
}
