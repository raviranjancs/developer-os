package com.raviranjan.os.dto.me;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Own DSA-note payload (Phase 10). {@code problemId} must reference a
 * problem owned by the caller; another user's problem id is a 404.
 * {@code solutionCode} is private to the owner: it is never copied into
 * the public portfolio snapshot.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MeDsaNoteDto(
        UUID id,
        @NotNull UUID problemId,
        @Size(max = 150) String pattern,
        @Size(max = 50) String timeComplexity,
        @Size(max = 50) String spaceComplexity,
        @Size(max = 50000) String solutionCode,
        @Size(max = 20000) String explanation
) {}
