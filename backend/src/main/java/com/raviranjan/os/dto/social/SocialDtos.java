package com.raviranjan.os.dto.social;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Social Phase A DTOs (docs/SOCIAL.md §2). Type/visibility/source are
 *  strings validated in SocialService so bad values get a clear 400. */
public final class SocialDtos {
    private SocialDtos() {}

    public record AuthorDto(String username, String displayName, String avatarUrl) {}

    /** Create (POST) and partial update (PATCH: null field = unchanged). */
    public record PostRequest(String type, String body, String imageUrl,
        String codeLanguage, String codeBody, UUID projectId, String linkUrl,
        String visibility, List<String> interestSlugs) {
        /** Phase A compat: no interest tags (PATCH null = unchanged). */
        public PostRequest(String type, String body, String imageUrl,
                String codeLanguage, String codeBody, UUID projectId, String linkUrl,
                String visibility) {
            this(type, body, imageUrl, codeLanguage, codeBody, projectId, linkUrl,
                 visibility, null);
        }
    }

    public record PostDto(UUID id, AuthorDto author, String type, String body,
        String imageUrl, String codeLanguage, String codeBody, UUID projectId,
        String linkUrl, String visibility, int likeCount, int commentCount,
        int saveCount, boolean likedByMe, boolean savedByMe,
        Instant createdAt, Instant updatedAt,
        List<String> hashtags, List<String> mentions, List<String> interests) {}

    public record CommentRequest(String body) {}

    public record CommentDto(UUID id, UUID postId, AuthorDto author, String body,
        Instant createdAt, Instant updatedAt) {}

    public record FollowStateDto(String username, boolean following,
        long followerCount, long followingCount) {}

    public record AutoshareSettingDto(String source, boolean enabled) {}

    /** GET returns every source (absent row = enabled:false, the default);
     *  PUT accepts any subset and returns the full resulting list. */
    public record AutoshareSettingsDto(List<AutoshareSettingDto> settings) {}

    // ---- Phase B: interests + feed ----
    public record InterestDto(String slug, String label) {}
    public record InterestsDto(List<InterestDto> catalogue, List<String> selected) {}
    public record InterestsRequest(List<String> slugs) {}
    /** Cursor page: nextCursor null = no more pages. */
    public record FeedDto(String tab, List<PostDto> items, String nextCursor) {}

    // ---- Phase C: suggested people ----
    public record SuggestedPersonDto(String username, String displayName, String avatarUrl,
        String reason, List<String> sharedInterests, long followerCount) {}

    // ---- Phase D: block / mute / report / moderation ----
    public record BlockStateDto(String username, boolean blocked) {}
    public record MuteStateDto(String username, boolean muted) {}
    public record ReportRequest(String targetType, UUID targetId, String username,
        String reason, String details) {}
    public record ReportDto(UUID id, String targetType, UUID targetId,
        String reportedUsername, String reporterUsername, String reason,
        String details, String preview, String status, String action,
        Instant createdAt) {}
    public record ModerationActionRequest(String action) {}
    public record DeleteAccountRequest(String password, String confirmUsername) {}
}
