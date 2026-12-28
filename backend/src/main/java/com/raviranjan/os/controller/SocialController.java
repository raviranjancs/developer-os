package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.social.SocialDtos.*;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.FeedService;
import com.raviranjan.os.service.SocialService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Social Phase A (docs/SOCIAL.md §2). Owner endpoints under /api/v1/me/**
 * (ROLE_USER in SecurityConfig), public reads under /api/v1/public/**
 * (GET permitAll; a valid JWT, when sent, still identifies the viewer so
 * FOLLOWERS posts and likedByMe/savedByMe work). Anonymous = public only.
 * All permission/visibility rules live in SocialService.
 */
@RestController
public class SocialController {
    private final SocialService service;
    private final FeedService feed;
    public SocialController(SocialService service, FeedService feed) {
        this.service = service; this.feed = feed;
    }

    private UUID owner(Authentication a) {
        if (a != null && a.getPrincipal() instanceof UserPrincipal p && !p.isAdmin())
            return p.getId();
        throw new AccessDeniedException("User access required");
    }
    /** Viewer for public reads: null when anonymous or admin principal. */
    private UUID viewer(Authentication a) {
        if (a != null && a.getPrincipal() instanceof UserPrincipal p && !p.isAdmin())
            return p.getId();
        return null;
    }
    private ResponseEntity<ApiResponse<Map<String, Object>>> ok() {
        return ResponseEntity.ok(ApiResponse.success("Done", Map.of("ok", true)));
    }

    // ---- own posts ----
    @PostMapping("/api/v1/me/posts")
    public ResponseEntity<ApiResponse<PostDto>> createPost(
            @RequestBody PostRequest req, Authentication a) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.success("Created", service.createPost(owner(a), req)));
    }
    @GetMapping("/api/v1/me/posts")
    public ResponseEntity<ApiResponse<List<PostDto>>> myPosts(Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.myPosts(owner(a))));
    }
    @PatchMapping("/api/v1/me/posts/{id}")
    public ResponseEntity<ApiResponse<PostDto>> updatePost(
            @PathVariable UUID id, @RequestBody PostRequest req, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.updatePost(owner(a), id, req)));
    }
    @DeleteMapping("/api/v1/me/posts/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deletePost(
            @PathVariable UUID id, Authentication a) {
        service.deletePost(owner(a), id); return ok();
    }

    // ---- public post reads (visibility-checked) ----
    @GetMapping("/api/v1/public/posts/{id}")
    public ResponseEntity<ApiResponse<PostDto>> publicPost(
            @PathVariable UUID id, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.publicPost(viewer(a), id)));
    }
    @GetMapping("/api/v1/public/u/{username}/posts")
    public ResponseEntity<ApiResponse<List<PostDto>>> userPosts(
            @PathVariable String username, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.userPosts(viewer(a), username)));
    }

    // ---- follows ----
    @PostMapping("/api/v1/me/follows/{username}")
    public ResponseEntity<ApiResponse<FollowStateDto>> follow(
            @PathVariable String username, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.follow(owner(a), username)));
    }
    @DeleteMapping("/api/v1/me/follows/{username}")
    public ResponseEntity<ApiResponse<FollowStateDto>> unfollow(
            @PathVariable String username, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.unfollow(owner(a), username)));
    }
    @GetMapping("/api/v1/public/u/{username}/followers")
    public ResponseEntity<ApiResponse<List<AuthorDto>>> followers(@PathVariable String username) {
        return ResponseEntity.ok(ApiResponse.success(service.followers(username)));
    }
    @GetMapping("/api/v1/public/u/{username}/following")
    public ResponseEntity<ApiResponse<List<AuthorDto>>> following(@PathVariable String username) {
        return ResponseEntity.ok(ApiResponse.success(service.following(username)));
    }

    // ---- likes / saves ----
    @PostMapping("/api/v1/me/posts/{id}/like")
    public ResponseEntity<ApiResponse<PostDto>> like(@PathVariable UUID id, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.like(owner(a), id)));
    }
    @DeleteMapping("/api/v1/me/posts/{id}/like")
    public ResponseEntity<ApiResponse<PostDto>> unlike(@PathVariable UUID id, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.unlike(owner(a), id)));
    }
    @PostMapping("/api/v1/me/posts/{id}/save")
    public ResponseEntity<ApiResponse<PostDto>> save(@PathVariable UUID id, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.save(owner(a), id)));
    }
    @DeleteMapping("/api/v1/me/posts/{id}/save")
    public ResponseEntity<ApiResponse<PostDto>> unsave(@PathVariable UUID id, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.unsave(owner(a), id)));
    }
    @GetMapping("/api/v1/me/saved-posts")
    public ResponseEntity<ApiResponse<List<PostDto>>> savedPosts(Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.savedPosts(owner(a))));
    }

    // ---- comments ----
    @GetMapping("/api/v1/public/posts/{id}/comments")
    public ResponseEntity<ApiResponse<List<CommentDto>>> comments(
            @PathVariable UUID id, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.listComments(viewer(a), id)));
    }
    @PostMapping("/api/v1/me/posts/{id}/comments")
    public ResponseEntity<ApiResponse<CommentDto>> addComment(
            @PathVariable UUID id, @RequestBody CommentRequest req, Authentication a) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.success("Created", service.addComment(owner(a), id, req)));
    }
    @PatchMapping("/api/v1/me/comments/{id}")
    public ResponseEntity<ApiResponse<CommentDto>> updateComment(
            @PathVariable UUID id, @RequestBody CommentRequest req, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.updateComment(owner(a), id, req)));
    }
    @DeleteMapping("/api/v1/me/comments/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteComment(
            @PathVariable UUID id, Authentication a) {
        service.deleteComment(owner(a), id); return ok();
    }

    // ---- Phase B: feed + interests ----
    @GetMapping("/api/v1/me/feed")
    public ResponseEntity<ApiResponse<FeedDto>> myFeed(
            @RequestParam(defaultValue = "for-you") String tab,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int limit, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(feed.feed(owner(a), tab, cursor, limit)));
    }
    /** Anonymous latest/for-you (following needs login via /me/feed). */
    @GetMapping("/api/v1/public/feed")
    public ResponseEntity<ApiResponse<FeedDto>> publicFeed(
            @RequestParam(defaultValue = "latest") String tab,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int limit, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(feed.feed(viewer(a), tab, cursor, limit)));
    }
    @GetMapping("/api/v1/public/interests")
    public ResponseEntity<ApiResponse<List<InterestDto>>> interests() {
        return ResponseEntity.ok(ApiResponse.success(feed.catalogue().stream()
            .map(i -> new InterestDto(i.getSlug(), i.getLabel())).toList()));
    }
    @GetMapping("/api/v1/me/interests")
    public ResponseEntity<ApiResponse<InterestsDto>> myInterests(Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(feed.myInterests(owner(a))));
    }
    @PutMapping("/api/v1/me/interests")
    public ResponseEntity<ApiResponse<InterestsDto>> setInterests(
            @RequestBody InterestsRequest req, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(feed.setMyInterests(owner(a), req)));
    }

    // ---- auto-share settings (opt-in, default OFF; settings only) ----
    @GetMapping("/api/v1/me/social/autoshare")
    public ResponseEntity<ApiResponse<AutoshareSettingsDto>> autoshare(Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.autoshareSettings(owner(a))));
    }
    @PutMapping("/api/v1/me/social/autoshare")
    public ResponseEntity<ApiResponse<AutoshareSettingsDto>> updateAutoshare(
            @RequestBody AutoshareSettingsDto req, Authentication a) {
        return ResponseEntity.ok(
            ApiResponse.success(service.updateAutoshareSettings(owner(a), req)));
    }
}
