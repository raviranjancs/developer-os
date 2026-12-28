import { apiFetch } from "./api";
export type PostType="TEXT"|"IMAGE"|"CODE"|"PROJECT_LINK";
export type Visibility="PUBLIC"|"FOLLOWERS";
export interface SocialAuthor{username:string;displayName?:string|null;avatarUrl?:string|null}
export interface SocialPost{id:number|string;author:SocialAuthor;type:PostType;body?:string|null;imageUrl?:string|null;codeLanguage?:string|null;codeBody?:string|null;projectId?:number|string|null;linkUrl?:string|null;visibility:Visibility;likeCount:number;commentCount:number;saveCount:number;likedByMe?:boolean;savedByMe?:boolean;createdAt:string;updatedAt?:string;hashtags?:string[];mentions?:string[];interests?:string[]}
export interface SocialComment{id:number|string;postId:number|string;author:SocialAuthor;body:string;createdAt:string;updatedAt?:string}
export interface PostInput{type:PostType;body?:string;imageUrl?:string;codeLanguage?:string;codeBody?:string;projectId?:number|string;linkUrl?:string;visibility:Visibility;interestSlugs?:string[]}
export interface Interest{slug:string;label:string}
export type FeedTab="following"|"for-you"|"latest";
export interface FeedPage{tab:string;items:SocialPost[];nextCursor:string|null}
const asList=<T,>(v:T[]|null|undefined):T[]=>Array.isArray(v)?v:[];
export const socialApi={
 myPosts:async()=>asList(await apiFetch<SocialPost[]>("/api/v1/me/posts")),
 create:(b:PostInput)=>apiFetch<SocialPost>("/api/v1/me/posts",{method:"POST",body:JSON.stringify(b)}),
 update:(id:string|number,b:Partial<PostInput>)=>apiFetch<SocialPost>(`/api/v1/me/posts/${id}`,{method:"PATCH",body:JSON.stringify(b)}),
 remove:(id:string|number)=>apiFetch<void>(`/api/v1/me/posts/${id}`,{method:"DELETE"}),
 get:(id:string)=>apiFetch<SocialPost>(`/api/v1/public/posts/${encodeURIComponent(id)}`),
 userPosts:async(u:string)=>asList(await apiFetch<SocialPost[]>(`/api/v1/public/u/${encodeURIComponent(u)}/posts`)),
 follow:(u:string)=>apiFetch<{username:string;following:boolean;followerCount:number;followingCount:number}>(`/api/v1/me/follows/${encodeURIComponent(u)}`,{method:"POST"}),
 unfollow:(u:string)=>apiFetch<{username:string;following:boolean;followerCount:number;followingCount:number}>(`/api/v1/me/follows/${encodeURIComponent(u)}`,{method:"DELETE"}),
 followers:(u:string)=>apiFetch<SocialAuthor[]>(`/api/v1/public/u/${encodeURIComponent(u)}/followers`),
 following:(u:string)=>apiFetch<SocialAuthor[]>(`/api/v1/public/u/${encodeURIComponent(u)}/following`),
 like:(id:string|number,on:boolean)=>apiFetch<SocialPost>(`/api/v1/me/posts/${id}/like`,{method:on?"POST":"DELETE"}),
 save:(id:string|number,on:boolean)=>apiFetch<SocialPost>(`/api/v1/me/posts/${id}/save`,{method:on?"POST":"DELETE"}),
 saved:async()=>asList(await apiFetch<SocialPost[]>("/api/v1/me/saved-posts")),
 comments:async(id:string)=>asList(await apiFetch<SocialComment[]>(`/api/v1/public/posts/${encodeURIComponent(id)}/comments`)),
 addComment:(id:string|number,body:string)=>apiFetch<SocialComment>(`/api/v1/me/posts/${id}/comments`,{method:"POST",body:JSON.stringify({body})}),
 editComment:(id:string|number,body:string)=>apiFetch<SocialComment>(`/api/v1/me/comments/${id}`,{method:"PATCH",body:JSON.stringify({body})}),
 deleteComment:(id:string|number)=>apiFetch<void>(`/api/v1/me/comments/${id}`,{method:"DELETE"}),
 feed:(tab:FeedTab,cursor?:string|null,loggedIn=true)=>apiFetch<FeedPage>(`${loggedIn?"/api/v1/me/feed":"/api/v1/public/feed"}?tab=${tab}&limit=20${cursor?`&cursor=${encodeURIComponent(cursor)}`:""}`),
 interests:async()=>asList(await apiFetch<Interest[]>("/api/v1/public/interests")),
 myInterests:()=>apiFetch<{catalogue:Interest[];selected:string[]}>("/api/v1/me/interests"),
 setInterests:(slugs:string[])=>apiFetch<{catalogue:Interest[];selected:string[]}>("/api/v1/me/interests",{method:"PUT",body:JSON.stringify({slugs})}),
 autoshare:()=>apiFetch<{settings:{source:string;enabled:boolean}[]}>("/api/v1/me/social/autoshare"),
 setAutoshare:(settings:{source:string;enabled:boolean}[])=>apiFetch<{settings:{source:string;enabled:boolean}[]}>("/api/v1/me/social/autoshare",{method:"PUT",body:JSON.stringify({settings})}),
};

// ---- Social C+D: suggested people, report/block/mute, moderation ----
export interface SuggestedPerson{username:string;displayName?:string|null;avatarUrl?:string|null;reason?:string|null;sharedInterests?:string[];followerCount?:number}
export type ReportTargetType="POST"|"COMMENT"|"USER";
export type ReportReason="SPAM"|"HARASSMENT"|"HATE"|"VIOLENCE"|"SEXUAL"|"IMPERSONATION"|"OTHER";
export interface SocialReport{id:string|number;targetType:string;targetId?:string|number|null;reportedUsername?:string|null;reporterUsername?:string|null;reason:string;details?:string|null;preview?:string|null;status:string;action?:string|null;createdAt:string}
export const socialSafetyApi={
 suggested:async(limit=8)=>asList(await apiFetch<SuggestedPerson[]>(`/api/v1/me/suggested-people?limit=${limit}`)),
 block:(u:string,on:boolean)=>apiFetch<{username:string;blocked:boolean}>(`/api/v1/me/blocks/${encodeURIComponent(u)}`,{method:on?"POST":"DELETE"}),
 blocks:async()=>asList(await apiFetch<SocialAuthor[]>("/api/v1/me/blocks")),
 mute:(u:string,on:boolean)=>apiFetch<{username:string;muted:boolean}>(`/api/v1/me/mutes/${encodeURIComponent(u)}`,{method:on?"POST":"DELETE"}),
 mutes:async()=>asList(await apiFetch<SocialAuthor[]>("/api/v1/me/mutes")),
 report:(b:{targetType:ReportTargetType;targetId?:string|number;username?:string;reason:ReportReason;details?:string})=>apiFetch<SocialReport>("/api/v1/me/reports",{method:"POST",body:JSON.stringify(b)}),
 myReports:async()=>asList(await apiFetch<SocialReport[]>("/api/v1/me/reports")),
 adminReports:async(status="OPEN")=>asList(await apiFetch<SocialReport[]>(`/api/v1/super-admin/social/reports?status=${encodeURIComponent(status)}`)),
 adminAction:(id:string|number,action:"DISMISS"|"REMOVE_CONTENT"|"SUSPEND_USER")=>apiFetch<SocialReport>(`/api/v1/super-admin/social/reports/${id}/action`,{method:"POST",body:JSON.stringify({action})}),
 deleteAccount:(password:string,confirmUsername:string)=>apiFetch<void>("/api/v1/me/account",{method:"DELETE",body:JSON.stringify({password,confirmUsername})}),
};
