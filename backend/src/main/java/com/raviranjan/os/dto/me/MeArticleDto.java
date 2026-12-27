package com.raviranjan.os.dto.me;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/**
 * Own-article payload (Phase 10 Writing module). PUT is a full replacement
 * of editable fields; owner comes from the JWT, never from this payload.
 * {@code slug} is auto-generated from the title when blank and made
 * globally unique with a numeric suffix (the legacy {@code articles.slug}
 * column is globally unique). {@code status} is one of
 * DRAFT / PUBLISHED / ARCHIVED (default DRAFT); publishing stamps
 * {@code publishedAt} when it is not supplied.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MeArticleDto(
        UUID id,
        @Size(max = 150) String slug,
        @NotBlank @Size(max = 200) String title,
        @Size(max = 2000) String summary,
        @Size(max = 100000) String content,
        @Size(max = 500) String coverImageUrl,
        @Size(max = 50) String status,
        Instant publishedAt,
        @Min(0) Integer readingTimeMinutes
) {}
