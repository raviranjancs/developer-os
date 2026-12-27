package com.raviranjan.os.dto.me;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Own DSA-problem payload (Phase 10 Activity/DSA module). PUT is a full
 * replacement; owner comes from the JWT. {@code slug} is auto-generated
 * from the title when blank (no uniqueness constraint on DSA slugs).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MeDsaProblemDto(
        UUID id,
        @Size(max = 50) String platform,
        @Size(max = 100) String externalId,
        @NotBlank @Size(max = 200) String title,
        @Size(max = 200) String slug,
        @Size(max = 50) String difficulty,
        @Size(max = 500) String problemUrl
) {}
