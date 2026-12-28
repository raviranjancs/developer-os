"use client";
import { Suspense, useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { useAuth } from "@/lib/auth";
import { socialApi, type FeedTab, type SocialPost } from "@/lib/social";
import { PostList, SocialShell, SuggestedPeople } from "@/components/social";
import { InterestPicker } from "@/components/interests";

const TABS: { id: FeedTab; label: string }[] = [
  { id: "for-you", label: "For You" },
  { id: "following", label: "Following" },
  { id: "latest", label: "Latest" },
];

function HomeFeed() {
  const { user, loading } = useAuth();
  const params = useSearchParams();
  const [tab, setTab] = useState<FeedTab>("for-you");
  const [posts, setPosts] = useState<SocialPost[]>([]);
  const [cursor, setCursor] = useState<string | null>(null);
  const [err, setErr] = useState("");
  const [busy, setBusy] = useState(false);
  const showInterests = params.get("interests") === "1";

  const load = useCallback(async (t: FeedTab, cur: string | null, append: boolean) => {
    setBusy(true); setErr("");
    try {
      const page = await socialApi.feed(t, cur, !!user);
      setPosts((prev) => append ? [...prev, ...(page.items ?? [])] : (page.items ?? []));
      setCursor(page.nextCursor ?? null);
    } catch (e) {
      setErr(e instanceof Error ? e.message : "Could not load feed");
      if (!append) setPosts([]);
    } finally { setBusy(false); }
  }, [user]);

  useEffect(() => {
    if (loading) return;
    const t = !user && tab === "following" ? "latest" : tab;
    if (t !== tab) setTab(t);
    load(t, null, false);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tab, user, loading]);

  return (
    <SocialShell>
      <h1 className="h-section mb-4">Home</h1>
      {showInterests && user && (
        <section className="panel mb-6">
          <h2 className="h-card">Pick your interests</h2>
          <p className="body-copy mt-1">They shape your For You feed. You can change them anytime in Social settings.</p>
          <div className="mt-4"><InterestPicker onSaved={() => load("for-you", null, false)} /></div>
        </section>
      )}
      <SuggestedPeople/>
      <div className="mb-5 flex gap-2" role="tablist" aria-label="Feed">
        {TABS.map((t) => (
          <button key={t.id} role="tab" aria-selected={tab === t.id}
            onClick={() => setTab(t.id)}
            className={tab === t.id ? "btn-primary" : "btn-ghost"}>
            {t.label}
          </button>
        ))}
      </div>
      {!user && tab !== "following" && (
        <p className="mb-4 text-sm text-muted">
          <Link className="text-accent hover:underline" href="/login">Log in</Link> to follow people and personalise For You.
        </p>
      )}
      {err && <p className="mb-4 text-danger">{err}</p>}
      {busy && posts.length === 0
        ? <p className="text-muted">Loading…</p>
        : <PostList posts={posts} empty={
            tab === "following"
              ? "No posts from people you follow yet. Find people in Search and follow them."
              : "No posts yet. Create the first post."} />}
      {cursor && (
        <button className="btn-ghost mt-6 w-full" disabled={busy}
          onClick={() => load(tab, cursor, true)}>
          {busy ? "Loading…" : "Load more"}
        </button>
      )}
    </SocialShell>
  );
}

export default function Page() {
  return <Suspense><HomeFeed /></Suspense>;
}
