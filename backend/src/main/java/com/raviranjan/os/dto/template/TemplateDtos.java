package com.raviranjan.os.dto.template;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.raviranjan.os.domain.enums.TemplatePricingType;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Template registry DTOs (Phase 5). This is the contract the {@code web/}
 * marketplace builds against; field names are stable.
 *
 * <p>{@code entitled}: true for FREE templates and for an owner who holds
 * an entitlement; on the public list it is true iff the template is FREE;
 * on the super-admin list premium templates report {@code null} (no owner
 * context). {@code selected} is only meaningful on {@code /me/template}
 * (true there); it is false on the public and super-admin lists.
 */
public final class TemplateDtos {

    private TemplateDtos() {}

    public record TemplateDto(
            String key,
            String name,
            String category,
            String description,
            String previewImageUrl,
            String pricingType,
            BigDecimal priceAmount,
            String currency,
            String status,
            int version,
            String compatibility,
            int sortOrder,
            Boolean entitled,
            boolean selected
    ) {}

    /** {@code GET/PUT /api/v1/me/template} payload. */
    public record MeTemplateDto(
            TemplateDto template,
            Map<String, String> themeOptions
    ) {}

    /**
     * {@code PUT /api/v1/me/template} body. {@code themeOptions} may be
     * omitted (keeps current/defaults) or partial (missing accent/mode keep
     * current/defaults). Unknown theme keys are ignored; known keys are
     * allowlist-validated.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SelectTemplateRequest(
            String templateKey,
            Map<String, String> themeOptions
    ) {}

    /**
     * Super-admin create/update body. On create, {@code key} is required
     * and the template starts as DRAFT. On update the key is immutable
     * (path wins; a differing body key is a 400) and null fields keep
     * their current values, so both full-object and partial PUTs work.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AdminTemplateRequest(
            String key,
            String name,
            String category,
            String description,
            String previewImageUrl,
            TemplatePricingType pricingType,
            BigDecimal priceAmount,
            String currency,
            String compatibility,
            Integer sortOrder
    ) {}

    /** Optional {@code POST /api/v1/super-admin/templates/{key}/publish} body. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PublishTemplateRequest(String changelog) {}
}
