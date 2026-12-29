package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import com.raviranjan.os.domain.enums.ProfileVisibility;
import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "profiles")
public class Profile extends BaseEntity implements PortfolioScoped {

    /** Owning Shilp user; null = legacy platform-owner content (pre-Phase 2). */
    @Column(name = "owner_id")
    private java.util.UUID ownerId;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(nullable = false, length = 250)
    private String headline;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String bio;

    // TEXT since Phase 13: may hold an uploaded avatar as a data URL
    // (<=2MB image, see MeService.uploadAvatar); V18 alters the column.
    @Column(name = "avatar_url", columnDefinition = "TEXT")
    private String avatarUrl;

    @Column(length = 150)
    private String location;

    @Column(length = 150)
    private String email;

    @Column(length = 50)
    private String phone;

    /** Opt-in: only then may the public portfolio show an email (Phase 4). Phone is never public. */
    @Column(name = "email_public", nullable = false)
    private boolean emailPublic = false;

    @Column(name = "available_for_hire", nullable = false)
    private boolean availableForHire = true;

    @Column(name = "current_focus", columnDefinition = "TEXT")
    private String currentFocus;

    @Column(name = "resume_url", length = 500)
    private String resumeUrl;

    /** VEYRA Phase 2: profile cover banner (http(s) URL only). */
    @Column(name = "cover_image_url", length = 1000)
    private String coverImageUrl;

    /** VEYRA Phase 2: PRIVATE hides every public read of this user
     *  (portfolio/activity/Ask AI/contact/sitemap) behind a plain 404. */
    @Enumerated(EnumType.STRING)
    // columnDefinition carries the DB default: without it Hibernate
    // ddl-auto=update emits ADD COLUMN ... NOT NULL with no default,
    // which Postgres rejects on a populated profiles table (logged
    // and skipped), leaving the column missing live. With the
    // default, ddl-auto backfills existing rows with PUBLIC.
    @Column(name = "profile_visibility", nullable = false, length = 20,
            columnDefinition = "VARCHAR(20) NOT NULL DEFAULT 'PUBLIC'")
    private ProfileVisibility profileVisibility = ProfileVisibility.PUBLIC;

    @Column(name = "system_status", length = 100)
    private String systemStatus = "ALL_SYSTEMS_OPERATIONAL";

    @OneToMany(mappedBy = "profile", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("displayOrder ASC")
    private List<SocialLink> socialLinks = new ArrayList<>();

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getHeadline() { return headline; }
    public void setHeadline(String headline) { this.headline = headline; }
    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public boolean isEmailPublic() { return emailPublic; }
    public void setEmailPublic(boolean emailPublic) { this.emailPublic = emailPublic; }
    public boolean isAvailableForHire() { return availableForHire; }
    public void setAvailableForHire(boolean availableForHire) { this.availableForHire = availableForHire; }
    public String getCurrentFocus() { return currentFocus; }
    public void setCurrentFocus(String currentFocus) { this.currentFocus = currentFocus; }
    public String getResumeUrl() { return resumeUrl; }
    public void setResumeUrl(String resumeUrl) { this.resumeUrl = resumeUrl; }
    public String getCoverImageUrl() { return coverImageUrl; }
    public void setCoverImageUrl(String coverImageUrl) { this.coverImageUrl = coverImageUrl; }
    public ProfileVisibility getProfileVisibility() {
        return profileVisibility != null ? profileVisibility : ProfileVisibility.PUBLIC;
    }
    public void setProfileVisibility(ProfileVisibility profileVisibility) {
        this.profileVisibility = profileVisibility != null
                ? profileVisibility : ProfileVisibility.PUBLIC;
    }
    public String getSystemStatus() { return systemStatus; }
    public void setSystemStatus(String systemStatus) { this.systemStatus = systemStatus; }
    public List<SocialLink> getSocialLinks() { return socialLinks; }
    public void setSocialLinks(List<SocialLink> socialLinks) { this.socialLinks = socialLinks; }
    public java.util.UUID getOwnerId() { return ownerId; }
    public void setOwnerId(java.util.UUID ownerId) { this.ownerId = ownerId; }

    /** VEYRA Phase 4: owning portfolio; null = legacy row (default portfolio). */
    @Column(name = "portfolio_id")
    private java.util.UUID portfolioId;

    @Override public java.util.UUID getPortfolioId() { return portfolioId; }
    @Override public void setPortfolioId(java.util.UUID portfolioId) { this.portfolioId = portfolioId; }
}
