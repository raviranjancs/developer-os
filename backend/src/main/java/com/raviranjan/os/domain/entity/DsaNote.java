package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "dsa_notes")
public class DsaNote extends BaseEntity implements PortfolioScoped {

    /** Owning Shilp user; null = legacy platform-owner content (pre-Phase 2). */
    @Column(name = "owner_id")
    private java.util.UUID ownerId;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "problem_id", nullable = false)
    private DsaProblem problem;

    @Column(length = 150)
    private String pattern;

    @Column(name = "time_complexity", length = 50)
    private String timeComplexity;

    @Column(name = "space_complexity", length = 50)
    private String spaceComplexity;

    @Column(name = "solution_code", columnDefinition = "TEXT")
    private String solutionCode;

    @Column(columnDefinition = "TEXT")
    private String explanation;

    public DsaProblem getProblem() { return problem; }
    public void setProblem(DsaProblem problem) { this.problem = problem; }
    public String getPattern() { return pattern; }
    public void setPattern(String pattern) { this.pattern = pattern; }
    public String getTimeComplexity() { return timeComplexity; }
    public void setTimeComplexity(String timeComplexity) { this.timeComplexity = timeComplexity; }
    public String getSpaceComplexity() { return spaceComplexity; }
    public void setSpaceComplexity(String spaceComplexity) { this.spaceComplexity = spaceComplexity; }
    public String getSolutionCode() { return solutionCode; }
    public void setSolutionCode(String solutionCode) { this.solutionCode = solutionCode; }
    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }
    public java.util.UUID getOwnerId() { return ownerId; }
    public void setOwnerId(java.util.UUID ownerId) { this.ownerId = ownerId; }

    /** VEYRA Phase 4: owning portfolio; null = legacy row (default portfolio). */
    @Column(name = "portfolio_id")
    private java.util.UUID portfolioId;

    @Override public java.util.UUID getPortfolioId() { return portfolioId; }
    @Override public void setPortfolioId(java.util.UUID portfolioId) { this.portfolioId = portfolioId; }
}
