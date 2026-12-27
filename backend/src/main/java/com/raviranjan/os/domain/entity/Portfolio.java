package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/**
 * One Showcase portfolio per Shilp user (Phase 4). Holds only publication
 * state; the content itself stays in the owner-scoped content tables and
 * the public page renders a {@link PortfolioPublication} snapshot, so
 * draft edits never leak until the owner re-publishes.
 */
@Entity
@Table(name = "portfolios")
public class Portfolio extends BaseEntity {

    public static final String DEFAULT_TEMPLATE_KEY = "showcase-default";

    @Column(name = "owner_id", nullable = false, unique = true)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PortfolioStatus status = PortfolioStatus.DRAFT;

    @Column(name = "template_key", nullable = false, length = 100)
    private String templateKey = DEFAULT_TEMPLATE_KEY;

    /** Last successful publish time; retained after unpublish. */
    @Column(name = "published_at")
    private Instant publishedAt;

    public UUID getOwnerId() { return ownerId; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }
    public PortfolioStatus getStatus() { return status; }
    public void setStatus(PortfolioStatus status) { this.status = status; }
    public String getTemplateKey() { return templateKey; }
    public void setTemplateKey(String templateKey) { this.templateKey = templateKey; }
    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
}
