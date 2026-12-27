package com.raviranjan.os.domain.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable snapshot of a portfolio at publish time (Phase 4). The public
 * API serves the latest snapshot only; editing draft content afterwards
 * has no public effect until the owner publishes again, which appends a
 * new row (history is kept for audit/rollback).
 */
@Entity
@Table(name = "portfolio_publications")
public class PortfolioPublication {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "portfolio_id", nullable = false)
    private UUID portfolioId;

    /** Serialized public payload (PublicPortfolioDto JSON). Public fields only. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(name = "published_at", nullable = false)
    private Instant publishedAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getOwnerId() { return ownerId; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }
    public UUID getPortfolioId() { return portfolioId; }
    public void setPortfolioId(UUID portfolioId) { this.portfolioId = portfolioId; }
    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }
    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
}
