package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * A user's chosen Showcase template + theme (Phase 5), one row per user.
 *
 * <p>Why both this and {@code portfolios.template_key}: the preference is
 * the user's <em>choice</em> (template + accent/mode theme), while the
 * portfolio row is <em>publication state</em> (what the last publish used).
 * Selection keeps them in sync; they only diverge when publish falls back
 * to {@code showcase-default} because the chosen template was archived or
 * removed — the preference is retained so re-publishing the template
 * restores the user's choice without re-selecting.
 *
 * <p>Accent/mode are allowlisted in the service layer
 * (accent: ink/teal/amber/crimson/forest/slate; mode: auto/light/dark) and
 * by CHECK constraints in migration V12.
 */
@Entity
@Table(name = "user_template_preferences")
public class UserTemplatePreference extends BaseEntity {

    @Column(name = "user_id", nullable = false, unique = true)
    private UUID userId;

    @Column(name = "template_key", nullable = false, length = 100)
    private String templateKey;

    @Column(name = "theme_accent", nullable = false, length = 30)
    private String accent = "ink";

    @Column(name = "theme_mode", nullable = false, length = 30)
    private String mode = "auto";

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getTemplateKey() { return templateKey; }
    public void setTemplateKey(String templateKey) { this.templateKey = templateKey; }
    public String getAccent() { return accent; }
    public void setAccent(String accent) { this.accent = accent; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
}
