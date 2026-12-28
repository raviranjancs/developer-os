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
 * One row per owner; replace = update, delete = remove row.
 */
@Entity
@Table(name = "user_avatars")
public class UserAvatar extends BaseEntity {

    @Column(name = "owner_id", nullable = false, unique = true)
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
}
