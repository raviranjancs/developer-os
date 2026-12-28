"use client";
import { use, useEffect, useState } from "react";
import { useAuth } from "@/lib/auth";
import { socialApi, type SocialComment, type SocialPost } from "@/lib/social";
import { PostCard, SafetyMenu, SocialShell } from "@/components/social";
export default function PostPage({params}:{params:Promise<{id:string}>}){
 const {id}=use(params);const {user}=useAuth();const [post,setPost]=useState<SocialPost|null>(null);
 const [comments,setComments]=useState<SocialComment[]>([]);const [commentsLoaded,setCommentsLoaded]=useState(false);const [body,setBody]=useState("");const [err,setErr]=useState("");
 useEffect(()=>{socialApi.get(id).then(setPost).catch(e=>setErr(e.message));
  socialApi.comments(id).then(c=>{setComments(Array.isArray(c)?c:[]);setCommentsLoaded(true)}).catch(()=>{})},[id]);
 if(err)return <SocialShell><p className="panel text-muted">Post not found, or it is visible to followers only.</p></SocialShell>;
 if(!post)return <SocialShell><p className="text-muted">Loading…</p></SocialShell>;
 return <SocialShell><PostCard post={post} commentCountOverride={commentsLoaded?comments.length:undefined}/>
 <section className="panel mt-4"><h2 className="h-card mb-4">Comments ({comments.length})</h2>
 <div className="space-y-4">{comments.map(c=><div key={c.id} className="border-b border-line pb-3">
  <p className="text-sm"><b className="text-ink">{c.author.displayName||c.author.username}</b> <span className="text-muted">@{c.author.username}</span>{user&&user.username!==c.author.username&&<span className="float-right"><SafetyMenu username={c.author.username} targetType="COMMENT" targetId={c.id} onHidden={()=>setComments(x=>x.filter(y=>y.author.username!==c.author.username))}/></span>}</p>
  <p className="mt-1 whitespace-pre-wrap break-words text-[15px] text-ink">{c.body}</p>
  {user?.username===c.author.username&&<div className="mt-2 flex gap-2">
   <button className="btn-ghost !min-h-9" onClick={async()=>{const b=prompt("Edit comment",c.body);if(b==null)return;const u=await socialApi.editComment(c.id,b);setComments(x=>x.map(y=>y.id===c.id?u:y))}}>Edit</button>
   <button className="btn-ghost !min-h-9" onClick={async()=>{if(!confirm("Delete this comment?"))return;await socialApi.deleteComment(c.id);setComments(x=>x.filter(y=>y.id!==c.id))}}>Delete</button></div>}
 </div>)}{!comments.length&&<p className="text-muted">No comments yet.</p>}</div>
 {user?<div className="mt-4 space-y-2"><textarea className="input" rows={3} value={body} onChange={e=>setBody(e.target.value)} placeholder="Write a comment…"/>
 <button className="btn-primary" disabled={!body.trim()} onClick={async()=>{const c=await socialApi.addComment(id,body.trim());setComments(x=>[...x,c]);setBody("")}}>Comment</button></div>
 :<p className="mt-4 text-sm text-muted"><a className="text-accent underline" href="/login">Log in</a> to comment.</p>}
 </section></SocialShell>;
}
