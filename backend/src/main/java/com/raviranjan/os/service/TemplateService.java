package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.AuditLog;
import com.raviranjan.os.domain.entity.Portfolio;
import com.raviranjan.os.domain.entity.Template;
import com.raviranjan.os.domain.entity.TemplateVersion;
import com.raviranjan.os.domain.entity.UserTemplatePreference;
import com.raviranjan.os.domain.enums.TemplatePricingType;
import com.raviranjan.os.domain.enums.TemplateStatus;
import com.raviranjan.os.dto.template.TemplateDtos.AdminTemplateRequest;
import com.raviranjan.os.dto.template.TemplateDtos.MeTemplateDto;
import com.raviranjan.os.dto.template.TemplateDtos.SelectTemplateRequest;
import com.raviranjan.os.dto.template.TemplateDtos.TemplateDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.EntitlementRequiredException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.AuditLogRepository;
import com.raviranjan.os.repository.PortfolioRepository;
import com.raviranjan.os.repository.TemplateRepository;
import com.raviranjan.os.repository.TemplateVersionRepository;
import com.raviranjan.os.repository.UserTemplatePreferenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Phase 5 template registry: public catalogue, owner selection + theme,
 * and super-admin management.
 *
 * <p>Templates are trusted frontend components identified by key; this
 * service only stores/serves metadata and never executes template code.
 * Ownership always comes from the JWT principal (controllers pass the
 * owner id); entitlement is decided server-side by
 * {@link TemplateEntitlementService}, never from client input.
 */
@Service
@Transactional
public class TemplateService {

    public static final Set<String> ALLOWED_ACCENTS =
            Set.of("ink", "teal", "amber", "crimson", "forest", "slate");
    public static final Set<String> ALLOWED_MODES = Set.of("auto", "light", "dark");
    public static final String DEFAULT_ACCENT = "ink";
    public static final String DEFAULT_MODE = "auto";

    private static final Pattern KEY_PATTERN =
            Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final Pattern CURRENCY_PATTERN = Pattern.compile("^[A-Z]{3}$");

    private final TemplateRepository templateRepository;
    private final TemplateVersionRepository templateVersionRepository;
    private final UserTemplatePreferenceRepository preferenceRepository;
    private final PortfolioRepository portfolioRepository;
    private final AuditLogRepository auditLogRepository;
    private final TemplateEntitlementService entitlementService;

    public TemplateService(TemplateRepository templateRepository,
                           TemplateVersionRepository templateVersionRepository,
                           UserTemplatePreferenceRepository preferenceRepository,
                           PortfolioRepository portfolioRepository,
                           AuditLogRepository auditLogRepository,
                           TemplateEntitlementService entitlementService) {
        this.templateRepository = templateRepository;
        this.templateVersionRepository = templateVersionRepository;
        this.preferenceRepository = preferenceRepository;
        this.portfolioRepository = portfolioRepository;
        this.auditLogRepository = auditLogRepository;
        this.entitlementService = entitlementService;
    }

    // ---------------------------------------------------------------
    // Public catalogue
    // ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<TemplateDto> listPublic() {
        return templateRepository
                .findByStatusOrderBySortOrderAscNameAsc(TemplateStatus.PUBLISHED)
                .stream()
                .map(t -> toDto(t, t.getPricingType() == TemplatePricingType.FREE, false))
                .toList();
    }

    /** Draft/archived/unknown keys are all a plain 404 in public. */
    @Transactional(readOnly = true)
    public TemplateDto getPublic(String key) {
        Template template = requirePublished(key);
        return toDto(template, template.getPricingType() == TemplatePricingType.FREE, false);
    }

    /** Published template or 404. Also used for owner preview of any published template. */
    @Transactional(readOnly = true)
    public Template requirePublished(String key) {
        Template template = key == null ? null
                : templateRepository.findByKey(key.trim()).orElse(null);
        if (template == null || template.getStatus() != TemplateStatus.PUBLISHED) {
            throw new ResourceNotFoundException("Template not found");
        }
        return template;
    }

    // ---------------------------------------------------------------
    // Owner selection + theme
    // ---------------------------------------------------------------

    /**
     * Current selection. Auto-defaults to {@code showcase-default} when
     * the user has neither a preference nor a portfolio row yet. If the
     * selected template was archived it is still reported (honest state);
     * publish falls back instead (see {@link #resolveKeyForPublish}).
     */
    @Transactional(readOnly = true)
    public MeTemplateDto getMeTemplate(UUID ownerId) {
        UserTemplatePreference preference = preferenceRepository.findByUserId(ownerId).orElse(null);
        String key = currentSelectionKey(ownerId, preference);
        Template template = templateRepository.findByKey(key).orElse(null);
        if (template == null) {
            // Registry row removed: report the default rather than breaking
            // the dashboard. The seeder normally guarantees the row exists.
            template = templateRepository.findByKey(Portfolio.DEFAULT_TEMPLATE_KEY)
                    .orElseGet(TemplateService::syntheticDefaultTemplate);
            key = template.getKey();
        }
        boolean entitled = entitlementService.isEntitled(ownerId, template);
        return new MeTemplateDto(toDto(template, entitled, true), themeOptions(preference));
    }

    /**
     * Select a published template + theme. Unknown/draft/archived = 404,
     * premium without entitlement = 403 TEMPLATE_ENTITLEMENT_REQUIRED,
     * invalid accent/mode = 400. On success the preference (choice) and
     * {@code portfolios.template_key} (publication state) are kept in sync.
     * The published snapshot is untouched until the owner re-publishes.
     */
    public MeTemplateDto selectTemplate(UUID ownerId, SelectTemplateRequest request) {
        if (request == null || request.templateKey() == null || request.templateKey().isBlank()) {
            throw new BadRequestException("templateKey is required.");
        }
        Template template = requirePublished(request.templateKey());
        UserTemplatePreference existing = preferenceRepository.findByUserId(ownerId).orElse(null);
        Map<String, String> theme = mergeTheme(existing, request.themeOptions());
        if (!entitlementService.isEntitled(ownerId, template)) {
            throw new EntitlementRequiredException(template.getKey());
        }

        UserTemplatePreference preference = existing != null ? existing : new UserTemplatePreference();
        preference.setUserId(ownerId);
        preference.setTemplateKey(template.getKey());
        preference.setAccent(theme.get("accent"));
        preference.setMode(theme.get("mode"));
        preferenceRepository.save(preference);

        Portfolio portfolio = portfolioRepository.findFirstByOwnerIdOrderByIsDefaultDescCreatedAtAsc(ownerId).orElseGet(() -> {
            Portfolio created = new Portfolio();
            created.setOwnerId(ownerId);
            created.setDefault(true);
            created.setSlug("main");
            created.setName("Main portfolio");
            return created;
        });
        portfolio.setTemplateKey(template.getKey());
        portfolio.setThemeAccent(theme.get("accent"));
        portfolio.setThemeMode(theme.get("mode"));
        portfolioRepository.save(portfolio);

        return new MeTemplateDto(toDto(template, true, true), theme);
    }

    /** Selected template key: preference wins, then portfolio row, then default. */
    @Transactional(readOnly = true)
    public String currentSelectionKey(UUID ownerId) {
        return currentSelectionKey(ownerId, preferenceRepository.findByUserId(ownerId).orElse(null));
    }

    private String currentSelectionKey(UUID ownerId, UserTemplatePreference preference) {
        if (preference != null && preference.getTemplateKey() != null
                && !preference.getTemplateKey().isBlank()) {
            return preference.getTemplateKey();
        }
        return portfolioRepository.findFirstByOwnerIdOrderByIsDefaultDescCreatedAtAsc(ownerId)
                .map(Portfolio::getTemplateKey)
                .filter(k -> k != null && !k.isBlank())
                .orElse(Portfolio.DEFAULT_TEMPLATE_KEY);
    }

    /** Current theme options, or defaults {accent: ink, mode: auto}. */
    @Transactional(readOnly = true)
    public Map<String, String> themeOptionsFor(UUID ownerId) {
        return themeOptions(preferenceRepository.findByUserId(ownerId).orElse(null));
    }

    /**
     * Publish-time gate (defence in depth; selection already gates):
     * a selected premium template without entitlement fails publish with
     * 403 TEMPLATE_ENTITLEMENT_REQUIRED. A selected template whose row is
     * missing/draft/archived falls back to {@code showcase-default}
     * instead of breaking publish — the preference is retained, only the
     * portfolio row/snapshot use the fallback.
     */
    @Transactional(readOnly = true)
    public String resolveKeyForPublish(UUID ownerId) {
        String key = currentSelectionKey(ownerId);
        Template template = templateRepository.findByKey(key).orElse(null);
        if (template == null || template.getStatus() != TemplateStatus.PUBLISHED) {
            return Portfolio.DEFAULT_TEMPLATE_KEY;
        }
        if (!entitlementService.isEntitled(ownerId, template)) {
            throw new EntitlementRequiredException(template.getKey());
        }
        return template.getKey();
    }

    // ---------------------------------------------------------------
    // Phase 11 per-portfolio template/theme helpers
    // ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public boolean isPremium(UUID ownerId) {
        return entitlementService.isPremium(ownerId);
    }

    /** Published template + entitlement gate for one portfolio. */
    @Transactional(readOnly = true)
    public Template requireEntitledTemplate(UUID ownerId, String key) {
        Template template = requirePublished(key);
        if (!entitlementService.isEntitled(ownerId, template)) {
            throw new EntitlementRequiredException(template.getKey());
        }
        return template;
    }

    /** Validate/normalize accent+mode, falling back to given current values. */
    public Map<String, String> validateTheme(Map<String, String> requested,
                                             String currentAccent, String currentMode) {
        Map<String, String> out = new LinkedHashMap<>();
        String accent = requested != null && requested.get("accent") != null
                ? requested.get("accent").trim().toLowerCase(java.util.Locale.ROOT)
                : (currentAccent != null ? currentAccent : DEFAULT_ACCENT);
        String mode = requested != null && requested.get("mode") != null
                ? requested.get("mode").trim().toLowerCase(java.util.Locale.ROOT)
                : (currentMode != null ? currentMode : DEFAULT_MODE);
        if (!ALLOWED_ACCENTS.contains(accent)) {
            throw new BadRequestException("accent must be one of " + ALLOWED_ACCENTS + ".");
        }
        if (!ALLOWED_MODES.contains(mode)) {
            throw new BadRequestException("mode must be one of " + ALLOWED_MODES + ".");
        }
        out.put("accent", accent);
        out.put("mode", mode);
        return out;
    }

    /** Publish gate for a specific portfolio's template key. */
    @Transactional(readOnly = true)
    public String resolveKeyForPortfolioPublish(UUID ownerId, String portfolioTemplateKey) {
        if (portfolioTemplateKey == null || portfolioTemplateKey.isBlank()) {
            return resolveKeyForPublish(ownerId);
        }
        Template template = templateRepository.findByKey(portfolioTemplateKey.trim()).orElse(null);
        if (template == null || template.getStatus() != TemplateStatus.PUBLISHED) {
            return Portfolio.DEFAULT_TEMPLATE_KEY;
        }
        if (!entitlementService.isEntitled(ownerId, template)) {
            throw new EntitlementRequiredException(template.getKey());
        }
        return template.getKey();
    }

    // ---------------------------------------------------------------
    // Super-admin management (audited)
    // ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<TemplateDto> listAllForAdmin() {
        return templateRepository.findAllByOrderBySortOrderAscNameAsc().stream()
                .map(t -> toDto(t,
                        t.getPricingType() == TemplatePricingType.FREE ? Boolean.TRUE : null,
                        false))
                .toList();
    }

    public TemplateDto createForAdmin(String principal, AdminTemplateRequest request) {
        if (request == null) {
            throw new BadRequestException("Template details are required.");
        }
        String key = request.key() == null ? null : request.key().trim();
        if (key == null || key.length() > 100 || !KEY_PATTERN.matcher(key).matches()) {
            throw new BadRequestException(
                    "key must match ^[a-z0-9]+(-[a-z0-9]+)*$ and be at most 100 characters.");
        }
        if (templateRepository.existsByKey(key)) {
            throw new BadRequestException("A template with key '" + key + "' already exists.");
        }
        Template template = new Template();
        template.setKey(key);
        template.setStatus(TemplateStatus.DRAFT);
        template.setVersion(1);
        applyAdminFields(template, request, true);
        Template saved = templateRepository.save(template);
        audit(principal, "TEMPLATE_CREATE", saved, null, summarize(saved));
        return toAdminDto(saved);
    }

    public TemplateDto updateForAdmin(String principal, String key, AdminTemplateRequest request) {
        Template template = requireAny(key);
        if (request == null) {
            throw new BadRequestException("Template details are required.");
        }
        if (request.key() != null && !request.key().trim().equals(template.getKey())) {
            throw new BadRequestException("Template key is immutable.");
        }
        String oldState = summarize(template);
        applyAdminFields(template, request, false);
        Template saved = templateRepository.save(template);
        audit(principal, "TEMPLATE_UPDATE", saved, oldState, summarize(saved));
        return toAdminDto(saved);
    }

    /**
     * Publish (or re-publish). First publish creates the version row for
     * the current version; re-publishing bumps the version and appends a
     * new row. Publishing an archived template restores it.
     */
    public TemplateDto publishForAdmin(String principal, String key, String changelog) {
        Template template = requireAny(key);
        String oldState = summarize(template);
        Template saved = templateRepository.save(template);
        if (templateVersionRepository.existsByTemplateIdAndVersion(saved.getId(), saved.getVersion())) {
            saved.setVersion(saved.getVersion() + 1);
            saved = templateRepository.save(saved);
        }
        TemplateVersion version = new TemplateVersion();
        version.setTemplateId(saved.getId());
        version.setVersion(saved.getVersion());
        version.setChangelog(changelog == null || changelog.isBlank() ? null : changelog.trim());
        templateVersionRepository.save(version);
        saved.setStatus(TemplateStatus.PUBLISHED);
        saved = templateRepository.save(saved);
        audit(principal, "TEMPLATE_PUBLISH", saved, oldState, summarize(saved));
        return toAdminDto(saved);
    }

    public TemplateDto unpublishForAdmin(String principal, String key) {
        return changeStatus(principal, key, TemplateStatus.DRAFT, "TEMPLATE_UNPUBLISH");
    }

    public TemplateDto archiveForAdmin(String principal, String key) {
        return changeStatus(principal, key, TemplateStatus.ARCHIVED, "TEMPLATE_ARCHIVE");
    }

    private TemplateDto changeStatus(String principal, String key,
                                     TemplateStatus status, String action) {
        Template template = requireAny(key);
        String oldState = summarize(template);
        template.setStatus(status);
        Template saved = templateRepository.save(template);
        audit(principal, action, saved, oldState, summarize(saved));
        return toAdminDto(saved);
    }

    private Template requireAny(String key) {
        return (key == null ? java.util.Optional.<Template>empty()
                : templateRepository.findByKey(key.trim()))
                .orElseThrow(() -> new ResourceNotFoundException("Template not found"));
    }

    /**
     * Shared create/update validation. Create requires name + pricingType;
     * update merges (null keeps current). FREE templates always store a
     * null price; premium requires priceAmount >= 0. Currency defaults to
     * INR and must be a 3-letter code.
     */
    private void applyAdminFields(Template template, AdminTemplateRequest request, boolean create) {
        if (request.name() != null) {
            if (request.name().isBlank()) {
                throw new BadRequestException("name is required.");
            }
            template.setName(request.name().trim());
        } else if (create) {
            throw new BadRequestException("name is required.");
        }
        if (request.category() != null) {
            template.setCategory(blankToNull(request.category()));
        } else if (create && template.getCategory() == null) {
            template.setCategory("General");
        }
        if (request.description() != null) {
            template.setDescription(blankToNull(request.description()));
        }
        if (request.previewImageUrl() != null) {
            template.setPreviewImageUrl(blankToNull(request.previewImageUrl()));
        }
        if (request.pricingType() != null) {
            template.setPricingType(request.pricingType());
        } else if (create) {
            throw new BadRequestException("pricingType is required (FREE, ONE_TIME or SUBSCRIPTION).");
        }
        if (request.priceAmount() != null) {
            template.setPriceAmount(request.priceAmount());
        }
        if (template.getPricingType() == TemplatePricingType.FREE) {
            template.setPriceAmount(null);
        } else {
            if (template.getPriceAmount() == null) {
                throw new BadRequestException("priceAmount is required for premium templates.");
            }
            if (template.getPriceAmount().compareTo(BigDecimal.ZERO) < 0) {
                throw new BadRequestException("priceAmount must be >= 0.");
            }
        }
        if (request.currency() != null) {
            String currency = request.currency().trim().toUpperCase();
            if (!CURRENCY_PATTERN.matcher(currency).matches()) {
                throw new BadRequestException("currency must be a 3-letter code (e.g. INR).");
            }
            template.setCurrency(currency);
        } else if (template.getCurrency() == null) {
            template.setCurrency("INR");
        }
        if (request.compatibility() != null) {
            template.setCompatibility(blankToNull(request.compatibility()));
        }
        if (request.sortOrder() != null) {
            template.setSortOrder(request.sortOrder());
        }
    }

    private void audit(String principal, String action, Template template,
                       String oldState, String newState) {
        AuditLog log = new AuditLog();
        log.setPrincipal(principal);
        log.setAction(action);
        log.setEntityName("Template");
        log.setEntityId(template.getKey());
        log.setOldState(oldState);
        log.setNewState(newState);
        auditLogRepository.save(log);
    }

    /** Non-secret state summary for audit logs. */
    private static String summarize(Template t) {
        return "key=" + t.getKey()
                + " status=" + t.getStatus()
                + " pricingType=" + t.getPricingType()
                + " priceAmount=" + t.getPriceAmount()
                + " currency=" + t.getCurrency()
                + " version=" + t.getVersion()
                + " sortOrder=" + t.getSortOrder();
    }

    // ---------------------------------------------------------------
    // Theme + DTO helpers
    // ---------------------------------------------------------------

    /**
     * Merge requested theme over current/defaults and allowlist-validate.
     * Missing themeOptions (or missing accent/mode) keeps current values;
     * unknown keys are ignored for forward compatibility.
     */
    static Map<String, String> mergeTheme(UserTemplatePreference existing,
                                          Map<String, String> requested) {
        Map<String, String> current = themeOptions(existing);
        String accent = current.get("accent");
        String mode = current.get("mode");
        if (requested != null) {
            if (requested.get("accent") != null) {
                accent = requested.get("accent").trim().toLowerCase();
                if (!ALLOWED_ACCENTS.contains(accent)) {
                    throw new BadRequestException("accent must be one of " + ALLOWED_ACCENTS + ".");
                }
            }
            if (requested.get("mode") != null) {
                mode = requested.get("mode").trim().toLowerCase();
                if (!ALLOWED_MODES.contains(mode)) {
                    throw new BadRequestException("mode must be one of " + ALLOWED_MODES + ".");
                }
            }
        }
        Map<String, String> theme = new LinkedHashMap<>();
        theme.put("accent", accent);
        theme.put("mode", mode);
        return theme;
    }

    static Map<String, String> themeOptions(UserTemplatePreference preference) {
        Map<String, String> theme = new LinkedHashMap<>();
        theme.put("accent", preference != null && ALLOWED_ACCENTS.contains(preference.getAccent())
                ? preference.getAccent() : DEFAULT_ACCENT);
        theme.put("mode", preference != null && ALLOWED_MODES.contains(preference.getMode())
                ? preference.getMode() : DEFAULT_MODE);
        return theme;
    }

    public static Map<String, String> defaultThemeOptions() {
        Map<String, String> theme = new LinkedHashMap<>();
        theme.put("accent", DEFAULT_ACCENT);
        theme.put("mode", DEFAULT_MODE);
        return theme;
    }

    private TemplateDto toAdminDto(Template template) {
        return toDto(template,
                template.getPricingType() == TemplatePricingType.FREE ? Boolean.TRUE : null,
                false);
    }

    private TemplateDto toDto(Template t, Boolean entitled, boolean selected) {
        return new TemplateDto(
                t.getKey(), t.getName(), t.getCategory(), t.getDescription(),
                t.getPreviewImageUrl(),
                t.getPricingType() != null ? t.getPricingType().name() : null,
                t.getPriceAmount(), t.getCurrency(),
                t.getStatus() != null ? t.getStatus().name() : null,
                t.getVersion(), t.getCompatibility(), t.getSortOrder(),
                entitled, selected);
    }

    /** Last-resort default if the registry row is missing (seeder normally ensures it). */
    private static Template syntheticDefaultTemplate() {
        Template template = new Template();
        template.setKey(Portfolio.DEFAULT_TEMPLATE_KEY);
        template.setName("Showcase Default");
        template.setCategory("Signature");
        template.setPricingType(TemplatePricingType.FREE);
        template.setCurrency("INR");
        template.setStatus(TemplateStatus.PUBLISHED);
        template.setVersion(1);
        template.setSortOrder(1);
        return template;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
