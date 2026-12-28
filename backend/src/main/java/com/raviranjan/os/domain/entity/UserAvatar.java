package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * Uploaded profile picture bytes (Phase 20). A brand-new table, so
 * Hibernate ddl-auto=update creates it on deploy — no manual V18
 * migration (which only widened profiles.avatar_url to TEXT for the
 * old base64 data-URL storage) is needed for uploads to work.
 * One row per portfolio (Phase 4; legacy null portfolio = default); replace = update.
 */
@Entity
@Table(name = "user_avatars")
public class UserAvatar extends BaseEntity implements PortfolioScoped {

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "content_type", nullable = false, length = 50)
    private String contentType;

    @Column(name = "image_data", nullable = false, columnDefinition = "BYTEA")
    private byte[] imageData;

    public UUID getOwnerId() { return ownerId; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public byte[] getImageData() { return imageData; }
    public void setImageData(byte[] imageData) { this.imageData = imageData; }

    /** VEYRA Phase 4: owning portfolio; null = legacy row (default portfolio). */
    @Column(name = "portfolio_id")
    private java.util.UUID portfolioId;

    @Override public java.util.UUID getPortfolioId() { return portfolioId; }
    @Override public void setPortfolioId(java.util.UUID portfolioId) { this.portfolioId = portfolioId; }
}
