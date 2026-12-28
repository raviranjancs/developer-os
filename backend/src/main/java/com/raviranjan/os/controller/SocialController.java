package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.social.SocialDtos.*;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.FeedService;
import com.raviranjan.os.service.AccountDeletionService;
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
    // Phase C+D setter-injected (keeps Phase A/B constructor stable).
    private AccountDeletionService accountDeletion;
    private com.raviranjan.os.security.AuthRateLimiter rateLimiter;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setAccountDeletion(AccountDeletionService v) { this.accountDeletion = v; }
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setRateLimiter(com.raviranjan.os.security.AuthRateLimiter v) { this.rateLimiter = v; }
    /** Safety rate limits (not premium limits): generous abuse caps. */
    private void limit(UUID userId, String action, int max, long windowSeconds) {
        if (rateLimiter != null)
            rateLimiter.checkAndRecord("social:" + action + ":" + userId, max, windowSeconds);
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
        limit(owner(a), "post", 30, 3600);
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
        limit(owner(a), "follow", 300, 3600);
        return ResponseEntity.ok(ApiResponse.success(service.follow(owner(a), username)));
    }
    @DeleteMapping("/api/v1/me/follows/{username}")
    public ResponseEntity<ApiResponse<FollowStateDto>> unfollow(
            @PathVariable String username, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.unfollow(owner(a), username)));
    }
    @GetMapping("/api/v1/public/u/{username}/followers")
    public ResponseEntity<ApiResponse<List<AuthorDto>>> followers(@PathVariable String username, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.followers(viewer(a), username)));
    }
    @GetMapping("/api/v1/public/u/{username}/following")
    public ResponseEntity<ApiResponse<List<AuthorDto>>> following(@PathVariable String username, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.following(viewer(a), username)));
    }

    // ---- likes / saves ----
    @PostMapping("/api/v1/me/posts/{id}/like")
    public ResponseEntity<ApiResponse<PostDto>> like(@PathVariable UUID id, Authentication a) {
        limit(owner(a), "like", 300, 3600);
        return ResponseEntity.ok(ApiResponse.success(service.like(owner(a), id)));
    }
    @DeleteMapping("/api/v1/me/posts/{id}/like")
    public ResponseEntity<ApiResponse<PostDto>> unlike(@PathVariable UUID id, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.unlike(owner(a), id)));
    }
    @PostMapping("/api/v1/me/posts/{id}/save")
    public ResponseEntity<ApiResponse<PostDto>> save(@PathVariable UUID id, Authentication a) {
        limit(owner(a), "save", 300, 3600);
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
        limit(owner(a), "comment", 60, 3600);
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

    // ---- Phase C: suggested people ----
    @GetMapping("/api/v1/me/suggested-people")
    public ResponseEntity<ApiResponse<List<SuggestedPersonDto>>> suggested(
            @RequestParam(defaultValue = "8") int limit, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.suggestedPeople(owner(a), limit)));
    }

    // ---- Phase D: block / mute / report / account deletion ----
    @PostMapping("/api/v1/me/blocks/{username}")
    public ResponseEntity<ApiResponse<BlockStateDto>> block(
            @PathVariable String username, Authentication a) {
        limit(owner(a), "blockmute", 100, 3600);
        return ResponseEntity.ok(ApiResponse.success(service.block(owner(a), username)));
    }
    @DeleteMapping("/api/v1/me/blocks/{username}")
    public ResponseEntity<ApiResponse<BlockStateDto>> unblock(
            @PathVariable String username, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.unblock(owner(a), username)));
    }
    @GetMapping("/api/v1/me/blocks")
    public ResponseEntity<ApiResponse<List<AuthorDto>>> blocks(Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.blockedUsers(owner(a))));
    }
    @PostMapping("/api/v1/me/mutes/{username}")
    public ResponseEntity<ApiResponse<MuteStateDto>> mute(
            @PathVariable String username, Authentication a) {
        limit(owner(a), "blockmute", 100, 3600);
        return ResponseEntity.ok(ApiResponse.success(service.mute(owner(a), username)));
    }
    @DeleteMapping("/api/v1/me/mutes/{username}")
    public ResponseEntity<ApiResponse<MuteStateDto>> unmute(
            @PathVariable String username, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.unmute(owner(a), username)));
    }
    @GetMapping("/api/v1/me/mutes")
    public ResponseEntity<ApiResponse<List<AuthorDto>>> mutes(Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.mutedUsers(owner(a))));
    }
    @PostMapping("/api/v1/me/reports")
    public ResponseEntity<ApiResponse<ReportDto>> report(
            @RequestBody ReportRequest req, Authentication a) {
        limit(owner(a), "report", 20, 86400);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.success("Reported", service.report(owner(a), req)));
    }
    @GetMapping("/api/v1/me/reports")
    public ResponseEntity<ApiResponse<List<ReportDto>>> myReports(Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.myReports(owner(a))));
    }
    @DeleteMapping("/api/v1/me/account")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteAccount(
            @RequestBody DeleteAccountRequest req, Authentication a) {
        if (accountDeletion == null)
            throw new org.springframework.security.access.AccessDeniedException(
                "Account deletion is not available.");
        accountDeletion.deleteAccount(owner(a),
            req == null ? null : req.password(),
            req == null ? null : req.confirmUsername());
        return ok();
    }
}
