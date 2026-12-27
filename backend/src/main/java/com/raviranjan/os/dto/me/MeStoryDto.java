package com.raviranjan.os.dto.me;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Own contribution-story payload (Phase 10). PUT is a full replacement;
 * owner comes from the JWT. {@code contributionDate} defaults to today
 * when omitted (the column is NOT NULL).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MeStoryDto(
        UUID id,
        @Size(max = 200) String repository,
        @NotBlank @Size(max = 200) String title,
        @Size(max = 20000) String whatIContributed,
        @Size(max = 20000) String whyIContributed,
        @Size(max = 20000) String problem,
        @Size(max = 20000) String whatILearned,
        @Size(max = 20000) String impact,
        @Size(max = 500) String technologies,
        LocalDate contributionDate,
        @Size(max = 500) String prUrl,
        @Size(max = 500) String issueUrl
) {}
