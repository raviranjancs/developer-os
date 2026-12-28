package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationVisibility;
import jakarta.persistence.*;
import java.util.UUID;

/**
 * VEYRA Phase 2 organization (company/team page at /org/{slug}).
 * Membership and roles live in {@link OrganizationMember}; this row is
 * only the public profile. Slug is stored lower-case and unique
 * (case-insensitive by construction; see migration V22).
 */
@Entity
@Table(name = "organizations",
        uniqueConstraints = @UniqueConstraint(name = "ux_organizations_slug", columnNames = "slug"))
public class Organization extends BaseEntity {

    @Column(nullable = false, length = 60)
    private String slug;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "logo_url", length = 1000)
    private String logoUrl;

    @Column(name = "cover_image_url", length = 1000)
    private String coverImageUrl;

    @Column(name = "website_url", length = 1000)
    private String websiteUrl;

    @Column(length = 150)
    private String location;

    /** Public contact email shown on the org page when set. */
    @Column(length = 255)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrganizationVisibility visibility = OrganizationVisibility.PUBLIC;

    @Column(name = "created_by_id", nullable = false)
    private UUID createdById;

    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getLogoUrl() { return logoUrl; }
    public void setLogoUrl(String logoUrl) { this.logoUrl = logoUrl; }
    public String getCoverImageUrl() { return coverImageUrl; }
    public void setCoverImageUrl(String coverImageUrl) { this.coverImageUrl = coverImageUrl; }
    public String getWebsiteUrl() { return websiteUrl; }
    public void setWebsiteUrl(String websiteUrl) { this.websiteUrl = websiteUrl; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public OrganizationVisibility getVisibility() { return visibility; }
    public void setVisibility(OrganizationVisibility visibility) { this.visibility = visibility; }
    public UUID getCreatedById() { return createdById; }
    public void setCreatedById(UUID createdById) { this.createdById = createdById; }
}
