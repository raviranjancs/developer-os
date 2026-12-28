package com.raviranjan.os.dto.me;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/**
 * Own integration-account view (Phase 10). Only GITHUB / LEETCODE / GFG
 * are exposed to platform users. Credentials are never part of this
 * payload, in either direction.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MeIntegrationDto(
        UUID id,
        String provider,
        String accountIdentifier,
        boolean enabled,
        String profileUrl,
        Instant lastSyncAt
) {
    /** Upsert body for {@code PUT /api/v1/me/integrations/{provider}}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UpsertRequest(
            @NotBlank @Size(max = 150) String accountIdentifier,
            Boolean enabled
    ) {}
}
