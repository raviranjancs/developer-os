package com.raviranjan.os.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

/**
 * Append-only version history for a template (Phase 5). One row is created
 * when a template is first published (version 1) and a new row with an
 * incremented version on every subsequent publish.
 *
 * <p>References the template by {@code template_id} FK (not the key string)
 * so the key stays a display/lookup identifier; the unique constraint is
 * {@code (template_id, version)}.
 */
@Entity
@Table(name = "template_versions",
        uniqueConstraints = @UniqueConstraint(
                name = "ux_template_versions_template_version",
                columnNames = {"template_id", "version"}))
public class TemplateVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "template_id", nullable = false)
    private UUID templateId;

    @Column(nullable = false)
    private int version;

    @Column(columnDefinition = "TEXT")
    private String changelog;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getTemplateId() { return templateId; }
    public void setTemplateId(UUID templateId) { this.templateId = templateId; }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public String getChangelog() { return changelog; }
    public void setChangelog(String changelog) { this.changelog = changelog; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
