package com.raviranjan.os.domain.entity;

import com.raviranjan.os.domain.enums.NotificationCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * VEYRA Phase 5 per-user notification preference for one category.
 * Absent row = defaults (in-app ON, email OFF — the pre-Phase-5
 * behaviour, so nothing changes until a user opts in or out).
 * See migration V24.
 */
@Entity
@Table(name = "notification_preferences")
public class NotificationPreference {

    @Embeddable
    public static class Id implements Serializable {
        @Column(name = "user_id", nullable = false)
        private UUID userId;

        @Enumerated(EnumType.STRING)
        @Column(name = "category", nullable = false, length = 30)
        private NotificationCategory category;

        public Id() {}
        public Id(UUID userId, NotificationCategory category) {
            this.userId = userId;
            this.category = category;
        }
        public UUID getUserId() { return userId; }
        public NotificationCategory getCategory() { return category; }

        @Override public boolean equals(Object x) {
            return x instanceof Id o
                    && Objects.equals(userId, o.userId)
                    && category == o.category;
        }
        @Override public int hashCode() { return Objects.hash(userId, category); }
    }

    @EmbeddedId
    private Id id;

    @Column(name = "in_app_enabled", nullable = false)
    private boolean inAppEnabled = true;

    @Column(name = "email_enabled", nullable = false)
    private boolean emailEnabled = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public NotificationPreference() {}
    public NotificationPreference(Id id) { this.id = id; }

    public Id getId() { return id; }
    public void setId(Id id) { this.id = id; }
    public boolean isInAppEnabled() { return inAppEnabled; }
    public void setInAppEnabled(boolean inAppEnabled) { this.inAppEnabled = inAppEnabled; }
    public boolean isEmailEnabled() { return emailEnabled; }
    public void setEmailEnabled(boolean emailEnabled) { this.emailEnabled = emailEnabled; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
