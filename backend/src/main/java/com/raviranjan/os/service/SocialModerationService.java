package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.SocialComment;
import com.raviranjan.os.domain.entity.SocialPost;
import com.raviranjan.os.domain.entity.SocialReport;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.SocialEnums.ModerationAction;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.social.SocialDtos.ReportDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.SocialCommentRepository;
import com.raviranjan.os.repository.SocialPostRepository;
import com.raviranjan.os.repository.SocialReportRepository;
import com.raviranjan.os.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Social Phase D moderation queue (super-admin only at the controller).
 * Actions: DISMISS, REMOVE_CONTENT (soft-delete post/comment, comment
 * counter decremented), SUSPEND_USER (status SUSPENDED — account and
 * content preserved, social writes rejected). Every action is audited.
 * Already-reviewed reports cannot be actioned again.
 */
@Service
public class SocialModerationService {
    private final SocialReportRepository reports;
    private final SocialPostRepository posts;
    private final SocialCommentRepository comments;
    private final UserRepository users;
    private final SocialService social;
    private final OwnerNotificationService audit;

    public SocialModerationService(SocialReportRepository reports,
            SocialPostRepository posts, SocialCommentRepository comments,
            UserRepository users, SocialService social,
            OwnerNotificationService audit) {
        this.reports = reports; this.posts = posts; this.comments = comments;
        this.users = users; this.social = social; this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<ReportDto> queue(String status) {
        String st = status == null || status.isBlank() ? "OPEN"
            : status.trim().toUpperCase(Locale.ROOT);
        if (!List.of("OPEN", "ACTIONED", "DISMISSED").contains(st))
            throw new BadRequestException("status must be OPEN, ACTIONED or DISMISSED.");
        return reports.findByStatusOrderByCreatedAtAsc(st).stream()
            .map(r -> social.toReportDto(r, true)).toList();
    }

    @Transactional
    public ReportDto act(String adminUsername, UUID reportId, String rawAction) {
        ModerationAction action;
        try {
            action = ModerationAction.valueOf(
                rawAction == null ? "" : rawAction.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(
                "action must be DISMISS, REMOVE_CONTENT or SUSPEND_USER.");
        }
        SocialReport r = reports.findById(reportId)
            .orElseThrow(() -> new ResourceNotFoundException("Report not found"));
        if (!"OPEN".equals(r.getStatus()))
            throw new BadRequestException("This report has already been reviewed.");
        switch (action) {
            case DISMISS -> r.setStatus("DISMISSED");
            case REMOVE_CONTENT -> {
                if (r.getPostId() != null) {
                    SocialPost post = posts.findById(r.getPostId())
                        .orElseThrow(() -> new ResourceNotFoundException("Post not found"));
                    if (post.getDeletedAt() == null) {
                        post.setDeletedAt(Instant.now());
                        post.setUpdatedAt(Instant.now());
                        posts.save(post);
                    }
                } else if (r.getCommentId() != null) {
                    SocialComment c = comments.findById(r.getCommentId())
                        .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));
                    if (c.getDeletedAt() == null) {
                        c.setDeletedAt(Instant.now());
                        c.setUpdatedAt(Instant.now());
                        comments.save(c);
                        posts.findByIdAndDeletedAtIsNull(c.getPostId()).ifPresent(post -> {
                            post.setCommentCount(Math.max(0, post.getCommentCount() - 1));
                            posts.save(post);
                        });
                    }
                } else {
                    throw new BadRequestException(
                        "REMOVE_CONTENT needs a post or comment report; use SUSPEND_USER or DISMISS.");
                }
                r.setStatus("ACTIONED");
            }
            case SUSPEND_USER -> {
                User target = users.findById(r.getReportedUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("User not found"));
                if (target.getStatus() == UserStatus.ACTIVE) {
                    target.setStatus(UserStatus.SUSPENDED);
                    users.save(target);
                }
                r.setStatus("ACTIONED");
            }
        }
        r.setAction(action.name());
        r.setReviewedBy(adminUsername);
        r.setReviewedAt(Instant.now());
        SocialReport saved = reports.save(r);
        audit.audit(null, adminUsername, "SOCIAL_MODERATION_" + action.name(),
            "SocialReport", saved.getId().toString());
        return social.toReportDto(saved, true);
    }
}
