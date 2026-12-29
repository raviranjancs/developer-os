package com.raviranjan.os.dto.me;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Phase 8A resume preferences. PUT is a full replacement for the
 * selected portfolio (X-Portfolio-Id header, absent = default):
 * {@code template} one of classic/modern/minimal (null = classic),
 * {@code sectionOrder} a duplicate-free list of known section keys
 * (null = default order; omitted sections are appended in default
 * order), {@code hiddenSections} a duplicate-free list of known keys
 * (null = none hidden). Unknown/duplicate values are 400. The owner
 * and portfolio never come from this payload.
 */
public final class ResumePreferenceDtos {

    private ResumePreferenceDtos() {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UpdateRequest(
            @Size(max = 30) String template,
            @Size(max = 20) List<@Size(max = 30) String> sectionOrder,
            @Size(max = 20) List<@Size(max = 30) String> hiddenSections
    ) {}

    public record PreferenceDto(
            UUID portfolioId,
            String template,
            List<String> sectionOrder,
            List<String> hiddenSections,
            List<String> availableTemplates,
            List<String> availableSections
    ) {}
}
