package com.raviranjan.os.dto.me;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

import com.raviranjan.os.domain.enums.ProfileVisibility;

import java.util.UUID;

/** Own-profile view/update payload. No owner/user id fields: owner comes from the JWT. */
@JsonIgnoreProperties(ignoreUnknown = true)
public class MeProfileDto {
    private UUID id;
    private String username;
    @Size(max = 150) private String fullName;
    @Size(max = 250) private String headline;
    @Size(max = 5000) private String bio;
    // Plain URLs are capped at 500 chars in MeService; a data URL from
    // the avatar upload endpoint may be up to ~2.8MB of base64.
    @Size(max = 2900000) private String avatarUrl;
    @Size(max = 150) private String location;
    /** Public contact email shown only when emailPublic is true; blank clears it. */
    @Email @Size(max = 150) private String email;
    private Boolean emailPublic;
    private Boolean availableForHire;
    @Size(max = 2000) private String currentFocus;
    @Size(max = 500) private String resumeUrl;
    /** VEYRA Phase 2 cover banner; http(s) URL, blank clears it. */
    @Size(max = 1000) private String coverImageUrl;
    /** VEYRA Phase 2: PUBLIC (default) or PRIVATE (public reads 404). */
    private ProfileVisibility profileVisibility;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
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
    public Boolean getEmailPublic() { return emailPublic; }
    public void setEmailPublic(Boolean emailPublic) { this.emailPublic = emailPublic; }
    public Boolean getAvailableForHire() { return availableForHire; }
    public void setAvailableForHire(Boolean availableForHire) { this.availableForHire = availableForHire; }
    public String getCurrentFocus() { return currentFocus; }
    public void setCurrentFocus(String currentFocus) { this.currentFocus = currentFocus; }
    public String getResumeUrl() { return resumeUrl; }
    public void setResumeUrl(String resumeUrl) { this.resumeUrl = resumeUrl; }
    public String getCoverImageUrl() { return coverImageUrl; }
    public void setCoverImageUrl(String coverImageUrl) { this.coverImageUrl = coverImageUrl; }
    public ProfileVisibility getProfileVisibility() { return profileVisibility; }
    public void setProfileVisibility(ProfileVisibility profileVisibility) {
        this.profileVisibility = profileVisibility;
    }
}
