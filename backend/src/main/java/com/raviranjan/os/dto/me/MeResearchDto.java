package com.raviranjan.os.dto.me;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Own research payload (Phase 10 Research module). PUT is a full
 * replacement; owner comes from the JWT. {@code slug} is auto-generated
 * from the title when blank and made globally unique with a numeric
 * suffix (legacy {@code research.slug} is globally unique).
 * {@code status} is IN_PROGRESS / SUBMITTED / PUBLISHED / ARCHIVED
 * (default IN_PROGRESS).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MeResearchDto(
        UUID id,
        @Size(max = 150) String slug,
        @NotBlank @Size(max = 200) String title,
        @Size(max = 20000) String abstractText,
        @Size(max = 500) String authors,
        @Size(max = 50) String status,
        @Size(max = 200) String publication,
        @Size(max = 150) String doi,
        @Size(max = 500) String pdfUrl,
        @Size(max = 500) String githubUrl,
        @Size(max = 20000) String methodology,
        @Size(max = 20000) String results,
        LocalDate publishedDate
) {}
