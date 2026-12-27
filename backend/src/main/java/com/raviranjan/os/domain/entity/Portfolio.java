package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/**
 * A Showcase portfolio (Phase 4; multiple per premium user since
 * Phase 11). Holds only publication state; content stays in the
 * owner-scoped content tables (shared across a user's portfolios) and
 * the public page renders a {@link PortfolioPublication} snapshot, so
 * draft edits never leak until the owner re-publishes. The default
 * portfolio serves /u/{username}; additional ones serve
 * /u/{username}/{slug}. name/slug/isDefault/theme columns are nullable
 * in the entity so pre-V17 rows keep loading before the manual
 * migration/backfill runs (service layer normalizes them).
 */
@Entity
@Table(name = "portfolios", uniqueConstraints =
        @UniqueConstraint(name = "ux_portfolios_owner_slug", columnNames = {"owner_id", "slug"}))
public class Portfolio extends BaseEntity {

    public static final String DEFAULT_TEMPLATE_KEY = "showcase-default";

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(length = 120)
    private String name;

    @Column(length = 60)
    private String slug;

    @Column(name = "is_default")
    private Boolean isDefault;

    @Column(name = "theme_accent", length = 30)
    private String themeAccent;

    @Column(name = "theme_mode", length = 20)
    private String themeMode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PortfolioStatus status = PortfolioStatus.DRAFT;

    @Column(name = "template_key", nullable = false, length = 100)
    private String templateKey = DEFAULT_TEMPLATE_KEY;

    /** Last successful publish time; retained after unpublish. */
    @Column(name = "published_at")
    private Instant publishedAt;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public boolean isDefault() { return Boolean.TRUE.equals(isDefault); }
    public void setDefault(boolean isDefault) { this.isDefault = isDefault; }
    public String getThemeAccent() { return themeAccent; }
    public void setThemeAccent(String themeAccent) { this.themeAccent = themeAccent; }
    public String getThemeMode() { return themeMode; }
    public void setThemeMode(String themeMode) { this.themeMode = themeMode; }
    public UUID getOwnerId() { return ownerId; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }
    public PortfolioStatus getStatus() { return status; }
    public void setStatus(PortfolioStatus status) { this.status = status; }
    public String getTemplateKey() { return templateKey; }
    public void setTemplateKey(String templateKey) { this.templateKey = templateKey; }
    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
}
