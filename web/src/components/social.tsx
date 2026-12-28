"use client";
import Link from "next/link";
import { brand } from "@/lib/brand";
import { useEffect, useState } from "react";
import { Bookmark, Flag, Heart, Home, MessageCircle, MoreHorizontal, Plus, Trash2, Pencil, User, UserPlus, VolumeX, Ban } from "lucide-react";
import { useAuth } from "@/lib/auth";
import { socialApi, socialSafetyApi, type ReportReason, type ReportTargetType, type SocialPost, type SuggestedPerson } from "@/lib/social";
import { safeHttpUrl, safeImageUrl } from "@/lib/safe-url";

export function SocialBottomNav(){
 const {user}=useAuth();
 const items=[{href:"/home",label:"Home",icon:Home},{href:"/social/create",label:"Create",icon:Plus},{href:"/social#saved",label:"Saved",icon:Bookmark},{href:user?`/u/${user.username}/posts`:"/login",label:user?"Profile":"Login",icon:User}];
 return <nav aria-label="Social" className="fixed inset-x-0 bottom-0 z-40 border-t border-line bg-surface/95 backdrop-blur sm:hidden">
  <div className="grid grid-cols-4">{items.map(i=><Link key={i.label} href={i.href} className="flex min-h-14 flex-col items-center justify-center gap-0.5 text-[11px] font-medium text-muted hover:text-accent"><i.icon size={20}/>{i.label}</Link>)}</div></nav>;
}
export function SocialShell({children}:{children:React.ReactNode}){
 return <main id="main-content" tabIndex={-1} className="mx-auto w-full max-w-3xl px-4 pb-24 pt-8 sm:px-6 sm:pb-12 lg:px-12">
  <div className="mb-6 flex items-center justify-between gap-3"><Link href="/home" className="text-xl font-bold text-ink">{brand.name} Social</Link>
  <Link href="/social/create" className="btn-primary hidden sm:inline-flex"><Plus size={16}/>Create post</Link></div>{children}<SocialBottomNav/></main>;
}
export function PostCard({post:initial,onDeleted,commentCountOverride}:{post:SocialPost;onDeleted?:(id:string|number)=>void;commentCountOverride?:number}){
 const [post,setPost]=useState(initial);
 useEffect(()=>{setPost(initial)},[initial]);const {user}=useAuth();const [err,setErr]=useState("");
 const own=user?.username===post.author.username;
 async function act(fn:()=>Promise<SocialPost>){try{setPost(await fn())}catch(e){setErr(e instanceof Error?e.message:"Failed")}}
 return <article className="panel space-y-3">
  <header className="flex flex-wrap items-center gap-2 text-sm"><Link className="font-semibold text-ink hover:text-accent" href={`/u/${post.author.username}/posts`}>{post.author.displayName||post.author.username}</Link>
  <span className="text-muted">@{post.author.username}</span><span className="badge">{post.visibility==="PUBLIC"?"Public":"Followers"}</span>
  <time className="text-xs text-faint">{new Date(post.createdAt).toLocaleString()}</time>
  {!own&&user&&<span className="ml-auto"><SafetyMenu username={post.author.username} targetType="POST" targetId={post.id} onHidden={()=>onDeleted?.(post.id)}/></span>}
  {own&&<span className="ml-auto flex gap-1"><Link aria-label="Edit post" className="btn-ghost !min-h-9 !px-2" href={`/social/create?edit=${post.id}`}><Pencil size={15}/></Link>
  <button aria-label="Delete post" className="btn-ghost !min-h-9 !px-2" onClick={async()=>{if(!confirm("Delete this post?"))return;await socialApi.remove(post.id);onDeleted?.(post.id)}}><Trash2 size={15}/></button></span>}</header>
  {post.body&&<p className="whitespace-pre-wrap break-words text-[15px] leading-7 text-ink"><RichText text={post.body}/></p>}
  {!!post.interests?.length&&<div className="flex flex-wrap gap-1.5">{post.interests.map(i=><span key={i} className="badge">{i}</span>)}</div>}
  {post.type==="IMAGE"&&safeImageUrl(post.imageUrl)&&/* eslint-disable-next-line @next/next/no-img-element */<img src={safeImageUrl(post.imageUrl)??undefined} alt="" loading="lazy" decoding="async" className="max-h-[32rem] w-full rounded-xl object-contain"/>}
  {post.type==="CODE"&&<div><span className="badge">{post.codeLanguage||"code"}</span><pre className="mt-2 overflow-x-auto rounded-xl bg-bg p-4 text-sm text-ink"><code>{post.codeBody}</code></pre></div>}
  {post.type==="PROJECT_LINK"&&safeHttpUrl(post.linkUrl)&&<a href={safeHttpUrl(post.linkUrl)??undefined} target="_blank" rel="noopener noreferrer" className="block break-all rounded-xl border border-line p-4 font-medium text-accent hover:underline">{post.linkUrl}<span className="sr-only"> (opens in a new tab)</span></a>}
  {err&&<p className="text-sm text-danger">{err}</p>}
  <footer className="flex gap-2 border-t border-line pt-3">
   <button aria-label={post.likedByMe?"Unlike post":"Like post"} aria-pressed={post.likedByMe} className={`btn-ghost !min-h-10 ${post.likedByMe?"!text-[#007A74]":""}`} onClick={()=>user?act(()=>socialApi.like(post.id,!post.likedByMe)):location.assign("/login")}><Heart size={16} fill={post.likedByMe?"currentColor":"none"}/>{post.likeCount}</button>
   <Link aria-label="View comments" className="btn-ghost !min-h-10" href={`/p/${post.id}`}><MessageCircle size={16}/>{commentCountOverride??post.commentCount}</Link>
   <button aria-label={post.savedByMe?"Remove from saved":"Save post"} aria-pressed={post.savedByMe} className={`btn-ghost !min-h-10 ${post.savedByMe?"!text-[#007A74]":""}`} onClick={()=>user?act(()=>socialApi.save(post.id,!post.savedByMe)):location.assign("/login")}><Bookmark size={16} fill={post.savedByMe?"currentColor":"none"}/>{post.saveCount}</button>
  </footer></article>;
}
export function PostList({posts,empty}:{posts:SocialPost[];empty:string}){
 // Derive from props: posts arrive async after mount, so copying them
 // into useState once left the list permanently empty (live bug).
 const [deleted,setDeleted]=useState<Set<string>>(new Set());
 const list=(Array.isArray(posts)?posts:[]).filter(p=>!deleted.has(String(p.id)));
 if(!list.length)return <div className="panel text-center text-muted">{empty}</div>;
 return <div className="space-y-4">{list.map(p=><PostCard key={p.id} post={p} onDeleted={id=>setDeleted(x=>new Set(x).add(String(id)))}/>)}</div>;
}

/** XSS-safe rich text: plain text with #hashtag (search) and @mention
 *  (profile) links built only from validated tokens. */
export function RichText({text}:{text:string}){
 const parts=text.split(/(?<![\w#])#[A-Za-z][A-Za-z0-9_-]{0,49}|(?<![\w@])@[a-z0-9_]{3,30}/g);
 const tokens=text.match(/(?<![\w#])#[A-Za-z][A-Za-z0-9_-]{0,49}|(?<![\w@])@[a-z0-9_]{3,30}/g)??[];
 return <>{parts.map((part,i)=><span key={i}>{part}{tokens[i]&&(tokens[i].startsWith("#")
   ?<Link className="font-medium text-accent hover:underline" href={`/search?q=${encodeURIComponent(tokens[i].slice(1))}`}>{tokens[i]}</Link>
   :<Link className="font-medium text-accent hover:underline" href={`/u/${tokens[i].slice(1)}/posts`}>{tokens[i]}</Link>)}</span>)}</>;
}

const REASONS:{id:ReportReason;label:string}[]=[
 {id:"SPAM",label:"Spam"},{id:"HARASSMENT",label:"Harassment"},{id:"HATE",label:"Hate speech"},
 {id:"VIOLENCE",label:"Violence"},{id:"SEXUAL",label:"Sexual content"},{id:"IMPERSONATION",label:"Impersonation"},{id:"OTHER",label:"Other"}];
/** Report / mute / block menu for another user's post or comment.
 *  Blocking hides both directions server-side; muting hides their
 *  posts from your feed and stops their notifications to you. */
export function SafetyMenu({username,targetType,targetId,onHidden}:{username:string;targetType:ReportTargetType;targetId?:string|number;onHidden?:()=>void}){
 const [open,setOpen]=useState(false);const [reporting,setReporting]=useState(false);
 const [reason,setReason]=useState<ReportReason>("SPAM");const [msg,setMsg]=useState("");const [busy,setBusy]=useState(false);
 async function run(fn:()=>Promise<unknown>,done:string,hide=false){
  setBusy(true);setMsg("");
  try{await fn();setMsg(done);if(hide){setOpen(false);onHidden?.()}}
  catch(e){setMsg(e instanceof Error?e.message:"Failed")}finally{setBusy(false)}}
 return <span className="relative inline-block text-left">
  <button aria-label={`More actions for @${username}`} aria-expanded={open} className="btn-ghost !min-h-9 !px-2" onClick={()=>setOpen(o=>!o)}><MoreHorizontal size={16}/></button>
  {open&&<span className="absolute right-0 z-30 mt-1 block w-64 rounded-xl border border-line bg-surface p-2 shadow-lg">
   {!reporting?<>
    <button disabled={busy} className="btn-ghost w-full !justify-start" onClick={()=>setReporting(true)}><Flag size={15}/>Report</button>
    <button disabled={busy} className="btn-ghost w-full !justify-start" onClick={()=>run(()=>socialSafetyApi.mute(username,true),`Muted @${username}. Their posts leave your feed.`,true)}><VolumeX size={15}/>Mute @{username}</button>
    <button disabled={busy} className="btn-ghost w-full !justify-start !text-danger" onClick={()=>{if(confirm(`Block @${username}? They will not see your posts and you will not see theirs.`))run(()=>socialSafetyApi.block(username,true),`Blocked @${username}.`,true)}}><Ban size={15}/>Block @{username}</button>
   </>:<span className="block space-y-2 p-1">
    <label className="block text-xs font-medium text-muted">Reason
     <select aria-label="Report reason" className="input mt-1 w-full" value={reason} onChange={e=>setReason(e.target.value as ReportReason)}>
      {REASONS.map(r=><option key={r.id} value={r.id}>{r.label}</option>)}</select></label>
    <span className="flex gap-2">
     <button disabled={busy} className="btn-primary flex-1" onClick={()=>run(()=>socialSafetyApi.report({targetType,targetId,username:targetType==="USER"?username:undefined,reason}),"Report sent. Thank you.")}>Send report</button>
     <button disabled={busy} className="btn-ghost" onClick={()=>setReporting(false)}>Cancel</button></span>
   </span>}
   {msg&&<span role="status" className="block px-2 py-1 text-xs text-muted">{msg}</span>}
  </span>}
 </span>;
}
export function SuggestedPeople(){
 const {user}=useAuth();const [people,setPeople]=useState<SuggestedPerson[]>([]);const [followed,setFollowed]=useState<Set<string>>(new Set());
 useEffect(()=>{if(!user)return;let live=true;
  socialSafetyApi.suggested(8).then(p=>{if(live)setPeople(p)}).catch(()=>{});
  return ()=>{live=false}},[user]);
 if(!user||!people.length)return null;
 return <section className="panel mb-6" aria-label="Suggested people">
  <h2 className="h-card mb-3">Suggested people</h2>
  <ul className="space-y-3">{people.map(p=><li key={p.username} className="flex flex-wrap items-center gap-2">
   <span className="min-w-0 flex-1"><Link className="font-semibold text-ink hover:text-accent" href={`/u/${p.username}/posts`}>{p.displayName||p.username}</Link>
   <span className="block truncate text-xs text-muted">@{p.username}{p.reason?` · ${p.reason}`:""}{p.sharedInterests?.length?` · ${p.sharedInterests.join(", ")}`:""}</span></span>
   <button disabled={followed.has(p.username)} className={followed.has(p.username)?"btn-ghost !min-h-9":"btn-primary !min-h-9"}
    onClick={async()=>{try{await socialApi.follow(p.username);setFollowed(x=>new Set(x).add(p.username))}catch{/* keep state honest */}}}>
    <UserPlus size={15}/>{followed.has(p.username)?"Following":"Follow"}</button>
  </li>)}</ul></section>;
}
