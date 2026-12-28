package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "skills")
public class Skill extends BaseEntity implements PortfolioScoped {

    /** Owning Shilp user; null = legacy platform-owner content (pre-Phase 2). */
    @Column(name = "owner_id")
    private java.util.UUID ownerId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private SkillCategory category;

    @Column(nullable = false, length = 100) // unique per owner (V10 index), not globally
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 100)
    private String icon;

    @Column(nullable = false)
    private int proficiency;

    @Column(nullable = false)
    private boolean featured = false;

    @Column(name = "display_order", nullable = false)
    private int displayOrder = 0;

    @Column(name = "years_experience", precision = 4, scale = 1)
    private BigDecimal yearsExperience = BigDecimal.ZERO;

    @ManyToMany(mappedBy = "technologies")
    private Set<Project> relatedProjects = new HashSet<>();

    public SkillCategory getCategory() { return category; }
    public void setCategory(SkillCategory category) { this.category = category; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getIcon() { return icon; }
    public void setIcon(String icon) { this.icon = icon; }
    public int getProficiency() { return proficiency; }
    public void setProficiency(int proficiency) { this.proficiency = proficiency; }
    public boolean isFeatured() { return featured; }
    public void setFeatured(boolean featured) { this.featured = featured; }
    public int getDisplayOrder() { return displayOrder; }
    public void setDisplayOrder(int displayOrder) { this.displayOrder = displayOrder; }
    public BigDecimal getYearsExperience() { return yearsExperience; }
    public void setYearsExperience(BigDecimal yearsExperience) { this.yearsExperience = yearsExperience; }
    public Set<Project> getRelatedProjects() { return relatedProjects; }
    public void setRelatedProjects(Set<Project> relatedProjects) { this.relatedProjects = relatedProjects; }
    public java.util.UUID getOwnerId() { return ownerId; }
    public void setOwnerId(java.util.UUID ownerId) { this.ownerId = ownerId; }

    /** VEYRA Phase 4: owning portfolio; null = legacy row (default portfolio). */
    @Column(name = "portfolio_id")
    private java.util.UUID portfolioId;

    @Override public java.util.UUID getPortfolioId() { return portfolioId; }
    @Override public void setPortfolioId(java.util.UUID portfolioId) { this.portfolioId = portfolioId; }
}
