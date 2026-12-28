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
        String visibility) {}

    public record PostDto(UUID id, AuthorDto author, String type, String body,
        String imageUrl, String codeLanguage, String codeBody, UUID projectId,
        String linkUrl, String visibility, int likeCount, int commentCount,
        int saveCount, boolean likedByMe, boolean savedByMe,
        Instant createdAt, Instant updatedAt) {}

    public record CommentRequest(String body) {}

    public record CommentDto(UUID id, UUID postId, AuthorDto author, String body,
        Instant createdAt, Instant updatedAt) {}

    public record FollowStateDto(String username, boolean following,
        long followerCount, long followingCount) {}

    public record AutoshareSettingDto(String source, boolean enabled) {}

    /** GET returns every source (absent row = enabled:false, the default);
     *  PUT accepts any subset and returns the full resulting list. */
    public record AutoshareSettingsDto(List<AutoshareSettingDto> settings) {}
}
