package com.raviranjan.os.dto.integration;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.Map;

/** Phase 23 per-user integration stats payloads. See docs/PHASE23-backend.md. */
public final class IntegrationStatsDtos {

    private IntegrationStatsDtos() {}

    /**
     * GET /api/v1/public/u/{username}/activity data. {@code providers}
     * keys are lowercase {@code github}/{@code leetcode}/{@code gfg};
     * a provider the user has not connected, has disabled, or whose
     * stats could not be fetched (and has no cache) is simply absent.
     * Each provider object carries {@code fetchedAt} (ISO instant) and
     * {@code stale} (true when a refresh failed and cached data is
     * being served). Top-level {@code fetchedAt} is the newest
     * provider fetch time, or null when no provider is present.
     */
    public record PublicActivityResponse(
            Map<String, JsonNode> providers,
            Instant fetchedAt
    ) {}

    /**
     * POST /api/v1/me/integrations/{provider}/sync data. HTTP 200 in
     * all provider-outcome cases: {@code synced=true} on a fresh
     * fetch; {@code synced=false, stale=true} when the refresh failed
     * but cached stats exist ({@code stats} holds them);
     * {@code synced=false, stale=false, stats=null} when nothing
     * could be fetched and nothing is cached. Unknown provider = 400,
     * not connected (or another user's) = 404, disabled = 400.
     */
    public record IntegrationSyncResponse(
            boolean synced,
            String provider,
            String username,
            boolean stale,
            Instant fetchedAt,
            String message,
            JsonNode stats
    ) {}
}
