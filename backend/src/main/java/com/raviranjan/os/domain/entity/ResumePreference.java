package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.UUID;

/**
 * Phase 8A resume-studio preferences, one row per user + portfolio.
 * {@code portfolio_id} is null only for a legacy/default row created
 * before a portfolio row existed; the service adopts it into the
 * default portfolio on the next write. Section order / hidden sections
 * are comma-joined section keys (see ResumePreferenceService) so the
 * same mapping runs on Postgres and H2 without JSON types. Absent row
 * = defaults (classic template, default order, nothing hidden).
 * See migration V28.
 */
@Entity
@Table(name = "resume_preferences", uniqueConstraints =
        @UniqueConstraint(name = "ux_resume_preferences_owner_portfolio",
                columnNames = {"owner_id", "portfolio_id"}))
public class ResumePreference extends BaseEntity {

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "portfolio_id")
    private UUID portfolioId;

    @Column(nullable = false, length = 30)
    private String template = "classic";

    @Column(name = "section_order", nullable = false, length = 200)
    private String sectionOrder;

    @Column(name = "hidden_sections", nullable = false, length = 200)
    private String hiddenSections = "";

    public UUID getOwnerId() { return ownerId; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }
    public UUID getPortfolioId() { return portfolioId; }
    public void setPortfolioId(UUID portfolioId) { this.portfolioId = portfolioId; }
    public String getTemplate() { return template; }
    public void setTemplate(String template) { this.template = template; }
    public String getSectionOrder() { return sectionOrder; }
    public void setSectionOrder(String sectionOrder) { this.sectionOrder = sectionOrder; }
    public String getHiddenSections() { return hiddenSections; }
    public void setHiddenSections(String hiddenSections) { this.hiddenSections = hiddenSections; }
}
