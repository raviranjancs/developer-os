package com.raviranjan.os.dto.showcase;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Owner/public DTOs for the Phase 4 portfolio engine besides the payload itself. */
public final class PortfolioDtos {

    private PortfolioDtos() {}

    /**
     * Owner publication state. {@code status} is DRAFT or PUBLISHED;
     * {@code publishedAt} is the last successful publish time (retained
     * after unpublish, null if never published); {@code publicUrl} is the
     * reserved public path, live only while PUBLISHED.
     */
    public record PortfolioStatusDto(
            String username,
            String status,
            String templateKey,
            Instant publishedAt,
            String publicUrl
    ) {}

    /** One portfolio (Phase 11 multi-portfolio). */
    public record PortfolioDto(
            UUID id, String name, String slug, boolean isDefault,
            String status, String templateKey, Map<String, String> themeOptions,
            Instant publishedAt, String publicUrl,
            Instant createdAt, Instant updatedAt
    ) {}

    /** Portfolio list + plan limits for the dashboard Projects overview. */
    public record PortfolioListDto(
            List<PortfolioDto> portfolios, boolean premium, int limit, int count
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CreatePortfolioRequest(
            @Size(max = 120) String name,
            @Size(max = 60) String slug,
            @Size(max = 100) String templateKey,
            Map<String, String> themeOptions
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UpdatePortfolioRequest(
            @Size(max = 120) String name,
            @Size(max = 60) String slug,
            @Size(max = 100) String templateKey,
            Map<String, String> themeOptions,
            Boolean makeDefault
    ) {}

    /** One published, active user for sitemap generation. */
    public record SitemapUsernameDto(String username, String slug, Instant updatedAt) {}

    /** Public contact submission for a published portfolio. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PublicContactRequest {
        @NotBlank @Size(max = 80) private String name;
        @NotBlank @Email @Size(max = 254) private String email;
        /** Optional sender company (Phase 23); blank/absent = not stored. */
        @Size(max = 150) private String company;
        @Size(max = 255) private String subject;
        @NotBlank @Size(max = 5000) private String message;

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getCompany() { return company; }
        public void setCompany(String company) { this.company = company; }
        public String getSubject() { return subject; }
        public void setSubject(String subject) { this.subject = subject; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
    }

    /** Minimal public-safe acknowledgement; never echoes moderation/IP data. */
    public record PublicContactResponse(UUID id, String status, Instant createdAt) {}

    /**
     * Owner inbox item. Includes the sender details the owner needs to
     * reply plus spam/moderation flags; never IP, user-agent or geo data.
     */
    public record InboxItemDto(
            UUID id,
            String name,
            String email,
            String company,
            /** PORTFOLIO or BUSINESS — where the message came from. */
            String source,
            String subject,
            String message,
            String status,
            String notes,
            boolean spam,
            String moderationStatus,
            Instant createdAt,
            Instant updatedAt
    ) {}

    /**
     * Inbox triage update. {@code status} accepts InquiryStatus names
     * (NEW, CONTACTED, INTERVIEW, NEGOTIATION, COMPLETED, REJECTED) plus
     * aliases READ/REPLIED -&gt; CONTACTED and ARCHIVED -&gt; COMPLETED.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class InboxStatusUpdateRequest {
        @Size(max = 50) private String status;
        @Size(max = 5000) private String notes;

        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
    }
}
