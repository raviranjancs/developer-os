package com.raviranjan.os.dto.me;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Own lab-experiment payload (Phase 10 Lab module). PUT is a full
 * replacement; owner comes from the JWT. {@code slug} is auto-generated
 * from the title when blank and made globally unique with a numeric
 * suffix (legacy {@code lab_experiments.slug} is globally unique).
 * {@code status} is ACTIVE / COMPLETED / SHELVED (default ACTIVE);
 * {@code progress} is 0-100 (default 0).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MeLabDto(
        UUID id,
        @Size(max = 150) String slug,
        @NotBlank @Size(max = 200) String title,
        @Size(max = 20000) String objective,
        @Size(max = 20000) String description,
        @Size(max = 500) String technologies,
        @Size(max = 50) String status,
        @Min(0) @Max(100) Integer progress,
        @Size(max = 20000) String results,
        @Size(max = 500) String githubUrl,
        @Size(max = 500) String demoUrl,
        @Size(max = 20000) String lessonsLearned,
        LocalDate conductedAt
) {}
