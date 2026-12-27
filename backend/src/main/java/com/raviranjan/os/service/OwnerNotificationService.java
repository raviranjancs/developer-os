package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.AuditLog;
import com.raviranjan.os.domain.entity.Notification;
import com.raviranjan.os.dto.me.MePhase13Dtos.AuditLogDto;
import com.raviranjan.os.dto.me.MePhase13Dtos.NotificationDto;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.AuditLogRepository;
import com.raviranjan.os.repository.NotificationRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Phase 13 owner-scoped notifications + audit log
 * ({@code /api/v1/me/notifications}, {@code /api/v1/me/audit-logs}).
 *
 * <p>Every query is scoped by the JWT owner's id; another user's row is
 * indistinguishable from a missing one (404). Legacy platform-owner
 * notifications (owner_id null, served by /api/admin/notifications)
 * are never visible here.
 *
 * <p>Also the single write path other services use to notify/audit an
 * owner (public contact inquiry, publish, profile update), so owner_id
 * and principal are always populated consistently.
 */
@Service
@Transactional
public class OwnerNotificationService {

    public static final int AUDIT_LOG_LIMIT = 50;

    private final NotificationRepository notificationRepository;
    private final AuditLogRepository auditLogRepository;

    public OwnerNotificationService(NotificationRepository notificationRepository,
                                    AuditLogRepository auditLogRepository) {
        this.notificationRepository = notificationRepository;
        this.auditLogRepository = auditLogRepository;
    }

    // ---------------------------------------------------------------
    // Notifications: read side
    // ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<NotificationDto> list(UUID ownerId, boolean unreadOnly) {
        List<Notification> rows = unreadOnly
                ? notificationRepository.findByOwnerIdAndReadFalseOrderByCreatedAtDesc(ownerId)
                : notificationRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId);
        return rows.stream().map(OwnerNotificationService::toDto).toList();
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID ownerId) {
        return notificationRepository.countByOwnerIdAndReadFalse(ownerId);
    }

    public NotificationDto markRead(UUID ownerId, UUID notificationId) {
        Notification notification = owned(ownerId, notificationId);
        if (!notification.isRead()) {
            notification.setRead(true);
            notificationRepository.save(notification);
        }
        return toDto(notification);
    }

    /** Returns how many notifications were flipped to read. */
    public long markAllRead(UUID ownerId) {
        List<Notification> unread =
                notificationRepository.findByOwnerIdAndReadFalseOrderByCreatedAtDesc(ownerId);
        unread.forEach(n -> n.setRead(true));
        notificationRepository.saveAll(unread);
        return unread.size();
    }

    public void delete(UUID ownerId, UUID notificationId) {
        notificationRepository.delete(owned(ownerId, notificationId));
    }

    private Notification owned(UUID ownerId, UUID notificationId) {
        return notificationRepository.findByIdAndOwnerId(notificationId, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
    }

    // ---------------------------------------------------------------
    // Notifications + audit: write side (used by other services)
    // ---------------------------------------------------------------

    public Notification notifyOwner(UUID ownerId, String title, String message,
                                    String level, String priority, String type,
                                    String actionUrl) {
        Notification notification = new Notification();
        notification.setOwnerId(ownerId);
        notification.setTitle(truncate(title, 200));
        notification.setMessage(message != null ? message : "");
        notification.setLevel(level != null ? level : "INFO");
        notification.setPriority(priority != null ? priority : "MEDIUM");
        notification.setType(type != null ? type : "SYSTEM");
        notification.setActionUrl(truncate(actionUrl, 500));
        notification.setRead(false);
        return notificationRepository.save(notification);
    }

    public void audit(UUID ownerId, String principal, String action,
                      String entityName, String entityId) {
        AuditLog entry = new AuditLog();
        entry.setOwnerId(ownerId);
        entry.setPrincipal(principal != null && !principal.isBlank() ? principal : "user");
        entry.setAction(truncate(action, 50));
        entry.setEntityName(truncate(entityName, 100));
        entry.setEntityId(truncate(entityId, 100));
        auditLogRepository.save(entry);
    }

    // ---------------------------------------------------------------
    // Audit log: read side
    // ---------------------------------------------------------------

    /**
     * Own audit entries, newest first, capped at {@link #AUDIT_LOG_LIMIT}.
     * Matches owner_id = me OR principal = my username (rows written
     * before owner_id was populated). Old/new state is not exposed.
     */
    @Transactional(readOnly = true)
    public List<AuditLogDto> auditLogs(UUID ownerId, String username) {
        return auditLogRepository
                .findByOwnerIdOrPrincipalOrderByCreatedAtDesc(
                        ownerId, username != null ? username : "",
                        PageRequest.of(0, AUDIT_LOG_LIMIT))
                .stream()
                .map(entry -> new AuditLogDto(entry.getId(), entry.getPrincipal(),
                        entry.getAction(), entry.getEntityName(), entry.getEntityId(),
                        entry.getCreatedAt()))
                .toList();
    }

    static NotificationDto toDto(Notification n) {
        return new NotificationDto(n.getId(), n.getTitle(), n.getMessage(), n.getLevel(),
                n.getPriority(), n.getType(), n.getActionUrl(), n.isRead(), n.getCreatedAt());
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() > max ? value.substring(0, max) : value;
    }
}
