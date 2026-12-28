import { API_BASE } from "@/lib/api";

/** Phase 23: per-user connected-platform activity (server-cached). */
export interface GithubActivity {
  username?: string; profileUrl?: string; followers?: number;
  publicRepos?: number; totalStars?: number;
  heatmap?: { date: string; count: number }[];
  recent?: { type?: string; repo?: string; createdAt?: string }[];
}
export interface LeetCodeActivity {
  username?: string; profileUrl?: string; totalSolved?: number;
  easySolved?: number; mediumSolved?: number; hardSolved?: number; ranking?: number;
}
export interface GfgActivity {
  username?: string; profileUrl?: string; score?: number; problemsSolved?: number;
}
export interface PublicActivity {
  providers: { github?: GithubActivity; leetcode?: LeetCodeActivity; gfg?: GfgActivity };
  fetchedAt?: string;
}

/** Graceful: any failure -> null, cards simply hide. */
export async function fetchPublicActivity(username: string): Promise<PublicActivity | null> {
  try {
    const res = await fetch(
      `${API_BASE}/api/v1/public/u/${encodeURIComponent(username)}/activity`,
      { headers: { Accept: "application/json" }, next: { revalidate: 3600 }, signal: AbortSignal.timeout(8000) },
    );
    if (!res.ok) return null;
    const body = (await res.json().catch(() => null)) as { data?: PublicActivity } | null;
    const data = body?.data;
    if (!data || typeof data !== "object" || !data.providers) return null;
    return data;
  } catch {
    return null;
  }
}
