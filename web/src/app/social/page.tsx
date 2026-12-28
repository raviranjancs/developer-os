"use client";
import { useEffect, useState } from "react";
import { brand } from "@/lib/brand";
import Link from "next/link";
import { useAuth } from "@/lib/auth";
import { socialApi, socialSafetyApi, type SocialAuthor, type SocialPost, type SocialReport } from "@/lib/social";
import { PostList, SocialShell } from "@/components/social";
import { InterestPicker } from "@/components/interests";
export default function SocialPage(){
 const {user,loading}=useAuth();const [mine,setMine]=useState<SocialPost[]>([]);const [saved,setSaved]=useState<SocialPost[]>([]);
 const [settings,setSettings]=useState<{source:string;enabled:boolean}[]>([]);const [err,setErr]=useState("");const [blocked,setBlocked]=useState<SocialAuthor[]>([]);const [muted,setMuted]=useState<SocialAuthor[]>([]);const [reports,setReports]=useState<SocialReport[]>([]);
 useEffect(()=>{if(!user)return;let live=true;
  // Independent loads: one failing request must not blank My posts.
  socialApi.myPosts().then(a=>{if(live)setMine(Array.isArray(a)?a:[])}).catch(e=>{if(live)setErr(e.message)});
  socialApi.saved().then(b=>{if(live)setSaved(Array.isArray(b)?b:[])}).catch(()=>{});
  socialApi.autoshare().then(c=>{if(live)setSettings(c?.settings??[])}).catch(()=>{});
  socialSafetyApi.blocks().then(b=>{if(live)setBlocked(b)}).catch(()=>{});
  socialSafetyApi.mutes().then(m=>{if(live)setMuted(m)}).catch(()=>{});
  socialSafetyApi.myReports().then(r=>{if(live)setReports(r)}).catch(()=>{});
  return ()=>{live=false}},[user]);
 if(loading)return <SocialShell><p className="text-muted">Loading…</p></SocialShell>;
 if(!user)return <SocialShell><div className="panel text-center"><h1 className="h-section">{brand.name} Social</h1><p className="body-copy mt-2">Log in to post, follow people, like and save.</p><Link className="btn-primary mt-4" href="/login">Log in</Link></div></SocialShell>;
 return <SocialShell><h1 className="h-section mb-4">My posts</h1>{err&&<p className="mb-4 text-danger">{err}</p>}
 <PostList posts={mine} empty="No posts yet. Create your first post."/>
 <h2 id="saved" className="h-section mb-4 mt-10">Saved</h2><PostList posts={saved} empty="No saved posts yet."/>
 <section className="panel mt-10"><h2 className="h-card">Your interests</h2><p className="body-copy mt-1">Used only to rank your For You feed.</p><div className="mt-4"><InterestPicker/></div></section>
 <section className="panel mt-10"><h2 className="h-card">Auto-share (opt-in)</h2><p className="body-copy mt-1">Off by default. Nothing is posted automatically unless you enable a source.</p>
 <div className="mt-4 space-y-3">{settings.map(s=><label key={s.source} className="flex items-center justify-between gap-3 text-sm text-ink">{s.source.replaceAll("_"," ")}
 <input type="checkbox" checked={s.enabled} className="h-5 w-5 accent-[#007A74]" onChange={async e=>{const next=settings.map(x=>x.source===s.source?{...x,enabled:e.target.checked}:x);setSettings(next);try{const r=await socialApi.setAutoshare(next);setSettings(r.settings)}catch(err){setErr(err instanceof Error?err.message:"Failed")}}} /></label>)}</div></section>
 <section className="panel mt-10"><h2 className="h-card">Blocked &amp; muted</h2>
 <p className="body-copy mt-1">Blocked people cannot see your posts and you cannot see theirs. Muted people leave your feed and their notifications to you stop. Both lists are private.</p>
 <h3 className="mt-4 text-sm font-semibold text-ink">Blocked ({blocked.length})</h3>
 {blocked.length?blocked.map(b=><div key={b.username} className="mt-2 flex items-center justify-between gap-3 text-sm"><span className="text-ink">@{b.username}</span>
 <button className="btn-ghost !min-h-9" onClick={async()=>{await socialSafetyApi.block(b.username,false);setBlocked(x=>x.filter(y=>y.username!==b.username))}}>Unblock</button></div>):<p className="mt-1 text-sm text-muted">No one blocked.</p>}
 <h3 className="mt-4 text-sm font-semibold text-ink">Muted ({muted.length})</h3>
 {muted.length?muted.map(m=><div key={m.username} className="mt-2 flex items-center justify-between gap-3 text-sm"><span className="text-ink">@{m.username}</span>
 <button className="btn-ghost !min-h-9" onClick={async()=>{await socialSafetyApi.mute(m.username,false);setMuted(x=>x.filter(y=>y.username!==m.username))}}>Unmute</button></div>):<p className="mt-1 text-sm text-muted">No one muted.</p>}
 </section>
 <section className="panel mt-10"><h2 className="h-card">My reports</h2>
 {reports.length?reports.map(r=><p key={r.id} className="mt-2 text-sm text-muted">{r.targetType} · {r.reason} · <span className="badge">{r.status}</span> · {new Date(r.createdAt).toLocaleDateString()}</p>):<p className="body-copy mt-1">You have not reported anything.</p>}
 </section>
 </SocialShell>;
}
