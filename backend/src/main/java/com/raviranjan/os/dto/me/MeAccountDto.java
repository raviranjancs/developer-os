package com.raviranjan.os.dto.me;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Account summary for GET /api/v1/me (also returned by PATCH /api/v1/me).
 * Read-only view of the authenticated user plus dashboard counts and
 * profile completion; see MeContentService for the completion formula.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class MeAccountDto {
    private String username;
    private String email;
    private String displayName;
    private List<String> roles;
    private boolean emailVerified;
    private int profileCompletionPercent;
    private Counts counts;

    /** Own-content counts (projects exclude soft-deleted rows). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Counts {
        private long projects;
        private long experiences;
        private long education;
        private long skills;
        private long achievements;
        private long certifications;
        private long socialLinks;
        // Phase 17: Phase 10 module counts (dashboard cards read these;
        // they were missing, so Writing/Lab/Research/DSA/Stories showed 0).
        private long articles;
        private long labExperiments;
        private long research;
        private long dsaProblems;
        private long stories;

        public long getProjects() { return projects; }
        public void setProjects(long projects) { this.projects = projects; }
        public long getExperiences() { return experiences; }
        public void setExperiences(long experiences) { this.experiences = experiences; }
        public long getEducation() { return education; }
        public void setEducation(long education) { this.education = education; }
        public long getSkills() { return skills; }
        public void setSkills(long skills) { this.skills = skills; }
        public long getAchievements() { return achievements; }
        public void setAchievements(long achievements) { this.achievements = achievements; }
        public long getCertifications() { return certifications; }
        public void setCertifications(long certifications) { this.certifications = certifications; }
        public long getSocialLinks() { return socialLinks; }
        public void setSocialLinks(long socialLinks) { this.socialLinks = socialLinks; }
        public long getArticles() { return articles; }
        public void setArticles(long articles) { this.articles = articles; }
        public long getLabExperiments() { return labExperiments; }
        public void setLabExperiments(long labExperiments) { this.labExperiments = labExperiments; }
        public long getResearch() { return research; }
        public void setResearch(long research) { this.research = research; }
        public long getDsaProblems() { return dsaProblems; }
        public void setDsaProblems(long dsaProblems) { this.dsaProblems = dsaProblems; }
        public long getStories() { return stories; }
        public void setStories(long stories) { this.stories = stories; }
    }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public List<String> getRoles() { return roles; }
    public void setRoles(List<String> roles) { this.roles = roles; }
    public boolean isEmailVerified() { return emailVerified; }
    public void setEmailVerified(boolean emailVerified) { this.emailVerified = emailVerified; }
    public int getProfileCompletionPercent() { return profileCompletionPercent; }
    public void setProfileCompletionPercent(int profileCompletionPercent) {
        this.profileCompletionPercent = profileCompletionPercent;
    }
    public Counts getCounts() { return counts; }
    public void setCounts(Counts counts) { this.counts = counts; }
}
