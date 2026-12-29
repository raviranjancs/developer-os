/**
 * ${brand.name} API layer — every backend field name lives in this file so the
 * contract can be reconciled in one place.
 *
 * Token storage tradeoff: the access token is kept only in memory (gone on
 * reload, not readable by other tabs/scripts via storage), while the refresh
 * token is kept in localStorage so a session survives reloads. localStorage
 * is readable by any script running on this origin, so XSS would expose the
 * refresh token; the backend rotates refresh tokens on every use, which
 * limits replay. The stronger option — an httpOnly, SameSite cookie set by
 * the backend — needs backend support and is the planned upgrade.
 */

import { normalizeBusiness } from "./business";
import {
  normalizeEntitlements,
  normalizeNotificationPreferences,
  normalizeSearchPage,
  normalizeSuggestions,
  type AnalyticsBeaconPayload,
  type EntitlementsSummary,
  type NotificationPreferences,
  type SearchPage,
} from "./services";
import { brand } from "@/lib/brand";
import {
  PORTFOLIO_ID_HEADER,
  getActivePortfolioId,
  isPortfolioContentPath,
} from "./active-portfolio";
import {
  normalizeResumePreferences,
  type ResumePreferences,
} from "./resume-preferences";

export {
  DEFAULT_RESUME_ORDER,
  DEFAULT_RESUME_PREFERENCES,
  RESUME_SECTION_KEYS,
  normalizeResumePreferences,
  type ResumePreferences,
  type ResumeSectionKey,
  type ResumeTemplate,
} from "./resume-preferences";

export {
  ACTIVE_PORTFOLIO_EVENT,
  ACTIVE_PORTFOLIO_KEY,
  clearActivePortfolioId,
  getActivePortfolioId,
  isLockedPortfolio,
  isReservedPortfolioSlug,
  setActivePortfolioId,
} from "./active-portfolio";

export const API_BASE =
  process.env.NEXT_PUBLIC_API_BASE_URL?.replace(/\/$/, "") ?? "http://localhost:8080";

const REFRESH_KEY = "shilp_refresh_token";

/* ------------------------------------------------------------------ types */

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType?: string;
  username: string;
  email: string;
  roles: string[];
  userId?: number | string;
  principalType?: string;
  emailVerified?: boolean;
}

export interface Me {
  username: string;
  email: string;
  displayName?: string | null;
  roles: string[];
  emailVerified: boolean;
  profileCompletionPercent: number;
  counts: {
    projects: number;
    experiences: number;
    education: number;
    skills: number;
    achievements: number;
    certifications: number;
    socialLinks: number;
    /** Phase 10 module counts; absent on older backends. */
    articles?: number;
    labExperiments?: number;
    research?: number;
    dsaProblems?: number;
    stories?: number;
  };
}

export interface Profile {
  id?: number | string;
  username?: string;
  fullName?: string;
  headline?: string;
  bio?: string;
  avatarUrl?: string;
  location?: string;
  /** Public contact email; only exposed publicly when emailPublic is true. */
  email?: string | null;
  emailPublic?: boolean;
  availableForHire?: boolean;
  currentFocus?: string;
  resumeUrl?: string;
  /** VEYRA Phase 2 cover banner (http(s) URL; blank clears it). */
  coverImageUrl?: string | null;
  /** VEYRA Phase 2: PRIVATE hides the public page behind 404. */
  profileVisibility?: "PUBLIC" | "PRIVATE";
}

export interface Project {
  id?: number | string;
  slug?: string;
  title: string;
  shortSummary?: string;
  fullDescription?: string;
  category?: string;
  featuredImageUrl?: string;
  liveDemoUrl?: string;
  githubRepoUrl?: string;
  status?: string;
  featured?: boolean;
  displayOrder?: number;
}

/** Generic owner-scoped entity (experience, education, skill, …). */
export type Entity = { id?: number | string } & Record<string, unknown>;

/* ------------------------------------------------------------- token store */

let accessToken: string | null = null;
let refreshPromise: Promise<AuthResponse | null> | null = null;
let onUnauthorized: (() => void) | null = null;

export function setAccessToken(token: string | null) {
  accessToken = token;
}
export function getAccessToken() {
  return accessToken;
}
export function setOnUnauthorized(fn: (() => void) | null) {
  onUnauthorized = fn;
}
export function getRefreshToken(): string | null {
  try {
    return window.localStorage.getItem(REFRESH_KEY);
  } catch {
    return null;
  }
}
export function storeSession(auth: AuthResponse) {
  accessToken = auth.accessToken;
  try {
    window.localStorage.setItem(REFRESH_KEY, auth.refreshToken);
  } catch {
    /* storage unavailable — session lasts until reload */
  }
}
export function clearSession() {
  accessToken = null;
  try {
    window.localStorage.removeItem(REFRESH_KEY);
  } catch {
    /* ignore */
  }
}

/* ------------------------------------------------------------------ fetch */

interface Envelope<T> {
  success: boolean;
  message?: string;
  /** Machine-readable error code, e.g. TEMPLATE_ENTITLEMENT_REQUIRED. */
  code?: string;
  data: T;
  timestamp?: string;
}

export class ApiError extends Error {
  status: number;
  code?: string;
  constructor(message: string, status: number, code?: string) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

async function rawFetch<T>(path: string, init: RequestInit): Promise<T> {
  // Multi-portfolio content: /me content requests carry the active
  // portfolio id (absent = the backend edits the default portfolio).
  // Portfolios/billing/auth/business/social/org requests never do —
  // see isPortfolioContentPath. An explicit caller header wins.
  const headers = new Headers(init.headers);
  // FormData bodies (avatar upload) must let the browser set the
  // multipart Content-Type with its boundary.
  if (!(init.body instanceof FormData) && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  if (accessToken && !headers.has("Authorization")) {
    headers.set("Authorization", `Bearer ${accessToken}`);
  }
  if (!headers.has(PORTFOLIO_ID_HEADER) && isPortfolioContentPath(path)) {
    const activePortfolioId = getActivePortfolioId();
    if (activePortfolioId) headers.set(PORTFOLIO_ID_HEADER, activePortfolioId);
  }
  let res: Response;
  try {
    res = await fetch(`${API_BASE}${path}`, { ...init, headers });
  } catch {
    throw new ApiError(`Could not reach the ${brand.name} API. Is the backend running?`, 0);
  }
  const body = (await res.json().catch(() => null)) as Envelope<T> | null;
  if (!res.ok || (body && body.success === false)) {
    throw new ApiError(body?.message || `Request failed (${res.status}).`, res.status, body?.code);
  }
  // Tolerate both the standard envelope and a bare payload.
  // The backend omits null fields (@JsonInclude NON_NULL), so a
  // successful "nothing here yet" response has success/message/
  // timestamp but NO data key — that means null, not the envelope
  // itself (returning the envelope crashed /dashboard/business).
  if (body && typeof body === "object" && "success" in body && !("data" in body)) {
    return null as T;
  }
  return (body && "data" in body ? body.data : body) as T;
}

/** Exchange the stored refresh token for a fresh (rotated) session. */
export function refreshSession(): Promise<AuthResponse | null> {
  if (refreshPromise) return refreshPromise;
  const refreshToken = getRefreshToken();
  if (!refreshToken) return Promise.resolve(null);
  refreshPromise = rawFetch<AuthResponse>("/api/v1/auth/refresh", {
    method: "POST",
    body: JSON.stringify({ refreshToken }),
  })
    .then((auth) => {
      if (auth?.accessToken) storeSession(auth);
      return auth ?? null;
    })
    .catch(() => {
      clearSession();
      return null;
    })
    .finally(() => {
      refreshPromise = null;
    });
  return refreshPromise;
}

/**
 * Authenticated fetch. On 401 it tries one refresh-token rotation and
 * retries; if that fails it clears the session and notifies the auth
 * provider (which redirects to /login).
 */
export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  try {
    return await rawFetch<T>(path, init);
  } catch (err) {
    const isAuthCall = path.startsWith("/api/v1/auth/");
    if (err instanceof ApiError && err.status === 401 && !isAuthCall) {
      const auth = await refreshSession();
      if (auth?.accessToken) return rawFetch<T>(path, init);
      clearSession();
      onUnauthorized?.();
    }
    throw err;
  }
}

const json = (method: string, body?: unknown): RequestInit => ({
  method,
  ...(body !== undefined ? { body: JSON.stringify(body) } : {}),
});

/* ------------------------------------------------------------------- auth */

export const authApi = {
  register: (body: { username: string; email: string; password: string; displayName: string }) =>
    apiFetch<AuthResponse | { message?: string }>("/api/v1/auth/register", json("POST", body)),
  login: (body: { username: string; password: string }) =>
    apiFetch<AuthResponse>("/api/v1/auth/login", json("POST", body)),
  logout: (refreshToken: string | null) =>
    apiFetch<unknown>("/api/v1/auth/logout", json("POST", { refreshToken })).catch(() => undefined),
  verifyEmail: (token: string) =>
    apiFetch<unknown>("/api/v1/auth/verify-email", json("POST", { token })),
  forgotPassword: (email: string) =>
    apiFetch<unknown>("/api/v1/auth/forgot-password", json("POST", { email })),
  resetPassword: (token: string, newPassword: string) =>
    apiFetch<unknown>("/api/v1/auth/reset-password", json("POST", { token, newPassword })),
  changePassword: (currentPassword: string, newPassword: string) =>
    apiFetch<unknown>("/api/v1/auth/change-password", json("POST", { currentPassword, newPassword })),
};

/* --------------------------------------------------------------------- me */

export const meApi = {
  get: () => apiFetch<Me>("/api/v1/me"),
  patch: (displayName: string) => apiFetch<Me>("/api/v1/me", json("PATCH", { displayName })),
  getProfile: () => apiFetch<Profile>("/api/v1/me/profile"),
  putProfile: (profile: Partial<Profile>) =>
    apiFetch<Profile>("/api/v1/me/profile", json("PUT", profile)),
  /** Multipart profile-picture upload; returns the updated profile. */
  uploadAvatar: (file: File) => {
    const body = new FormData();
    body.append("file", file);
    return apiFetch<Profile>("/api/v1/me/profile/avatar", { method: "POST", body });
  },
  deleteAvatar: () => apiFetch<Profile>("/api/v1/me/profile/avatar", json("DELETE")),
};

/** Phase 13: account identity (username + email verification). */
export interface UsernameChangeResult {
  username: string;
  previousUsername?: string;
  publicUrl?: string;
  notice?: string;
}

export interface ResendVerificationResult {
  emailVerified?: boolean;
  verificationSent?: boolean;
  notice?: string;
}

export const accountApi = {
  resendVerification: () =>
    apiFetch<ResendVerificationResult>(
      "/api/v1/me/account/resend-verification",
      json("POST"),
    ),
  changeUsername: (username: string) =>
    apiFetch<UsernameChangeResult>("/api/v1/me/account/username", json("PUT", { username })),
};

/** CRUD for owner-scoped collections under /api/v1/me/*. */
export function collectionApi<T extends Entity>(segment: string) {
  const base = `/api/v1/me/${segment}`;
  return {
    list: () => apiFetch<T[]>(base),
    create: (body: Record<string, unknown>) => apiFetch<T>(base, json("POST", body)),
    update: (id: number | string, body: Record<string, unknown>) =>
      apiFetch<T>(`${base}/${id}`, json("PUT", body)),
    remove: (id: number | string) => apiFetch<unknown>(`${base}/${id}`, json("DELETE")),
  };
}

export const projectsApi = collectionApi<Project & Entity>("projects");

/** Phase 13 legacy Project Editor sub-resources. */
export interface ProjectSubresource extends Entity {
  title?: string;
  description?: string | null;
  status?: string | null;
  releaseSummary?: string | null;
  [key: string]: unknown;
}

export const projectSubresourcesApi = {
  list: (projectId: string, kind: string) =>
    apiFetch<ProjectSubresource[]>(`/api/v1/me/projects/${projectId}/${kind}`),
  create: (projectId: string, kind: string, body: Record<string, unknown>) =>
    apiFetch<ProjectSubresource>(`/api/v1/me/projects/${projectId}/${kind}`, json("POST", body)),
  update: (projectId: string, kind: string, id: string, body: Record<string, unknown>) =>
    apiFetch<ProjectSubresource>(`/api/v1/me/projects/${projectId}/${kind}/${id}`, json("PUT", body)),
  remove: (projectId: string, kind: string, id: string) =>
    apiFetch<unknown>(`/api/v1/me/projects/${projectId}/${kind}/${id}`, json("DELETE")),
};
export const experiencesApi = collectionApi<Entity>("experiences");
export const educationApi = collectionApi<Entity>("education");
export const skillsApi = collectionApi<Entity>("skills");
export const achievementsApi = collectionApi<Entity>("achievements");
export const certificationsApi = collectionApi<Entity>("certifications");
export const socialLinksApi = collectionApi<Entity>("social-links");

/* --------------------------------------- Phase 10: modules + integrations */

/**
 * Owner-scoped module entities (Writing, Lab, Research, DSA, Stories).
 * Field names follow the Phase 10 backend contract exactly; nullable
 * fields come back as null, so everything except identity/title is
 * optional here and forms only send filled fields (see compact()).
 */

export type ArticleStatus = "DRAFT" | "PUBLISHED" | "ARCHIVED";
export interface Article extends Entity {
  slug?: string | null;
  title: string;
  summary?: string | null;
  content?: string | null;
  coverImageUrl?: string | null;
  status?: ArticleStatus | string;
  publishedAt?: string | null;
  readingTimeMinutes?: number | null;
  /** Phase 8A: tag display names (max 10, each max 50 chars). */
  tags?: string[] | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

/**
 * Phase 8A article write payload. PUT is a full replacement: send
 * null for cleared optional fields. `tags: []` clears tags (null
 * would leave them unchanged server-side). Slug blank/null =
 * auto-generated from the title.
 */
export interface ArticleInput {
  title: string;
  slug?: string | null;
  summary?: string | null;
  content?: string | null;
  coverImageUrl?: string | null;
  status: ArticleStatus;
  tags: string[];
  readingTimeMinutes: number;
}

export type LabStatus = "ACTIVE" | "COMPLETED" | "SHELVED";
export interface LabExperiment extends Entity {
  slug?: string | null;
  title: string;
  objective?: string | null;
  description?: string | null;
  technologies?: string | null;
  status?: LabStatus | string;
  /** 0–100. */
  progress?: number | null;
  results?: string | null;
  githubUrl?: string | null;
  demoUrl?: string | null;
  lessonsLearned?: string | null;
  conductedAt?: string | null;
}

export type ResearchStatus = "IN_PROGRESS" | "SUBMITTED" | "PUBLISHED" | "ARCHIVED";
export interface ResearchEntry extends Entity {
  slug?: string | null;
  title: string;
  abstractText?: string | null;
  authors?: string | null;
  status?: ResearchStatus | string;
  publication?: string | null;
  doi?: string | null;
  pdfUrl?: string | null;
  githubUrl?: string | null;
  methodology?: string | null;
  results?: string | null;
  publishedDate?: string | null;
}

export interface DsaProblem extends Entity {
  platform?: string | null;
  externalId?: string | null;
  title: string;
  slug?: string | null;
  difficulty?: string | null;
  problemUrl?: string | null;
}

export interface DsaNote extends Entity {
  problemId?: number | string | null;
  pattern?: string | null;
  timeComplexity?: string | null;
  spaceComplexity?: string | null;
  solutionCode?: string | null;
  explanation?: string | null;
}

export interface ContributionStory extends Entity {
  repository?: string | null;
  title: string;
  whatIContributed?: string | null;
  whyIContributed?: string | null;
  problem?: string | null;
  whatILearned?: string | null;
  impact?: string | null;
  technologies?: string | null;
  contributionDate?: string | null;
  prUrl?: string | null;
  issueUrl?: string | null;
}

export const articlesApi = {
  list: () => apiFetch<Article[]>("/api/v1/me/articles"),
  get: (id: number | string) =>
    apiFetch<Article>(`/api/v1/me/articles/${encodeURIComponent(id)}`),
  create: (body: ArticleInput) =>
    apiFetch<Article>("/api/v1/me/articles", json("POST", body)),
  update: (id: number | string, body: ArticleInput) =>
    apiFetch<Article>(`/api/v1/me/articles/${encodeURIComponent(id)}`, json("PUT", body)),
  remove: (id: number | string) =>
    apiFetch<unknown>(`/api/v1/me/articles/${encodeURIComponent(id)}`, json("DELETE")),
};

/**
 * Phase 8A — resume template/layout preferences for the active
 * portfolio (X-Portfolio-Id is added by apiFetch: `resume-preferences`
 * is a content segment). GET returns defaults when unset; PUT is a
 * full replacement. Responses are normalized defensively.
 */
export const resumePreferencesApi = {
  get: async (): Promise<ResumePreferences> =>
    normalizeResumePreferences(
      await apiFetch<unknown>("/api/v1/me/resume-preferences"),
    ),
  put: async (prefs: ResumePreferences): Promise<ResumePreferences> =>
    normalizeResumePreferences(
      await apiFetch<unknown>("/api/v1/me/resume-preferences", json("PUT", prefs)),
    ),
};
export const labApi = collectionApi<LabExperiment>("lab");
export const researchApi = collectionApi<ResearchEntry>("research");
export const dsaProblemsApi = collectionApi<DsaProblem>("dsa-problems");
export const dsaNotesApi = collectionApi<DsaNote>("dsa-notes");
export const storiesApi = collectionApi<ContributionStory>("stories");

export type IntegrationProvider = "GITHUB" | "LEETCODE" | "GFG";

export interface Integration {
  id?: number | string;
  provider: IntegrationProvider | string;
  accountIdentifier: string;
  enabled: boolean;
  profileUrl?: string | null;
  lastSyncAt?: string | null;
}

export const integrationsApi = {
  list: () => apiFetch<Integration[]>("/api/v1/me/integrations"),
  /** Connect/update one provider by username; returns the saved row. */
  put: (provider: IntegrationProvider, body: { accountIdentifier: string; enabled: boolean }) =>
    apiFetch<Integration>(`/api/v1/me/integrations/${provider}`, json("PUT", body)),
  remove: (provider: IntegrationProvider) =>
    apiFetch<unknown>(`/api/v1/me/integrations/${provider}`, json("DELETE")),
  /**
   * Phase 23: force-refresh own stats cache. HTTP 200 with in-band
   * synced/stale outcome; 404 not connected, 400 disabled/unknown.
   */
  sync: (provider: IntegrationProvider) =>
    apiFetch<unknown>(`/api/v1/me/integrations/${provider}/sync`, json("POST")),
};

/**
 * Backend liveness from Spring Boot Actuator (GET {API_BASE}/actuator/health).
 * Not an envelope response and needs no auth; a DOWN backend answers 503
 * with the same JSON body, so the body is parsed regardless of HTTP status.
 * Network failure / non-JSON resolves to status "UNREACHABLE" — callers
 * render that honestly instead of guessing.
 */
export interface BackendHealth {
  status: string;
  httpStatus: number | null;
  /** Component statuses (db, redis, …) when Actuator exposes them. */
  components: { name: string; status: string }[];
  checkedAt: string;
}

export const healthApi = {
  check: async (): Promise<BackendHealth> => {
    const checkedAt = new Date().toISOString();
    try {
      const res = await fetch(`${API_BASE}/actuator/health`, { cache: "no-store" });
      const body = (await res.json().catch(() => null)) as {
        status?: unknown;
        components?: Record<string, { status?: unknown }>;
      } | null;
      const components = Object.entries(body?.components ?? {}).map(([name, c]) => ({
        name,
        status: typeof c?.status === "string" ? c.status : "UNKNOWN",
      }));
      return {
        status: typeof body?.status === "string" ? body.status : `HTTP ${res.status}`,
        httpStatus: res.status,
        components,
        checkedAt,
      };
    } catch {
      return { status: "UNREACHABLE", httpStatus: null, components: [], checkedAt };
    }
  },
};

/* ------------------------------------------- Phase 4: public portfolio */

/** Owner publication state from GET /api/v1/me/portfolio. */
export interface PortfolioStatus {
  username: string;
  status: "DRAFT" | "PUBLISHED" | string;
  templateKey: string;
  publishedAt: string | null;
  publicUrl: string;
}

export interface PublicProfile {
  fullName: string | null;
  headline: string | null;
  bio: string | null;
  avatarUrl: string | null;
  location: string | null;
  /** Non-null only when the owner opted in (emailPublic). */
  email: string | null;
  availableForHire: boolean;
  resumeUrl: string | null;
}

export interface PublicProject {
  slug: string | null;
  title: string;
  shortSummary: string | null;
  fullDescription: string | null;
  category: string | null;
  featuredImageUrl: string | null;
  liveDemoUrl: string | null;
  githubRepoUrl: string | null;
  featured: boolean;
  displayOrder: number;
}

export interface PublicExperience {
  company: string;
  role: string;
  employmentType: string | null;
  location: string | null;
  startDate: string | null;
  endDate: string | null;
  current: boolean;
  description: string | null;
  responsibilities: string | null;
  technologies: string | null;
  achievements: string | null;
  /** Phase 18: internship verification links; absent on older snapshots. */
  offerLetterUrl?: string | null;
  certificateUrl?: string | null;
  displayOrder: number;
}

export interface PublicEducation {
  institution: string;
  degree: string | null;
  field: string | null;
  startDate: string | null;
  endDate: string | null;
  grade: string | null;
  description: string | null;
  displayOrder: number;
}

export interface PublicSkill {
  name: string;
  category: string | null;
  description: string | null;
  icon: string | null;
  /** 0–100. */
  proficiency: number;
  featured: boolean;
  displayOrder: number;
  yearsExperience: number | null;
}

export interface PublicAchievement {
  title: string;
  category: string | null;
  organization: string | null;
  date: string | null;
  description: string | null;
  proofUrl: string | null;
  certificate: string | null;
  featured: boolean;
  displayOrder: number;
}

export interface PublicCertification {
  title: string;
  issuer: string | null;
  issueDate: string | null;
  expiryDate: string | null;
  credentialUrl: string | null;
  featured: boolean;
  displayOrder: number;
}

export interface PublicSocialLink {
  platform: string;
  url: string;
  handle: string | null;
  iconKey: string | null;
  displayOrder: number;
}

/* Phase 10 public module entries (snapshot additions; all optional —
   snapshots published before Phase 10 simply lack these keys). */

export interface PublicArticle {
  slug: string | null;
  title: string;
  summary: string | null;
  content: string | null;
  coverImageUrl: string | null;
  status: string | null;
  publishedAt: string | null;
  readingTimeMinutes: number | null;
  /** Phase 8A tag display names: on the live public-article endpoint
      and on snapshot articles published after Phase 8A (older
      snapshots lack them, so this stays optional). */
  tags?: string[] | null;
}

/**
 * Phase 8A live public article (GET /api/v1/public/u/{username}/
 * articles/{slug}, PUBLISHED only — drafts/archived are 404). Unlike
 * snapshot articles this is read live, so publish/unpublish applies
 * immediately without a portfolio re-publish.
 */
export interface PublicArticleDetail {
  slug: string;
  title: string;
  summary: string | null;
  content: string | null;
  coverImageUrl: string | null;
  status: string | null;
  publishedAt: string | null;
  readingTimeMinutes: number | null;
  tags?: string[] | null;
  authorUsername?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface PublicLabExperiment {
  slug: string | null;
  title: string;
  objective: string | null;
  description: string | null;
  technologies: string | null;
  status: string | null;
  progress: number | null;
  results: string | null;
  githubUrl: string | null;
  demoUrl: string | null;
  lessonsLearned: string | null;
  conductedAt: string | null;
}

export interface PublicResearch {
  slug: string | null;
  title: string;
  abstractText: string | null;
  authors: string | null;
  status: string | null;
  publication: string | null;
  doi: string | null;
  pdfUrl: string | null;
  githubUrl: string | null;
  methodology: string | null;
  results: string | null;
  publishedDate: string | null;
}

export interface PublicDsaNote {
  pattern: string | null;
  timeComplexity: string | null;
  spaceComplexity: string | null;
  solutionCode: string | null;
  explanation: string | null;
}

export interface PublicDsaProblem {
  platform: string | null;
  externalId: string | null;
  title: string;
  slug: string | null;
  difficulty: string | null;
  problemUrl: string | null;
  notes?: PublicDsaNote[] | null;
}

export interface PublicStory {
  repository: string | null;
  title: string;
  whatIContributed: string | null;
  whyIContributed: string | null;
  problem: string | null;
  whatILearned: string | null;
  impact: string | null;
  technologies: string | null;
  contributionDate: string | null;
  prUrl: string | null;
  issueUrl: string | null;
}

export interface PublicIntegration {
  provider: string;
  accountIdentifier: string;
  profileUrl: string | null;
}

/**
 * Public Showcase payload. Returned by GET /api/v1/public/u/{username}
 * (published snapshot) and GET /api/v1/me/portfolio/preview (current
 * draft, publishedAt null).
 */
export interface PublicPortfolio {
  username: string;
  templateKey: string;
  /** Phase 11: which portfolio this snapshot belongs to. Absent on
      snapshots published before Phase 11 (the default portfolio). */
  portfolioSlug?: string | null;
  portfolioName?: string | null;
  /** Phase 5 theme choices captured with the snapshot; null = defaults. */
  themeOptions: ThemeOptions | null;
  publishedAt: string | null;
  profile: PublicProfile;
  projects: PublicProject[];
  experiences: PublicExperience[];
  education: PublicEducation[];
  skills: PublicSkill[];
  achievements: PublicAchievement[];
  certifications: PublicCertification[];
  socialLinks: PublicSocialLink[];
  /** Phase 10 modules — optional: pre-Phase-10 snapshots lack them. */
  articles?: PublicArticle[] | null;
  labExperiments?: PublicLabExperiment[] | null;
  research?: PublicResearch[] | null;
  dsaProblems?: PublicDsaProblem[] | null;
  stories?: PublicStory[] | null;
  integrations?: PublicIntegration[] | null;
  /**
   * Phase 13: homepage section order/visibility captured in the
   * snapshot. Optional — snapshots published before Phase 13 (or a
   * backend that does not include it) render in the default legacy
   * order.
   */
  homepageSections?: HomepageSection[] | null;
  /** Phase 17: legacy resume-builder header overrides; null/absent on
      snapshots published before Phase 17 (fall back to profile fields). */
  resume?: { fullName: string | null; headline: string | null; summary: string | null; email?: string | null } | null;
  /**
   * Phase 8A resume template/layout, captured from the owner's saved
   * per-portfolio preferences into the snapshot/preview payload; the
   * public resume page honours template/order/hidden. Null/absent on
   * snapshots published before Phase 8A (classic default layout).
   */
  resumePreferences?: ResumePreferences | null;
}

export const portfolioApi = {
  status: () => apiFetch<PortfolioStatus>("/api/v1/me/portfolio"),
  publish: () => apiFetch<PortfolioStatus>("/api/v1/me/portfolio/publish", json("POST")),
  unpublish: () => apiFetch<PortfolioStatus>("/api/v1/me/portfolio/unpublish", json("POST")),
  preview: () => apiFetch<PublicPortfolio>("/api/v1/me/portfolio/preview"),
};

/**
 * Public contact submission (no auth needed; rate-limited server-side).
 * Pass the portfolio slug on /u/{username}/{slug} pages so the inquiry is
 * attributed to that portfolio; omitting it targets the default portfolio.
 * Either way it lands in the same owner inbox.
 */
export const contactApi = {
  send: (
    username: string,
    body: { name: string; email: string; company?: string; subject?: string; message: string },
    slug?: string | null,
  ) =>
    apiFetch<{ id: string; status: string; createdAt: string }>(
      slug
        ? `/api/v1/public/u/${encodeURIComponent(username)}/${encodeURIComponent(slug)}/contact`
        : `/api/v1/public/u/${encodeURIComponent(username)}/contact`,
      json("POST", body),
    ),
};

/* ------------------------------------ Phase 11: multiple portfolios */

/**
 * One portfolio owned by the user. Free accounts have exactly one (the
 * default, public at /u/{username}); Premium accounts may have up to
 * five, additional ones public at /u/{username}/{slug}. Each portfolio
 * owns its content: /me content requests edit the portfolio named by
 * the X-Portfolio-Id header (absent = default). After a downgrade,
 * portfolios over the Free limit come back LOCKED — visible but not
 * editable or publishable until the account upgrades again.
 */
export interface Portfolio {
  id: string;
  name: string;
  slug: string;
  isDefault: boolean;
  status: "DRAFT" | "PUBLISHED" | "LOCKED" | string;
  /** True when over the plan limit after a downgrade (status LOCKED). */
  locked?: boolean;
  templateKey: string;
  themeOptions: ThemeOptions;
  publishedAt: string | null;
  /** Reserved public path; live only while status is PUBLISHED. */
  publicUrl: string;
  createdAt: string;
  updatedAt: string;
}

export interface PortfolioList {
  portfolios: Portfolio[];
  /** Premium = active Pro subscription (server-decided). */
  premium: boolean;
  /** Max portfolios for this account: 1 free, 5 premium. */
  limit: number;
  count: number;
}

export interface CreatePortfolioRequest {
  name: string;
  slug: string;
  templateKey?: string;
  themeOptions?: ThemeOptions;
}

export interface UpdatePortfolioRequest {
  name?: string;
  slug?: string;
  templateKey?: string;
  themeOptions?: ThemeOptions;
  makeDefault?: boolean;
}

export const portfoliosApi = {
  list: () => apiFetch<PortfolioList>("/api/v1/me/portfolios"),
  /**
   * Create an additional portfolio. Errors: 403 code PREMIUM_REQUIRED
   * (free account), 403 code PORTFOLIO_LIMIT_REACHED (premium at limit).
   */
  create: (body: CreatePortfolioRequest) =>
    apiFetch<Portfolio>("/api/v1/me/portfolios", json("POST", body)),
  get: (id: string) =>
    apiFetch<Portfolio>(`/api/v1/me/portfolios/${encodeURIComponent(id)}`),
  update: (id: string, body: UpdatePortfolioRequest) =>
    apiFetch<Portfolio>(`/api/v1/me/portfolios/${encodeURIComponent(id)}`, json("PUT", body)),
  /** The default portfolio cannot be deleted (make another default first). */
  remove: (id: string) =>
    apiFetch<unknown>(`/api/v1/me/portfolios/${encodeURIComponent(id)}`, json("DELETE")),
  duplicate: (id: string) =>
    apiFetch<Portfolio>(`/api/v1/me/portfolios/${encodeURIComponent(id)}/duplicate`, json("POST")),
  publish: (id: string) =>
    apiFetch<Portfolio>(`/api/v1/me/portfolios/${encodeURIComponent(id)}/publish`, json("POST")),
  unpublish: (id: string) =>
    apiFetch<Portfolio>(`/api/v1/me/portfolios/${encodeURIComponent(id)}/unpublish`, json("POST")),
};


/* --------------------------------------------------- Phase 5: templates */

/**
 * Theme choices stored with a template selection and captured into the
 * published snapshot. accent: ink|teal|amber|crimson|forest|slate;
 * mode: auto|light|dark. Typed as string so unknown future values from
 * the backend degrade gracefully in the renderer (unknown accent -> ink).
 */
export interface ThemeOptions {
  accent?: string;
  mode?: string;
}

export type TemplatePricingType = "FREE" | "ONE_TIME" | "SUBSCRIPTION";

export interface TemplateDto {
  key: string;
  name: string;
  category: string;
  description: string;
  previewImageUrl: string | null;
  pricingType: TemplatePricingType;
  priceAmount: number | null;
  currency: string;
  status: string;
  version: number;
  compatibility: string;
  sortOrder: number;
  entitled: boolean;
  selected: boolean;
}

export interface MyTemplate {
  template: TemplateDto;
  themeOptions: ThemeOptions;
}

export const templatesApi = {
  list: () => apiFetch<TemplateDto[]>("/api/v1/templates"),
  get: (key: string) => apiFetch<TemplateDto>(`/api/v1/templates/${encodeURIComponent(key)}`),
  mine: () => apiFetch<MyTemplate>("/api/v1/me/template"),
  /**
   * Select a template + theme. Premium templates without an entitlement
   * return 403 with code TEMPLATE_ENTITLEMENT_REQUIRED.
   */
  select: (templateKey: string, themeOptions: ThemeOptions) =>
    apiFetch<MyTemplate>("/api/v1/me/template", json("PUT", { templateKey, themeOptions })),
  /** Draft payload rendered with another template (premium preview allowed). */
  previewWith: (key: string) =>
    apiFetch<PublicPortfolio>(
      `/api/v1/me/portfolio/preview?template=${encodeURIComponent(key)}`,
    ),
};

export const getTemplates = templatesApi.list;
export const getMyTemplate = templatesApi.mine;
export const selectTemplate = templatesApi.select;
export const previewWithTemplate = templatesApi.previewWith;

/* ------------------------------------------------------- Phase 4: inbox */

export const INBOX_STATUSES = [
  "NEW",
  "CONTACTED",
  "CLOSED",
  "INTERVIEW",
  "NEGOTIATION",
  "COMPLETED",
  "REJECTED",
] as const;
export type InboxStatus = (typeof INBOX_STATUSES)[number];

export interface InboxItem {
  id: string;
  name: string;
  email: string;
  company: string | null;
  source?: string | null;
  subject: string | null;
  message: string;
  status: string;
  notes: string | null;
  spam: boolean;
  moderationStatus: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface Page<T> {
  content: T[];
  pageNumber: number;
  pageSize: number;
  totalElements: number;
  totalPages: number;
  last?: boolean;
  isLast?: boolean;
}

export const inboxApi = {
  list: (page = 0, size = 20, status?: string, source?: string) => {
    const params = new URLSearchParams({ page: String(page), size: String(size) });
    if (status) params.set("status", status);
    if (source) params.set("source", source);
    return apiFetch<Page<InboxItem>>(`/api/v1/me/inbox?${params.toString()}`);
  },
  update: (id: string, body: { status?: string; notes?: string }) =>
    apiFetch<InboxItem>(`/api/v1/me/inbox/${encodeURIComponent(id)}`, json("PATCH", body)),
  remove: (id: string) =>
    apiFetch<unknown>(`/api/v1/me/inbox/${encodeURIComponent(id)}`, json("DELETE")),
};

/* ----------------------------------------------------- Phase 6: billing */

/**
 * Plan key for the Pro subscription (₹199/mo, unlocks subscription
 * templates such as Technical Engineer). Matches the backend seed
 * (SubscriptionPlan.PRO_MONTHLY). Checkout takes exactly one of
 * templateKey / planKey.
 */
export const PRO_PLAN_KEY = "pro-monthly";

export interface Entitlement {
  id: number | string;
  templateKey: string;
  /** e.g. ONE_TIME_PURCHASE | SUBSCRIPTION | ADMIN_GRANT (free-form). */
  source: string;
  status: string;
  grantedAt?: string | null;
  /** Absent/null = permanent (one-time purchase). */
  expiresAt?: string | null;
}

export interface Subscription {
  planKey: string;
  status: string;
  currentPeriodEnd?: string | null;
  cancelAtPeriodEnd: boolean;
}

export interface BillingTransaction {
  id: number | string;
  purpose: string;
  templateKey?: string | null;
  planKey?: string | null;
  /** Minor units (paise for INR): 49900 = ₹499. Server-computed. */
  amountMinor: number;
  currency: string;
  status: string;
  provider?: string | null;
  createdAt: string;
}

export interface BillingOverview {
  providerConfigured: boolean;
  provider?: string | null;
  sandbox: boolean;
  entitlements: Entitlement[];
  /** Absent (NON_NULL) when the user has never subscribed. */
  subscription?: Subscription | null;
  transactions: BillingTransaction[];
}

export interface CheckoutRequest {
  templateKey?: string;
  planKey?: string;
  couponCode?: string;
}

export interface CheckoutResult {
  transactionId: number | string;
  provider?: string | null;
  sandbox: boolean;
  /** Final server-computed amount (after any coupon), minor units. */
  amountMinor: number;
  currency: string;
  status: string;
  checkout: {
    providerOrderId?: string | null;
    /** Razorpay-style publishable key id, when that provider is used. */
    keyId?: string | null;
    /** Hosted-checkout redirect (e.g. Stripe), when available. */
    checkoutUrl?: string | null;
    simulateUrl?: string | null;
  } | null;
}

/** Sandbox simulate returns the refreshed billing overview. */
export type SimulateResult = BillingOverview;

export const billingApi = {
  get: () => apiFetch<BillingOverview>("/api/v1/me/billing"),
  /**
   * Create a checkout. Errors: 503 code PAYMENTS_NOT_CONFIGURED,
   * 409 code ALREADY_ENTITLED, 400 for an invalid coupon/template/plan.
   * The returned amountMinor is authoritative — never price client-side.
   */
  checkout: (body: CheckoutRequest) =>
    apiFetch<CheckoutResult>("/api/v1/me/billing/checkout", {
      ...json("POST", body),
      // Backend honours Idempotency-Key: a retried submit cannot
      // create a duplicate transaction.
      headers: {
        "Idempotency-Key":
          typeof crypto !== "undefined" && "randomUUID" in crypto
            ? crypto.randomUUID()
            : `checkout-${Date.now()}-${Math.random().toString(36).slice(2)}`,
      },
    }),
  /** Sandbox only: run the transaction through the webhook pipeline. */
  simulate: (transactionId: number | string) =>
    apiFetch<SimulateResult>(
      "/api/v1/me/billing/sandbox/simulate",
      json("POST", { transactionId }),
    ),
  /** Cancel at period end; returns the updated subscription. */
  cancelSubscription: () =>
    apiFetch<Subscription>("/api/v1/me/billing/subscription/cancel", json("POST")),
};

/* --------------------------------------------------- Phase 7: AI Studio */

/**
 * AI Studio features. Every feature returns suggestions only — nothing
 * is written to the user's content until they explicitly apply one.
 */
export type AiFeature =
  | "bio-writer"
  | "headline-generator"
  | "project-description"
  | "skill-suggestions"
  | "portfolio-review"
  | "seo-suggestions";

export interface AiUsage {
  /** Platform AI provider configured on the backend. */
  configured: boolean;
  provider?: string | null;
  /** User supplied their own provider key (BYOK). */
  byokConfigured: boolean;
  /** Masked form of the stored key, e.g. "sk-…1234". Never the key itself. */
  byokMasked?: string | null;
  plan: "free" | "pro" | string;
  usedToday: number;
  limitToday: number;
  usedThisMonth: number;
  limitThisMonth: number;
  features: string[];
}

export interface AiSuggestion {
  title: string;
  text: string;
}

export interface AiReviewCheck {
  key: string;
  label: string;
  passed: boolean;
  detail: string;
}

export interface AiGenerateResult {
  feature: string;
  suggestions: AiSuggestion[];
  model?: string | null;
  provider?: string | null;
  usage: {
    usedToday: number;
    limitToday: number;
    usedThisMonth: number;
    limitThisMonth: number;
    /** True when this generation ran on the user's own key. */
    byok: boolean;
  };
  /** Present for portfolio-review. */
  review?: {
    score: number;
    checks: AiReviewCheck[];
  } | null;
  configured?: boolean;
}

export interface AiGenerateRequest {
  projectId?: number | string;
  tone?: string;
  instructions?: string;
}

export const aiApi = {
  usage: () => apiFetch<AiUsage>("/api/v1/me/ai/usage"),
  /** Save/replace the user's own provider key; returns refreshed usage. */
  putKey: (apiKey: string) =>
    apiFetch<AiUsage>("/api/v1/me/ai/key", json("PUT", { apiKey })),
  deleteKey: () => apiFetch<AiUsage>("/api/v1/me/ai/key", json("DELETE")),
  /**
   * Generate suggestions for one feature. Errors: 503 code
   * AI_NOT_CONFIGURED (no platform key and no BYOK key), 429 code
   * AI_LIMIT_REACHED (plan limit hit; BYOK generations are not counted).
   */
  generate: (feature: AiFeature, body: AiGenerateRequest) =>
    apiFetch<AiGenerateResult>(
      `/api/v1/me/ai/${feature}`,
      json("POST", compact({ ...body })),
    ),
  /** Apply a bio/headline suggestion to the profile; returns the profile. */
  apply: (field: "bio" | "headline", value: string) =>
    apiFetch<Profile>("/api/v1/me/ai/apply", json("POST", { field, value })),
};

/* ------------------------------------- Phase 8: analytics + super-admin */

/**
 * Owner analytics for the published Showcase page
 * (GET /api/v1/me/analytics?days=7|30|90). Every field is normalised
 * defensively below: a missing/malformed field degrades to 0 / an empty
 * list rather than crashing the dashboard, and nothing is invented.
 */
export interface AnalyticsDay {
  /** ISO date (yyyy-MM-dd) as returned by the backend. */
  date: string;
  views: number;
  uniqueVisitors: number;
}

export interface AnalyticsReferrer {
  /** Raw referrer host/URL; empty string means direct/unknown. */
  referrer: string;
  views: number;
}

export interface AnalyticsOverview {
  days: number;
  totalViews: number;
  uniqueVisitors: number;
  series: AnalyticsDay[];
  topReferrers: AnalyticsReferrer[];
}

export type AnalyticsRange = 7 | 30 | 90;

/** Platform totals for super-admins (GET /api/v1/super-admin/overview). */
export interface SuperAdminOverview {
  totalUsers: number;
  activeUsers: number;
  publishedPortfolios: number;
  totalTransactions: number;
  paidTransactions: number;
  totalEntitlements: number;
  aiCallsLast30Days: number;
}

/** Coerce an unknown payload value to a finite, non-negative count. */
function asCount(value: unknown): number {
  const n = typeof value === "number" ? value : Number(value);
  return Number.isFinite(n) && n > 0 ? Math.round(n) : 0;
}

function asRecord(value: unknown): Record<string, unknown> {
  return value && typeof value === "object" && !Array.isArray(value)
    ? (value as Record<string, unknown>)
    : {};
}

function normalizeAnalytics(raw: unknown, requestedDays: AnalyticsRange): AnalyticsOverview {
  const body = asRecord(raw);
  const series = (Array.isArray(body.series) ? body.series : [])
    .map((entry) => {
      const day = asRecord(entry);
      return {
        date: typeof day.date === "string" ? day.date : "",
        views: asCount(day.views),
        uniqueVisitors: asCount(day.uniqueVisitors),
      };
    })
    .filter((day) => day.date.length > 0);
  const topReferrers = (Array.isArray(body.topReferrers) ? body.topReferrers : [])
    .map((entry) => {
      const ref = asRecord(entry);
      return {
        referrer: typeof ref.referrer === "string" ? ref.referrer.trim() : "",
        views: asCount(ref.views),
      };
    })
    .filter((ref) => ref.views > 0)
    .sort((a, b) => b.views - a.views);
  return {
    days: asCount(body.days) || requestedDays,
    totalViews: asCount(body.totalViews),
    uniqueVisitors: asCount(body.uniqueVisitors),
    series,
    topReferrers,
  };
}

function normalizeSuperAdminOverview(raw: unknown): SuperAdminOverview {
  const body = asRecord(raw);
  return {
    totalUsers: asCount(body.totalUsers),
    activeUsers: asCount(body.activeUsers),
    publishedPortfolios: asCount(body.publishedPortfolios),
    totalTransactions: asCount(body.totalTransactions),
    paidTransactions: asCount(body.paidTransactions),
    totalEntitlements: asCount(body.totalEntitlements),
    aiCallsLast30Days: asCount(body.aiCallsLast30Days),
  };
}

export const analyticsApi = {
  get: async (days: AnalyticsRange): Promise<AnalyticsOverview> =>
    normalizeAnalytics(await apiFetch<unknown>(`/api/v1/me/analytics?days=${days}`), days),
};

export const superAdminApi = {
  /** 403 for non-super-admins — the page renders that honestly. */
  overview: async (): Promise<SuperAdminOverview> =>
    normalizeSuperAdminOverview(await apiFetch<unknown>("/api/v1/super-admin/overview")),
};

/** True when the session roles include the super-admin role. */
export function isSuperAdmin(roles: string[] | undefined | null): boolean {
  return (roles ?? []).some(
    (role) => role.trim().toUpperCase().replace(/^ROLE_/, "") === "SUPER_ADMIN",
  );
}

/** Drop empty strings/nulls so forms only send fields the user filled in. */
export function compact(body: Record<string, unknown>): Record<string, unknown> {
  return Object.fromEntries(
    Object.entries(body).filter(([, v]) => v !== "" && v !== null && v !== undefined),
  );
}

/* --------------------------------- Phase 13: full legacy functionality */

/** One notification in the dashboard bell drawer (legacy admin panel). */
export interface NotificationItem {
  id: number | string;
  title: string;
  message?: string | null;
  level?: string | null;
  priority?: string | null;
  type?: string | null;
  actionUrl?: string | null;
  read: boolean;
  createdAt: string;
}

export const notificationsApi = {
  list: () => apiFetch<NotificationItem[]>("/api/v1/me/notifications"),
  unreadCount: () =>
    apiFetch<{ unreadCount: number }>("/api/v1/me/notifications/unread-count"),
  markRead: (id: number | string) =>
    apiFetch<unknown>(
      `/api/v1/me/notifications/${encodeURIComponent(String(id))}/read`,
      json("POST"),
    ),
  markAllRead: () => apiFetch<unknown>("/api/v1/me/notifications/read-all", json("POST")),
  remove: (id: number | string) =>
    apiFetch<unknown>(
      `/api/v1/me/notifications/${encodeURIComponent(String(id))}`,
      json("DELETE"),
    ),
};

export interface AuditLogEntry {
  id: number | string;
  principal?: string | null;
  action: string;
  entityName?: string | null;
  entityId?: string | number | null;
  createdAt: string;
}

export const auditLogsApi = {
  list: () => apiFetch<AuditLogEntry[]>("/api/v1/me/audit-logs"),
};

/** Homepage Builder section row: order + visibility on the public page. */
export interface HomepageSection {
  sectionKey: string;
  title?: string | null;
  subtitle?: string | null;
  displayOrder: number;
  visible: boolean;
}

export const homepageSectionsApi = {
  list: () => apiFetch<HomepageSection[]>("/api/v1/me/homepage-sections"),
  /** Replace the full ordered list; returns the saved rows. */
  save: (sections: HomepageSection[]) =>
    apiFetch<HomepageSection[]>("/api/v1/me/homepage-sections", json("PUT", sections)),
};

export interface SiteSetting {
  settingKey: string;
  settingValue: string | null;
  settingGroup?: string | null;
}

/**
 * The contract shape is [{settingKey, settingValue, settingGroup}],
 * but the backend currently answers a plain key-value map
 * ({theme, accent, siteTitle, siteDescription}) — normalise both so
 * the editor works either way. PUT sends the array shape, which the
 * backend's parser accepts.
 */
function normalizeSiteSettings(raw: unknown): SiteSetting[] {
  if (Array.isArray(raw)) return raw as SiteSetting[];
  if (raw && typeof raw === "object") {
    return Object.entries(raw as Record<string, unknown>).map(([settingKey, value]) => ({
      settingKey,
      settingValue: value == null ? "" : String(value),
      settingGroup: null,
    }));
  }
  return [];
}

export const siteSettingsApi = {
  list: async (): Promise<SiteSetting[]> =>
    normalizeSiteSettings(await apiFetch<unknown>("/api/v1/me/site-settings")),
  save: async (settings: SiteSetting[]): Promise<SiteSetting[]> =>
    normalizeSiteSettings(
      await apiFetch<unknown>("/api/v1/me/site-settings", json("PUT", settings)),
    ),
};

/**
 * AI Assistant Config (owner's public Ask-AI assistant), Phase 20 BYOK.
 *
 * Contract (backend extended in parallel — see
 * docs/PHASE20-FRONTEND-NOTES.md):
 *  - GET/PUT /api/v1/me/ai-config with provider/model/baseUrl plus the
 *    legacy fields. `modelName` is still sent on PUT as a mirror of
 *    `model` so an older backend keeps working.
 *  - The API key is write-only: responses carry only
 *    `hasApiKey`/`keyConfigured` (and optionally a masked hint), never
 *    the key. On PUT, `apiKey` is sent ONLY when the owner typed a new
 *    key; omitting it keeps the stored key. `removeApiKey: true`
 *    deletes the stored key.
 *  - POST /api/v1/me/ai-config/test tests the supplied (unsaved)
 *    provider/model/baseUrl, using the typed `apiKey` when present and
 *    the stored key otherwise.
 */
export type AiProvider = "GEMINI" | "OPENAI" | "ANTHROPIC" | "OPENROUTER" | "CUSTOM";

export interface AiConfig {
  enabled: boolean;
  provider?: AiProvider | string | null;
  /** Preferred model field (Phase 20). */
  model?: string | null;
  /** Legacy mirror of `model`; older backends only know this name. */
  modelName?: string | null;
  /** Custom OpenAI-compatible base URL; only meaningful for CUSTOM. */
  baseUrl?: string | null;
  /** Whether a BYOK key is stored. Either spelling may be returned. */
  hasApiKey?: boolean | null;
  keyConfigured?: boolean | null;
  /** Optional masked hint, e.g. "sk-…1234". Never the key itself. */
  apiKeyMasked?: string | null;
  maskedApiKey?: string | null;
  /** A platform (non-BYOK) key exists, so Ask-AI works without one. */
  platformConfigured?: boolean | null;
  systemPrompt?: string | null;
  temperature?: number | null;
  maxTokens?: number | null;
}

export interface AiConfigSave extends AiConfig {
  /** Write-only; include ONLY when the owner typed a replacement key. */
  apiKey?: string;
  /** True deletes the stored key on save. */
  removeApiKey?: boolean;
}

export interface AiTestRequest {
  provider: AiProvider;
  model?: string | null;
  baseUrl?: string | null;
  /** Write-only; include ONLY when testing a freshly typed key. */
  apiKey?: string;
}

export interface AiTestResult {
  /** Either spelling may be returned; absence + HTTP 200 means success. */
  ok?: boolean;
  success?: boolean;
  available?: boolean;
  message?: string | null;
  provider?: string | null;
  model?: string | null;
  latencyMs?: number | null;
}

export const aiConfigApi = {
  get: () => apiFetch<AiConfig>("/api/v1/me/ai-config"),
  save: (config: AiConfigSave) =>
    apiFetch<AiConfig>("/api/v1/me/ai-config", json("PUT", config)),
  test: (body: AiTestRequest) =>
    apiFetch<AiTestResult>("/api/v1/me/ai-config/test", json("POST", body)),
};

export interface PublicAiChatResult {
  available: boolean;
  answer: string;
}

export interface PublicAiHistoryTurn {
  role: "user" | "assistant";
  content: string;
}

/** Public Ask-AI chat on /u/{username}; no auth, grounded in the snapshot. */
export const publicAiApi = {
  chat: (username: string, message: string, history: PublicAiHistoryTurn[] = [], language: "en" | "hi" | "hinglish" = "en") =>
    apiFetch<PublicAiChatResult>(
      `/api/v1/public/u/${encodeURIComponent(username)}/ai/chat`,
      json("POST", {
        message,
        language,
        ...(history.length > 0
          ? {
              history: history.slice(-6).map((turn) => ({
                role: turn.role,
                content: turn.content.slice(0, 500),
              })),
            }
          : {}),
      }),
    ),
};

/* ------------------------------------ Phase 4: Business Portfolio */
export interface BusinessSection { key: string; visible: boolean }
export interface BusinessService { id: string; title: string; description: string | null; priceText: string | null; sortOrder: number }
export interface BusinessProduct { id: string; name: string; description: string | null; price: number | null; currency: string | null; imageUrl: string | null; sortOrder: number }
export interface BusinessGallery { id: string; imageUrl: string; caption: string | null; sortOrder: number }
export interface BusinessTestimonial { id: string; author: string; role: string | null; quote: string; rating: number | null; sortOrder: number }
export interface Business {
  id: string; slug: string; name: string; tagline: string | null; about: string | null;
  email: string | null; phone: string | null; whatsapp: string | null; address: string | null;
  mapEmbedUrl: string | null; hours: { day: string; time: string }[] | null;
  sections: BusinessSection[]; published: boolean; publishedAt: string | null;
  services: BusinessService[]; products: BusinessProduct[]; gallery: BusinessGallery[];
  testimonials: BusinessTestimonial[];
  // Phase 10 organization link + caller access.
  organizationId?: string | null; organizationName?: string | null;
  organizationSlug?: string | null;
  organization?: { name: string; slug: string } | null;
  accessRole?: string; canEdit?: boolean; canPublish?: boolean;
}
export type BusinessInput = Omit<Business, "id"|"published"|"publishedAt"|"services"|"products"|"gallery"|"testimonials"|"organizationId"|"organizationName"|"organizationSlug"|"organization"|"accessRole"|"canEdit"|"canPublish">;
export interface BusinessSummary {
  id: string; slug: string; name: string; published: boolean;
  organizationId: string | null; organizationName: string | null;
  accessRole: string; canEdit: boolean;
}
export interface BusinessEnquiry {
  id: string; name: string; email: string; subject: string | null;
  message: string; status: string; notes: string | null;
  createdAt: string; updatedAt: string;
}
export interface BusinessAnalytics {
  days: number; totalViews: number;
  series: { date: string; views: number }[];
  topReferrers: { referrer: string; views: number }[];
  enquiriesInWindow: number; enquiriesByStatus: Record<string, number>;
  conversionRate: number | null; services: number; products: number;
  published: boolean;
}
const bizCrud = <T,>(kind: string) => ({
  add: (body: Record<string, unknown>) => apiFetch<T>(`/api/v1/me/business/${kind}`, json("POST", body)),
  update: (id: string, body: Record<string, unknown>) => apiFetch<T>(`/api/v1/me/business/${kind}/${id}`, json("PUT", body)),
  remove: (id: string) => apiFetch<unknown>(`/api/v1/me/business/${kind}/${id}`, json("DELETE")),
});
/** Phase 10 team variants scoped to one business id. */
const bizCrudById = <T,>(businessId: string, kind: string) => ({
  add: (body: Record<string, unknown>) =>
    apiFetch<T>(`/api/v1/me/business/${businessId}/${kind}`, json("POST", body)),
  update: (id: string, body: Record<string, unknown>) =>
    apiFetch<T>(`/api/v1/me/business/${businessId}/${kind}/${id}`, json("PUT", body)),
  remove: (id: string) =>
    apiFetch<unknown>(`/api/v1/me/business/${businessId}/${kind}/${id}`, json("DELETE")),
});
export const businessApi = {
  // normalizeBusiness: no business yet (null/omitted data) -> null,
  // partial payloads get array defaults; never an envelope object.
  get: async () => normalizeBusiness(await apiFetch<unknown>("/api/v1/me/business")),
  create: async (body: BusinessInput) =>
    normalizeBusiness(await apiFetch<unknown>("/api/v1/me/business", json("POST", body))),
  update: async (body: BusinessInput) =>
    normalizeBusiness(await apiFetch<unknown>("/api/v1/me/business", json("PUT", body))),
  remove: () => apiFetch<unknown>("/api/v1/me/business", json("DELETE")),
  publish: async () =>
    normalizeBusiness(await apiFetch<unknown>("/api/v1/me/business/publish", json("POST"))),
  unpublish: async () =>
    normalizeBusiness(await apiFetch<unknown>("/api/v1/me/business/unpublish", json("POST"))),
  reorder: (kind: string, ids: string[]) => apiFetch<unknown>(`/api/v1/me/business/reorder/${kind}`, json("PUT", ids)),
  // Phase 10: accessible businesses (own + organization-linked team).
  list: () => apiFetch<BusinessSummary[]>("/api/v1/me/businesses"),
  getById: async (id: string) =>
    normalizeBusiness(await apiFetch<unknown>(`/api/v1/me/business/${id}`)),
  updateById: async (id: string, body: BusinessInput) =>
    normalizeBusiness(await apiFetch<unknown>(`/api/v1/me/business/${id}`, json("PUT", body))),
  publishById: async (id: string) =>
    normalizeBusiness(await apiFetch<unknown>(`/api/v1/me/business/${id}/publish`, json("POST"))),
  unpublishById: async (id: string) =>
    normalizeBusiness(await apiFetch<unknown>(`/api/v1/me/business/${id}/unpublish`, json("POST"))),
  linkOrganization: async (id: string, organizationId: string) =>
    normalizeBusiness(await apiFetch<unknown>(
      `/api/v1/me/business/${id}/link-organization`, json("POST", { organizationId }))),
  unlinkOrganization: async (id: string) =>
    normalizeBusiness(await apiFetch<unknown>(
      `/api/v1/me/business/${id}/link-organization`, json("DELETE"))),
  reorderById: (id: string, kind: string, ids: string[]) =>
    apiFetch<unknown>(`/api/v1/me/business/${id}/reorder/${kind}`, json("PUT", ids)),
  children: (businessId: string) => ({
    services: bizCrudById<BusinessService>(businessId, "services"),
    products: bizCrudById<BusinessProduct>(businessId, "products"),
    gallery: bizCrudById<BusinessGallery>(businessId, "gallery"),
    testimonials: bizCrudById<BusinessTestimonial>(businessId, "testimonials"),
  }),
  enquiries: (id: string, status?: string) =>
    apiFetch<BusinessEnquiry[]>(
      `/api/v1/me/business/${id}/enquiries${status ? `?status=${encodeURIComponent(status)}` : ""}`),
  updateEnquiryStatus: (id: string, enquiryId: string, status: string, notes?: string) =>
    apiFetch<BusinessEnquiry>(
      `/api/v1/me/business/${id}/enquiries/${enquiryId}/status`,
      json("PUT", { status, ...(notes !== undefined ? { notes } : {}) })),
  analytics: (id: string, days = 30) =>
    apiFetch<BusinessAnalytics>(`/api/v1/me/business/${id}/analytics?days=${days}`),
  services: bizCrud<BusinessService>("services"),
  products: bizCrud<BusinessProduct>("products"),
  gallery: bizCrud<BusinessGallery>("gallery"),
  testimonials: bizCrud<BusinessTestimonial>("testimonials"),
  enquiry: (slug: string, body: { name: string; email: string; phone?: string; subject?: string; message: string }) =>
    apiFetch<{ id: string; status: string }>(`/api/v1/public/b/${encodeURIComponent(slug)}/enquiry`, json("POST", body)),
};

/* ------------------------------------------------- organizations (Phase 2) */

export type OrganizationRole = "OWNER" | "ADMIN" | "EDITOR" | "MEMBER" | "VIEWER";
export type OrganizationVisibility = "PUBLIC" | "PRIVATE";
export type OrganizationInviteStatus = "PENDING" | "ACCEPTED" | "DECLINED" | "REVOKED" | "EXPIRED";

export interface Organization {
  id: string;
  slug: string;
  name: string;
  description?: string | null;
  logoUrl?: string | null;
  coverImageUrl?: string | null;
  websiteUrl?: string | null;
  location?: string | null;
  email?: string | null;
  visibility: OrganizationVisibility;
  myRole: OrganizationRole;
  memberCount: number;
  createdAt?: string;
  updatedAt?: string;
}

/** Public org page payload (PUBLIC orgs only; no roster, just the count). */
export type PublicOrganization = Omit<Organization, "myRole" | "visibility">;

export interface OrganizationInput {
  name: string;
  slug?: string;
  description?: string;
  logoUrl?: string;
  coverImageUrl?: string;
  websiteUrl?: string;
  location?: string;
  email?: string;
  visibility?: OrganizationVisibility;
}

export interface OrganizationMember {
  userId: string;
  username: string;
  displayName?: string | null;
  role: OrganizationRole;
  joinedAt?: string;
}

export interface OrganizationInvite {
  id: string;
  organizationId: string;
  organizationSlug: string;
  organizationName: string;
  invitedUsername: string;
  invitedByUsername: string;
  role: OrganizationRole;
  status: OrganizationInviteStatus;
  expiresAt?: string;
  createdAt?: string;
}

/** Create-invite response: the raw token appears only here, once. */
export interface CreatedOrganizationInvite {
  invite: OrganizationInvite;
  token: string;
}

const orgBase = "/api/v1/me/organizations";
const orgPath = (id: string) => `${orgBase}/${encodeURIComponent(id)}`;

export const organizationsApi = {
  list: () => apiFetch<Organization[]>(orgBase),
  create: (body: OrganizationInput) => apiFetch<Organization>(orgBase, json("POST", body)),
  get: (id: string) => apiFetch<Organization>(orgPath(id)),
  update: (id: string, body: Partial<OrganizationInput>) =>
    apiFetch<Organization>(orgPath(id), json("PUT", body)),
  remove: (id: string) => apiFetch<unknown>(orgPath(id), json("DELETE")),
  leave: (id: string) => apiFetch<unknown>(`${orgPath(id)}/leave`, json("POST")),
  transferOwnership: (id: string, userId: string) =>
    apiFetch<Organization>(`${orgPath(id)}/transfer-ownership`, json("POST", { userId })),
  members: (id: string) => apiFetch<OrganizationMember[]>(`${orgPath(id)}/members`),
  updateMemberRole: (id: string, userId: string, role: OrganizationRole) =>
    apiFetch<OrganizationMember>(
      `${orgPath(id)}/members/${encodeURIComponent(userId)}`, json("PATCH", { role })),
  removeMember: (id: string, userId: string) =>
    apiFetch<unknown>(`${orgPath(id)}/members/${encodeURIComponent(userId)}`, json("DELETE")),
  /** Invite an existing user by username XOR email; OWNER is not invitable. */
  createInvite: (id: string, body: { username?: string; email?: string; role: OrganizationRole }) =>
    apiFetch<CreatedOrganizationInvite>(`${orgPath(id)}/invites`, json("POST", body)),
  invites: (id: string) => apiFetch<OrganizationInvite[]>(`${orgPath(id)}/invites`),
  revokeInvite: (id: string, inviteId: string) =>
    apiFetch<OrganizationInvite>(
      `${orgPath(id)}/invites/${encodeURIComponent(inviteId)}`, json("DELETE")),
  myInvites: () => apiFetch<OrganizationInvite[]>("/api/v1/me/organization-invites"),
  acceptInvite: (inviteId: string) =>
    apiFetch<Organization>(
      `/api/v1/me/organization-invites/${encodeURIComponent(inviteId)}/accept`, json("POST")),
  declineInvite: (inviteId: string) =>
    apiFetch<OrganizationInvite>(
      `/api/v1/me/organization-invites/${encodeURIComponent(inviteId)}/decline`, json("POST")),
  acceptInviteByToken: (token: string) =>
    apiFetch<Organization>("/api/v1/me/organization-invites/accept-by-token", json("POST", { token })),
};

/* ------------------------------------------- VEYRA Phase 5: services */

export type {
  AnalyticsBeaconPayload,
  EntitlementsSummary,
  FeatureEntitlement,
  NotificationPreferences,
  PreferenceToggle,
  SearchPage,
  SearchResultItem,
} from "./services";
export {
  SEARCH_FILTERS,
  collectPreferenceToggles,
  humanizeKey,
  safeSearchUrl,
  searchTypeLabel,
  setPreferenceValue,
} from "./services";

/**
 * Public global search. Contract: GET /api/v1/public/search?q&type&page&size
 * with envelope data { items: [{ type, id, title, subtitle, url }],
 * page, size, total }; page is 0-based like the inbox API. The type
 * filter is omitted for "All". Suggestions come from
 * GET /api/v1/public/search/suggestions?q.
 */
export const searchApi = {
  search: async (params: {
    q: string;
    type?: string;
    page?: number;
    size?: number;
    signal?: AbortSignal;
  }): Promise<SearchPage> => {
    const page = params.page ?? 0;
    const size = params.size ?? 20;
    const query = new URLSearchParams({
      q: params.q,
      page: String(page),
      size: String(size),
    });
    if (params.type) query.set("type", params.type);
    const raw = await apiFetch<unknown>(`/api/v1/public/search?${query.toString()}`, {
      signal: params.signal,
    });
    return normalizeSearchPage(raw, { page, size });
  },
  suggestions: async (q: string, signal?: AbortSignal): Promise<string[]> => {
    const raw = await apiFetch<unknown>(
      `/api/v1/public/search/suggestions?q=${encodeURIComponent(q)}`,
      { signal },
    );
    return normalizeSuggestions(raw);
  },
};

/**
 * Notification preferences (GET/PUT /api/v1/me/notification-preferences).
 * The payload round-trips opaquely — see services.ts; the UI toggles
 * boolean leaves and PUTs the whole record back.
 */
export const notificationPreferencesApi = {
  get: async (): Promise<NotificationPreferences> =>
    normalizeNotificationPreferences(
      await apiFetch<unknown>("/api/v1/me/notification-preferences"),
    ),
  put: async (
    preferences: NotificationPreferences,
  ): Promise<NotificationPreferences> =>
    normalizeNotificationPreferences(
      await apiFetch<unknown>(
        "/api/v1/me/notification-preferences",
        // Backend PUT body is { preferences: [...] }; server-state
        // fields from the GET (emailDeliveryConfigured) are not sent back.
        json(
          "PUT",
          Array.isArray(preferences.preferences)
            ? { preferences: preferences.preferences }
            : preferences,
        ),
      ),
    ),
};

/** Feature entitlements + limits for the signed-in account. */
export const entitlementsApi = {
  get: async (): Promise<EntitlementsSummary> =>
    normalizeEntitlements(await apiFetch<unknown>("/api/v1/me/entitlements")),
};

/**
 * Fire-and-forget public page-view beacon
 * (POST /api/v1/public/analytics/beacon). Deliberately NOT apiFetch:
 * no auth header (a public view must never clear/rotate the owner's
 * session on a 401) and every failure is swallowed — analytics must
 * never break or delay the public page. keepalive lets it complete
 * across an immediate navigation away.
 */
export function sendAnalyticsBeacon(payload: AnalyticsBeaconPayload): void {
  try {
    void fetch(`${API_BASE}/api/v1/public/analytics/beacon`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
      keepalive: true,
    }).catch(() => undefined);
  } catch {
    /* analytics is best-effort only */
  }
}

/* ------------------------------------------ VEYRA Phase 8: LaTeX editor */

/**
 * Owner-scoped LaTeX documents (account-level, NOT per-portfolio
 * content — `latex-documents` is excluded from the X-Portfolio-Id
 * header in active-portfolio.ts). Design/security contract:
 * docs/VEYRA_LATEX.md.
 *
 * Compile is honest about availability: until the isolated compile
 * service is configured on the backend (LATEX_COMPILE_URL), compile
 * answers `configured: false` and the UI shows Coming Soon — it never
 * fabricates a PDF.
 */
export interface LatexDocument {
  id: number | string;
  title: string;
  /** Template id the document was created from; null = blank document. */
  template?: string | null;
  content: string;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface LatexTemplate {
  id: string;
  name: string;
  description?: string | null;
  content: string;
}

/** Create/update payload. PUT is a full replacement (collectionApi pattern). */
export interface LatexDocumentInput {
  title: string;
  template?: string | null;
  content: string;
}

export interface LatexCompileResult {
  /** e.g. SUCCESS | FAILED | NOT_CONFIGURED (free-form, server-decided). */
  status: string;
  /** False until LATEX_COMPILE_URL points at the isolated compile service. */
  configured: boolean;
  message?: string | null;
  /** Base64 PDF bytes; null/absent when compilation did not produce one. */
  pdfBase64?: string | null;
  /** Compiler log (truncated server-side); shown verbatim in the log panel. */
  log?: string | null;
}

export const latexApi = {
  list: () => apiFetch<LatexDocument[]>("/api/v1/me/latex-documents"),
  get: (id: number | string) =>
    apiFetch<LatexDocument>(`/api/v1/me/latex-documents/${encodeURIComponent(String(id))}`),
  create: (body: LatexDocumentInput) =>
    apiFetch<LatexDocument>("/api/v1/me/latex-documents", json("POST", body)),
  update: (id: number | string, body: LatexDocumentInput) =>
    apiFetch<LatexDocument>(
      `/api/v1/me/latex-documents/${encodeURIComponent(String(id))}`,
      json("PUT", body),
    ),
  remove: (id: number | string) =>
    apiFetch<unknown>(
      `/api/v1/me/latex-documents/${encodeURIComponent(String(id))}`,
      json("DELETE"),
    ),
  templates: () => apiFetch<LatexTemplate[]>("/api/v1/me/latex-documents/templates"),
  /**
   * Compile the SAVED document server-side (the editor autosaves /
   * flushes first, so what compiles is what is on screen). Answers
   * 200 with `configured: false` while the compile service is not
   * configured — that is Coming Soon, not an error.
   */
  compile: (id: number | string) =>
    apiFetch<LatexCompileResult>(
      `/api/v1/me/latex-documents/${encodeURIComponent(String(id))}/compile`,
      json("POST"),
    ),
};

/* --------------------------------------- Phase 9A: code snippets */
export interface CodeSnippet {
  id: number | string; title: string; language: string;
  description?: string | null; code: string;
  visibility: "PUBLIC" | "PRIVATE" | string; shareSlug: string;
  tags?: string[] | null; createdAt?: string | null; updatedAt?: string | null;
}
export interface CodeSnippetInput {
  title: string; language: string; description?: string | null;
  code: string; visibility: "PUBLIC" | "PRIVATE"; tags?: string[];
}
export const snippetsApi = {
  list: () => apiFetch<CodeSnippet[]>("/api/v1/me/snippets"),
  create: (body: CodeSnippetInput) => apiFetch<CodeSnippet>("/api/v1/me/snippets", json("POST", body)),
  update: (id: number | string, body: CodeSnippetInput) =>
    apiFetch<CodeSnippet>(`/api/v1/me/snippets/${encodeURIComponent(String(id))}`, json("PUT", body)),
  remove: (id: number | string) =>
    apiFetch<unknown>(`/api/v1/me/snippets/${encodeURIComponent(String(id))}`, json("DELETE")),
};

/* ------------------------------------------ Code Playground (Phase 9B) */
/**
 * Owner-scoped playgrounds (account-level — `playgrounds` excluded from
 * X-Portfolio-Id). Run is honest: until the isolated sandbox is
 * configured on the backend (SANDBOX_RUN_URL), run answers
 * `configured: false` and the UI shows Coming Soon — code never
 * executes in the main app and no output is fabricated.
 */
export interface CodePlayground {
  id: number | string; title: string; language: string; code: string;
  stdin?: string | null; visibility: "PUBLIC" | "PRIVATE" | string;
  shareSlug: string; createdAt?: string | null; updatedAt?: string | null;
}
export interface CodePlaygroundInput {
  title: string; language: string; code: string;
  stdin?: string | null; visibility: "PUBLIC" | "PRIVATE";
}
export interface PlaygroundLanguage { id: string; name: string; starterCode: string }
export interface PlaygroundRunResult {
  status: string; configured: boolean; message?: string | null;
  stdout?: string | null; stderr?: string | null;
  exitCode?: number | null; durationMs?: number | null;
}
export const playgroundsApi = {
  list: () => apiFetch<CodePlayground[]>("/api/v1/me/playgrounds"),
  languages: () => apiFetch<PlaygroundLanguage[]>("/api/v1/me/playgrounds/languages"),
  create: (body: CodePlaygroundInput) =>
    apiFetch<CodePlayground>("/api/v1/me/playgrounds", json("POST", body)),
  update: (id: number | string, body: CodePlaygroundInput) =>
    apiFetch<CodePlayground>(`/api/v1/me/playgrounds/${encodeURIComponent(String(id))}`, json("PUT", body)),
  remove: (id: number | string) =>
    apiFetch<unknown>(`/api/v1/me/playgrounds/${encodeURIComponent(String(id))}`, json("DELETE")),
  /** Run the SAVED playground (editor saves/flushes first). */
  run: (id: number | string) =>
    apiFetch<PlaygroundRunResult>(
      `/api/v1/me/playgrounds/${encodeURIComponent(String(id))}/run`, json("POST")),
};
