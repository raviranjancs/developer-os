"use client";
import { Suspense, useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { useAuth } from "@/lib/auth";
import { socialApi, type Interest, type PostType, type Visibility } from "@/lib/social";
import { SocialShell } from "@/components/social";
function Editor(){
 const {user,loading}=useAuth();const router=useRouter();const edit=useSearchParams().get("edit");
 const [type,setType]=useState<PostType>("TEXT");const [body,setBody]=useState("");const [imageUrl,setImageUrl]=useState("");
 const [codeLanguage,setCodeLanguage]=useState("");const [codeBody,setCodeBody]=useState("");const [linkUrl,setLinkUrl]=useState("");
 const [visibility,setVisibility]=useState<Visibility>("PUBLIC");const [catalogue,setCatalogue]=useState<Interest[]>([]);const [interestSlugs,setInterestSlugs]=useState<string[]>([]);const [err,setErr]=useState("");const [busy,setBusy]=useState(false);
 useEffect(()=>{socialApi.interests().then(setCatalogue).catch(()=>{})},[]);
 useEffect(()=>{if(!edit||!user)return;socialApi.myPosts().then(ps=>{const p=ps.find(x=>String(x.id)===edit);if(!p)return;
  setType(p.type);setBody(p.body??"");setImageUrl(p.imageUrl??"");setCodeLanguage(p.codeLanguage??"");setCodeBody(p.codeBody??"");setLinkUrl(p.linkUrl??"");setVisibility(p.visibility);setInterestSlugs(p.interests??[])}).catch(e=>setErr(e.message))},[edit,user]);
 if(loading)return <SocialShell><p className="text-muted">Loading…</p></SocialShell>;
 if(!user)return <SocialShell><p className="panel">Please <a className="text-accent underline" href="/login">log in</a> to create a post.</p></SocialShell>;
 async function onFile(f:File|undefined){if(!f)return;
  if(!["image/png","image/jpeg","image/webp","image/gif"].includes(f.type)){setErr("Image must be PNG, JPEG, WebP or GIF.");return}
  if(f.size>2*1024*1024){setErr("Image must be 2MB or smaller.");return}
  const r=new FileReader();r.onload=()=>setImageUrl(String(r.result));r.readAsDataURL(f)}
 async function submit(){setBusy(true);setErr("");try{
  const input={type,body:body||undefined,imageUrl:type==="IMAGE"?imageUrl||undefined:undefined,codeLanguage:type==="CODE"?codeLanguage||undefined:undefined,codeBody:type==="CODE"?codeBody||undefined:undefined,linkUrl:type==="PROJECT_LINK"?linkUrl||undefined:undefined,visibility,interestSlugs};
  const p=edit?await socialApi.update(edit,input):await socialApi.create(input);router.push(`/p/${p.id}`);
 }catch(e){setErr(e instanceof Error?e.message:"Could not save post")}finally{setBusy(false)}}
 return <SocialShell><h1 className="h-section mb-4">{edit?"Edit post":"Create post"}</h1><div className="panel space-y-4">
 <div><label className="label">Type</label><div className="flex flex-wrap gap-2">{(["TEXT","IMAGE","CODE","PROJECT_LINK"] as PostType[]).map(t=>
  <button key={t} onClick={()=>setType(t)} className={type===t?"btn-primary":"btn-ghost"}>{t.replace("_"," ")}</button>)}</div></div>
 <div><label className="label">Text</label><textarea className="input" rows={4} value={body} onChange={e=>setBody(e.target.value)} placeholder="Share something…"/></div>
 {type==="IMAGE"&&<><div><label className="label">Image URL (https)</label><input className="input" value={imageUrl.startsWith("data:")?"":imageUrl} onChange={e=>setImageUrl(e.target.value)} placeholder="https://…"/></div>
 <div><label className="label">Or upload (PNG/JPEG/WebP/GIF, max 2MB)</label><input type="file" accept="image/png,image/jpeg,image/webp,image/gif" onChange={e=>onFile(e.target.files?.[0])}/></div>
 {imageUrl&&/* eslint-disable-next-line @next/next/no-img-element */<img src={imageUrl} alt="" className="max-h-64 rounded-xl object-contain"/>}</>}
 {type==="CODE"&&<><div><label className="label">Language</label><input className="input" value={codeLanguage} onChange={e=>setCodeLanguage(e.target.value)} placeholder="Java"/></div>
 <div><label className="label">Code</label><textarea className="input font-mono" rows={10} value={codeBody} onChange={e=>setCodeBody(e.target.value)}/></div></>}
 {type==="PROJECT_LINK"&&<div><label className="label">Project link (https)</label><input className="input" value={linkUrl} onChange={e=>setLinkUrl(e.target.value)} placeholder="https://…"/></div>}
 <div><label className="label">Interests (up to 5)</label><div className="flex flex-wrap gap-2">{catalogue.map(i=>{const on=interestSlugs.includes(i.slug);return <button key={i.slug} type="button" aria-pressed={on} onClick={()=>setInterestSlugs(s=>on?s.filter(x=>x!==i.slug):s.length>=5?s:[...s,i.slug])} className={on?"btn-primary !min-h-10":"btn-ghost !min-h-10"}>{i.label}</button>})}</div>
 <p className="mt-1 text-xs text-muted">Tip: #hashtags and @mentions in your text are linked automatically.</p></div>
 <div><label className="label">Visibility</label><select className="input" value={visibility} onChange={e=>setVisibility(e.target.value as Visibility)}>
 <option value="PUBLIC">Public — everyone</option><option value="FOLLOWERS">Followers only</option></select></div>
 {err&&<p className="text-sm text-danger">{err}</p>}
 <button className="btn-primary w-full" disabled={busy} onClick={submit}>{busy?"Saving…":edit?"Save changes":"Publish post"}</button></div></SocialShell>;
}
export default function Page(){return <Suspense><Editor/></Suspense>}
