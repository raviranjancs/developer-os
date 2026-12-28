"use client";
import { use, useEffect, useState } from "react";
import Link from "next/link";
import { useAuth } from "@/lib/auth";
import { socialApi, type SocialAuthor, type SocialPost } from "@/lib/social";
import { PostList, SocialShell } from "@/components/social";
export default function UserPosts({params}:{params:Promise<{username:string}>}){
 const {username}=use(params);const {user}=useAuth();const [posts,setPosts]=useState<SocialPost[]>([]);
 const [followers,setFollowers]=useState<SocialAuthor[]>([]);const [following,setFollowing]=useState<SocialAuthor[]>([]);
 const [isFollowing,setIsFollowing]=useState(false);const [err,setErr]=useState("");
 useEffect(()=>{Promise.all([socialApi.userPosts(username),socialApi.followers(username),socialApi.following(username)])
  .then(([p,f,g])=>{setPosts(p??[]);setFollowers(f??[]);setFollowing(g??[]);
   if(user)setIsFollowing((f??[]).some(x=>x.username===user.username))}).catch(e=>setErr(e.message))},[username,user]);
 const own=user?.username===username;
 return <SocialShell><header className="panel mb-4"><h1 className="h-section">@{username}</h1>
 <p className="body-copy mt-1">{followers.length} followers · {following.length} following · {posts.length} posts</p>
 <div className="mt-3 flex flex-wrap gap-2"><Link className="btn-ghost" href={`/u/${username}`}>Portfolio</Link>
 {!own&&(user?<button className="btn-primary" onClick={async()=>{const r=isFollowing?await socialApi.unfollow(username):await socialApi.follow(username);
  setIsFollowing(r.following);const f=await socialApi.followers(username);setFollowers(f??[])}}>{isFollowing?"Unfollow":"Follow"}</button>
 :<Link className="btn-primary" href="/login">Log in to follow</Link>)}</div></header>
 {err&&<p className="mb-4 text-danger">{err}</p>}<PostList posts={posts} empty="No posts visible to you yet."/></SocialShell>;
}
