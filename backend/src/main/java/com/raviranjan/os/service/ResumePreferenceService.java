package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Portfolio;
import com.raviranjan.os.domain.entity.ResumePreference;
import com.raviranjan.os.dto.me.ResumePreferenceDtos.PreferenceDto;
import com.raviranjan.os.dto.me.ResumePreferenceDtos.UpdateRequest;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.repository.ResumePreferenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Phase 8A: resume template / section order / hidden sections,
 * persisted per user + portfolio. The portfolio comes from
 * {@link PortfolioContext} (X-Portfolio-Id, absent = default, resolved
 * and ownership-checked by PortfolioScopeInterceptor, which also
 * blocks writes to LOCKED portfolios); without a context (internal
 * callers/tests) the owner's default portfolio is used. Section keys
 * match the web resume sheet exactly.
 */
@Service
@Transactional
public class ResumePreferenceService {

    public static final List<String> TEMPLATES = List.of("classic", "modern", "minimal");
    public static final String DEFAULT_TEMPLATE = "classic";
    public static final List<String> SECTIONS = List.of(
            "summary", "skills", "experience", "projects", "education", "credentials");

    private final ResumePreferenceRepository repository;
    private final PortfolioScopeService portfolioScopeService;

    public ResumePreferenceService(ResumePreferenceRepository repository,
                                   PortfolioScopeService portfolioScopeService) {
        this.repository = repository;
        this.portfolioScopeService = portfolioScopeService;
    }

    @Transactional(readOnly = true)
    public PreferenceDto get(UUID ownerId) {
        Target target = target(ownerId);
        return toDto(target.portfolioId(), find(ownerId, target).orElse(null));
    }

    /**
     * Preferences for one explicit portfolio (snapshot builder at
     * publish/preview time, where the portfolio is already resolved and
     * ownership-checked by the caller — never from a request payload).
     * A null portfolioId means the owner's default portfolio (legacy
     * unscoped build / preview before a portfolio row exists), including
     * the legacy null-portfolio row fallback for the default. A
     * non-default portfolio never inherits the default's preferences.
     * Defaults when unset.
     */
    @Transactional(readOnly = true)
    public PreferenceDto getForPortfolio(UUID ownerId, UUID portfolioId, boolean isDefault) {
        Target target;
        if (portfolioId != null) {
            target = new Target(portfolioId, isDefault);
        } else {
            Portfolio fallback = portfolioScopeService == null
                    ? null : portfolioScopeService.defaultPortfolio(ownerId);
            target = new Target(fallback == null ? null : fallback.getId(), true);
        }
        return toDto(target.portfolioId(), find(ownerId, target).orElse(null));
    }

    public PreferenceDto update(UUID ownerId, UpdateRequest request) {
        PortfolioContext.requireWritable(ownerId);
        // Validate everything before touching the row.
        String template = parseTemplate(request == null ? null : request.template());
        List<String> order = parseOrder(request == null ? null : request.sectionOrder());
        List<String> hidden = parseHidden(request == null ? null : request.hiddenSections());

        Target target = target(ownerId);
        ResumePreference row = find(ownerId, target).orElseGet(ResumePreference::new);
        row.setOwnerId(ownerId);
        // Adopt a legacy null-portfolio row into the default portfolio.
        row.setPortfolioId(target.portfolioId());
        row.setTemplate(template);
        row.setSectionOrder(String.join(",", order));
        row.setHiddenSections(String.join(",", hidden));
        return toDto(target.portfolioId(), repository.save(row));
    }

    private record Target(UUID portfolioId, boolean isDefault) {}

    private Target target(UUID ownerId) {
        PortfolioContext.Scope scope = PortfolioContext.forOwner(ownerId);
        if (scope != null) return new Target(scope.portfolioId(), scope.isDefault());
        Portfolio fallback = portfolioScopeService == null
                ? null : portfolioScopeService.defaultPortfolio(ownerId);
        return new Target(fallback == null ? null : fallback.getId(), true);
    }

    private java.util.Optional<ResumePreference> find(UUID ownerId, Target target) {
        if (target.portfolioId() != null) {
            var row = repository.findByOwnerIdAndPortfolioId(ownerId, target.portfolioId());
            if (row.isPresent() || !target.isDefault()) return row;
            // Default portfolio: fall back to the legacy null row.
        }
        return repository.findByOwnerIdAndPortfolioIdIsNull(ownerId);
    }

    private PreferenceDto toDto(UUID portfolioId, ResumePreference row) {
        if (row == null) {
            return new PreferenceDto(portfolioId, DEFAULT_TEMPLATE, SECTIONS, List.of(),
                    TEMPLATES, SECTIONS);
        }
        // Stored values were validated on write; re-normalize defensively
        // so a hand-edited row can never break the client contract.
        String template = TEMPLATES.contains(row.getTemplate())
                ? row.getTemplate() : DEFAULT_TEMPLATE;
        return new PreferenceDto(portfolioId, template,
                parseOrder(split(row.getSectionOrder()), true),
                parseHidden(split(row.getHiddenSections()), true),
                TEMPLATES, SECTIONS);
    }

    private String parseTemplate(String value) {
        if (value == null || value.isBlank()) return DEFAULT_TEMPLATE;
        String template = value.trim().toLowerCase(Locale.ROOT);
        if (!TEMPLATES.contains(template)) {
            throw new BadRequestException(
                    "Template must be one of " + String.join(", ", TEMPLATES));
        }
        return template;
    }

    private List<String> parseOrder(List<String> values) {
        return parseOrder(values, false);
    }

    /** Known, duplicate-free; omitted sections appended in default order. */
    private List<String> parseOrder(List<String> values, boolean lenient) {
        if (values == null) return SECTIONS;
        List<String> order = new ArrayList<>(normalize(values, "sectionOrder", lenient));
        for (String section : SECTIONS) {
            if (!order.contains(section)) order.add(section);
        }
        return List.copyOf(order);
    }

    private List<String> parseHidden(List<String> values) {
        return parseHidden(values, false);
    }

    private List<String> parseHidden(List<String> values, boolean lenient) {
        if (values == null) return List.of();
        // Keep canonical section order so responses are stable.
        Set<String> hidden = normalize(values, "hiddenSections", lenient);
        return SECTIONS.stream().filter(hidden::contains).toList();
    }

    private Set<String> normalize(List<String> values, String field, boolean lenient) {
        Set<String> seen = new LinkedHashSet<>();
        for (String raw : values) {
            String key = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
            if (!SECTIONS.contains(key)) {
                if (lenient) continue;
                throw new BadRequestException("Unknown resume section '" + raw
                        + "' in " + field + "; must be one of " + String.join(", ", SECTIONS));
            }
            if (!seen.add(key) && !lenient) {
                throw new BadRequestException(
                        "Duplicate resume section '" + key + "' in " + field);
            }
        }
        return seen;
    }

    private static List<String> split(String joined) {
        if (joined == null || joined.isBlank()) return List.of();
        return List.of(joined.split(","));
    }
}
