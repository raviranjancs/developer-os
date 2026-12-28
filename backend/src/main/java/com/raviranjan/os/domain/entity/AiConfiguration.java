package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "ai_configurations",
        uniqueConstraints = @UniqueConstraint(
                name = "ux_ai_configurations_owner",
                columnNames = {"owner_id"}))
public class AiConfiguration extends BaseEntity implements PortfolioScoped {

    /** Owning Shilp user; null = legacy platform-owner configuration. */
    @Column(name = "owner_id")
    private java.util.UUID ownerId;

    @Column(name = "is_enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "system_prompt", nullable = false, columnDefinition = "TEXT")
    private String systemPrompt;

    @Column(name = "model_name", nullable = false, length = 100)
    private String modelName = "gemini-1.5-pro";

    @Column(nullable = false)
    private double temperature = 0.0;

    @Column(name = "max_tokens", nullable = false)
    private int maxTokens = 1024;

    @Column(name = "api_key", length = 1024)
    private String apiKey;

    @Column(name = "enabled_sources", columnDefinition = "TEXT")
    private String enabledSources;

    /** Phase 20 BYOK provider selection: GEMINI/OPENAI/ANTHROPIC/OPENROUTER/CUSTOM. */
    @Column(name = "provider", length = 30)
    private String provider;

    /** Phase 20 CUSTOM provider base URL (https, SSRF-checked). */
    @Column(name = "base_url", length = 500)
    private String baseUrl;

    public java.util.UUID getOwnerId() { return ownerId; }
    public void setOwnerId(java.util.UUID ownerId) { this.ownerId = ownerId; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getSystemPrompt() { return systemPrompt; }
    public void setSystemPrompt(String systemPrompt) { this.systemPrompt = systemPrompt; }
    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }
    public double getTemperature() { return temperature; }
    public void setTemperature(double temperature) { this.temperature = temperature; }
    public int getMaxTokens() { return maxTokens; }
    public void setMaxTokens(int maxTokens) { this.maxTokens = maxTokens; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getEnabledSources() { return enabledSources; }
    public void setEnabledSources(String enabledSources) { this.enabledSources = enabledSources; }

    /** VEYRA Phase 4: owning portfolio; null = legacy row (default portfolio). */
    @Column(name = "portfolio_id")
    private java.util.UUID portfolioId;

    @Override public java.util.UUID getPortfolioId() { return portfolioId; }
    @Override public void setPortfolioId(java.util.UUID portfolioId) { this.portfolioId = portfolioId; }
}
