"use client";
import { useEffect, useState } from "react";
import { brand } from "@/lib/brand";
import Link from "next/link";
import { useAuth } from "@/lib/auth";
import { socialApi, type SocialPost } from "@/lib/social";
import { PostList, SocialShell } from "@/components/social";
import { InterestPicker } from "@/components/interests";
export default function SocialPage(){
 const {user,loading}=useAuth();const [mine,setMine]=useState<SocialPost[]>([]);const [saved,setSaved]=useState<SocialPost[]>([]);
 const [settings,setSettings]=useState<{source:string;enabled:boolean}[]>([]);const [err,setErr]=useState("");
 useEffect(()=>{if(!user)return;let live=true;
  // Independent loads: one failing request must not blank My posts.
  socialApi.myPosts().then(a=>{if(live)setMine(Array.isArray(a)?a:[])}).catch(e=>{if(live)setErr(e.message)});
  socialApi.saved().then(b=>{if(live)setSaved(Array.isArray(b)?b:[])}).catch(()=>{});
  socialApi.autoshare().then(c=>{if(live)setSettings(c?.settings??[])}).catch(()=>{});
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
 </SocialShell>;
}
