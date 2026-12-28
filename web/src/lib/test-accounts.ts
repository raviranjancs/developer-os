/**
 * Test/demo accounts kept out of search indexes + sitemap.
 * Configure with NEXT_PUBLIC_NOINDEX_USERNAMES="alice,bob" (comma list);
 * shilptest is always included as the built-in demo account.
 */
const DEFAULT_NOINDEX = ["shilptest"];
export function isNoindexUsername(username: string): boolean {
  const extra = (process.env.NEXT_PUBLIC_NOINDEX_USERNAMES ?? "")
    .split(",").map((s) => s.trim().toLowerCase()).filter(Boolean);
  return [...DEFAULT_NOINDEX, ...extra].includes(username.trim().toLowerCase());
}
