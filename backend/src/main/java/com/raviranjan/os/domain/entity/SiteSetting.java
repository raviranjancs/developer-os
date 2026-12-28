package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "site_settings",
        uniqueConstraints = @UniqueConstraint(
                name = "ux_site_settings_owner_key",
                columnNames = {"owner_id", "setting_key"}))
public class SiteSetting extends BaseEntity implements PortfolioScoped {

    /** Owning Shilp user; null = legacy platform-owner setting. */
    @Column(name = "owner_id")
    private java.util.UUID ownerId;

    // Unique per owner (V18 drops the legacy global unique constraint).
    // Owner rows store "key#<ownerId>" so they cannot collide before V18
    // is applied; the API only exposes the plain key. See MeSiteService.
    @Column(name = "setting_key", nullable = false, length = 100)
    private String settingKey;

    @Column(name = "setting_value", nullable = false, columnDefinition = "TEXT")
    private String settingValue;

    @Column(name = "setting_group", nullable = false, length = 50)
    private String settingGroup = "GENERAL";

    @Column(name = "is_public", nullable = false)
    private boolean isPublic = false;

    @Column(columnDefinition = "TEXT")
    private String description;

    public java.util.UUID getOwnerId() { return ownerId; }
    public void setOwnerId(java.util.UUID ownerId) { this.ownerId = ownerId; }
    public String getSettingKey() { return settingKey; }
    public void setSettingKey(String settingKey) { this.settingKey = settingKey; }
    public String getSettingValue() { return settingValue; }
    public void setSettingValue(String settingValue) { this.settingValue = settingValue; }
    public String getSettingGroup() { return settingGroup; }
    public void setSettingGroup(String settingGroup) { this.settingGroup = settingGroup; }
    public boolean isPublic() { return isPublic; }
    public void setPublic(boolean aPublic) { isPublic = aPublic; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    /** VEYRA Phase 4: owning portfolio; null = legacy row (default portfolio). */
    @Column(name = "portfolio_id")
    private java.util.UUID portfolioId;

    @Override public java.util.UUID getPortfolioId() { return portfolioId; }
    @Override public void setPortfolioId(java.util.UUID portfolioId) { this.portfolioId = portfolioId; }
}
