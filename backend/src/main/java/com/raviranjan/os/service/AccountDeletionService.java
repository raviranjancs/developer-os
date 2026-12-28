package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.SocialPost;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.UnauthorizedException;
import com.raviranjan.os.repository.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Social Phase D account deletion (DELETE /api/v1/me/account).
 * Requires the current password AND typing the exact username; any
 * mismatch is a 400 and nothing changes. On success, in one
 * transaction: social posts/comments soft-deleted (counters on other
 * people's posts adjusted for the user's comments/likes/saves),
 * follows/likes/saves/blocks/mutes/interests rows removed, sessions
 * revoked, and the user row soft-deleted with email/display name
 * scrubbed and password randomised. The username row is retained so
 * the name stays reserved and cannot be re-registered for
 * impersonation. Portfolio/business content is owner-scoped to this
 * user and stops resolving publicly because the user is inactive;
 * hard-erasure of those rows is an owner policy decision (documented
 * in docs/VEYRA_SOCIAL_CD.md), not silently done here.
 */
@Service
public class AccountDeletionService {
    private final UserRepository users;
    private final SocialPostRepository posts;
    private final SocialCommentRepository comments;
    private final SocialLikeRepository likes;
    private final SocialSaveRepository saves;
    private final SocialFollowRepository follows;
    private final SocialBlockRepository blocks;
    private final SocialMuteRepository mutes;
    private final UserInterestRepository userInterests;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessions;

    public AccountDeletionService(UserRepository users, SocialPostRepository posts,
            SocialCommentRepository comments, SocialLikeRepository likes,
            SocialSaveRepository saves, SocialFollowRepository follows,
            SocialBlockRepository blocks, SocialMuteRepository mutes,
            UserInterestRepository userInterests, PasswordEncoder passwordEncoder,
            SessionService sessions) {
        this.users = users; this.posts = posts; this.comments = comments;
        this.likes = likes; this.saves = saves; this.follows = follows;
        this.blocks = blocks; this.mutes = mutes;
        this.userInterests = userInterests;
        this.passwordEncoder = passwordEncoder; this.sessions = sessions;
    }

    @Transactional
    public void deleteAccount(UUID userId, String password, String confirmUsername) {
        User user = users.findById(userId)
            .filter(User::isActive)
            .orElseThrow(() -> new UnauthorizedException("Authenticated user not found"));
        if (confirmUsername == null || !confirmUsername.trim().equals(user.getUsername()))
            throw new BadRequestException("Type your exact username to confirm deletion.");
        if (password == null || !passwordEncoder.matches(password, user.getPasswordHash()))
            throw new BadRequestException("Current password does not match.");
        Instant now = Instant.now();

        // Counters on other people's posts: my comments/likes/saves.
        Map<UUID, int[]> adjust = new HashMap<>(); // postId -> [likes, comments, saves]
        comments.findByAuthorIdAndDeletedAtIsNull(userId).forEach(c -> {
            c.setDeletedAt(now); c.setUpdatedAt(now); comments.save(c);
            adjust.computeIfAbsent(c.getPostId(), k -> new int[3])[1]++;
        });
        likes.findById_UserId(userId)
            .forEach(l -> adjust.computeIfAbsent(l.getId().getPostId(), k -> new int[3])[0]++);
        saves.findById_UserIdOrderByCreatedAtDesc(userId)
            .forEach(s -> adjust.computeIfAbsent(s.getId().getPostId(), k -> new int[3])[2]++);
        adjust.forEach((postId, d) -> posts.findByIdAndDeletedAtIsNull(postId)
            .filter(post -> !post.getAuthorId().equals(userId))
            .ifPresent(post -> {
                post.setLikeCount(Math.max(0, post.getLikeCount() - d[0]));
                post.setCommentCount(Math.max(0, post.getCommentCount() - d[1]));
                post.setSaveCount(Math.max(0, post.getSaveCount() - d[2]));
                posts.save(post);
            }));

        posts.findByAuthorIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(userId)
            .forEach(post -> {
                post.setDeletedAt(now); post.setUpdatedAt(now); posts.save(post);
            });
        likes.deleteById_UserId(userId);
        saves.deleteById_UserId(userId);
        follows.deleteById_FollowerId(userId);
        follows.deleteById_FolloweeId(userId);
        blocks.deleteById_BlockerId(userId);
        blocks.deleteById_BlockedId(userId);
        mutes.deleteById_MuterId(userId);
        mutes.deleteById_MutedId(userId);
        userInterests.deleteById_UserId(userId);

        sessions.revokeAllForUser(userId);
        user.setStatus(UserStatus.DELETED);
        user.setDeletedAt(now);
        user.setEmail("deleted+" + userId + "@deleted.invalid");
        user.setDisplayName(null);
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        users.save(user);
    }
}
