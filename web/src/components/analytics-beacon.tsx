"use client";

/**
 * VEYRA Phase 5 — public page-view beacon
 * (POST /api/v1/public/analytics/beacon) for /u/{username}
 * (including portfolio slug pages) and /b/{slug}.
 *
 * Privacy/robustness rules:
 * - pathname only, never the query string or hash;
 * - referrer reduced to origin+path (no query);
 * - honours Do Not Track;
 * - same path re-mounted within 5s (React Strict Mode double
 *   effects, instant back/forward) counts once;
 * - fire-and-forget: failures are swallowed in sendAnalyticsBeacon.
 */
import { useEffect } from "react";
import { sendAnalyticsBeacon } from "@/lib/api";

const lastSentAt = new Map<string, number>();
const DEDUPE_MS = 5_000;

export function AnalyticsBeacon({
  pageType,
  username,
  slug,
}: {
  pageType: "PROFILE" | "BUSINESS";
  username?: string;
  slug?: string;
}) {
  useEffect(() => {
    if (typeof window === "undefined") return;
    if (navigator.doNotTrack === "1") return;

    const path = window.location.pathname;
    const now = Date.now();
    if (now - (lastSentAt.get(path) ?? 0) < DEDUPE_MS) return;
    lastSentAt.set(path, now);

    let referrer: string | undefined;
    try {
      if (document.referrer) {
        const url = new URL(document.referrer);
        // Same-site navigation is not an external referrer; the
        // query string is never sent.
        if (url.host && url.host !== window.location.host) {
          referrer = `${url.origin}${url.pathname}`;
        }
      }
    } catch {
      /* malformed referrer — omit it */
    }

    sendAnalyticsBeacon({
      eventType: pageType === "PROFILE" ? "PROFILE_VIEW" : "PAGE_VIEW",
      pageSlug: path,
      ...(pageType === "PROFILE" && username ? { username } : {}),
      ...(referrer ? { referrer } : {}),
    });
  }, [pageType, username, slug]);

  return null;
}
