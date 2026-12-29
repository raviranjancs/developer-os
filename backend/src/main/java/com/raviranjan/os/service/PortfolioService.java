package com.raviranjan.os.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.raviranjan.os.common.PageResponse;
import com.raviranjan.os.domain.entity.AnalyticsEvent;
import com.raviranjan.os.domain.entity.ContactInquiry;
import com.raviranjan.os.domain.entity.Portfolio;
import com.raviranjan.os.domain.entity.PortfolioPublication;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.InquiryStatus;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import com.raviranjan.os.domain.enums.ProfileVisibility;
import com.raviranjan.os.dto.crm.ContactInquiryRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.CreatePortfolioRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.InboxItemDto;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PortfolioDto;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PortfolioListDto;
import com.raviranjan.os.dto.showcase.PortfolioDtos.UpdatePortfolioRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.InboxStatusUpdateRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PortfolioStatusDto;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PublicContactRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PublicContactResponse;
import com.raviranjan.os.dto.showcase.PortfolioDtos.SitemapUsernameDto;
import com.raviranjan.os.dto.showcase.PublicPortfolioDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.PortfolioLimitException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.AnalyticsEventRepository;
import com.raviranjan.os.repository.ContactInquiryRepository;
import com.raviranjan.os.repository.PortfolioPublicationRepository;
import com.raviranjan.os.repository.PortfolioRepository;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.service.security.ContactModerationService;
import com.raviranjan.os.service.security.ContactRateLimiter;
import com.raviranjan.os.service.security.PublicContactRateLimiter;
import com.raviranjan.os.service.security.ContactValidator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Phase 4 public portfolio engine: publish/unpublish/preview for the
 * owner, published-snapshot reads for the public, per-user contact
 * intake and the owner inbox.
 *
 * <p>Public reads are cached per lowercase username in memory for
 * {@link #CACHE_TTL} and invalidated on publish/unpublish. The existing
 * cache config is a plain {@code ConcurrentMapCacheManager} (no TTL, not
 * actually Redis), so a small TTL map here is the honest single-instance
 * choice; move to Redis before running multiple instances. A side effect
 * is that suspending/deleting a user takes up to the TTL to disappear
 * from cache.
 */
@Service
@Transactional
public class PortfolioService {

    static final Duration CACHE_TTL = Duration.ofSeconds(60);
    /** Aliases; the limit rule itself lives in EntitlementService. */
    public static final int FREE_PORTFOLIO_LIMIT = EntitlementService.FREE_PORTFOLIO_LIMIT;
    public static final int PREMIUM_PORTFOLIO_LIMIT = EntitlementService.PREMIUM_PORTFOLIO_LIMIT;
    public static final String DEFAULT_SLUG = "main";
    private static final java.util.regex.Pattern SLUG_PATTERN =
            java.util.regex.Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    // "resume"/"posts"/"articles" are public sub-routes under
    // /u/{username}/... (Phase 8A article pages), so no additional
    // portfolio may claim them as its slug (create or rename).
    private static final java.util.Set<String> RESERVED_SLUGS = java.util.Set.of(
            "main", "admin", "api", "dashboard", "login", "signup", "settings",
            "templates", "billing", "workspace", "preview", "inbox", "analytics",
            "activity", "contact", "ai", "resume", "posts", "articles");
    private static final Duration VIEW_DEDUPE_WINDOW = Duration.ofMinutes(1);

    private record CacheEntry(UUID ownerId, UUID portfolioId, PublicPortfolioDto payload, Instant expiresAt) {}

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final PortfolioRepository portfolioRepository;
    private final PortfolioPublicationRepository publicationRepository;
    private final ContactInquiryRepository contactInquiryRepository;
    private final AnalyticsEventRepository analyticsEventRepository;
    private final PortfolioSnapshotBuilder snapshotBuilder;
    private final ContactValidator contactValidator;
    private final ContactRateLimiter contactRateLimiter;
    private final ContactModerationService moderationService;
    private final TemplateService templateService;
    private final ObjectMapper objectMapper;
    /** Phase 13 notifications/audit; null in unit tests using the legacy constructor. */
    private final OwnerNotificationService ownerNotificationService;
    /** Phase 23 per (IP, username) public-contact limiter, 5/hour. */
    private final PublicContactRateLimiter publicContactRateLimiter;

    /** Phase 4 scope/reconcile; lazily built in legacy unit tests. */
    private PortfolioScopeService scopeService;
    /** Phase 4 deep-copy for duplicate; null in legacy unit tests (shallow copy). */
    private PortfolioContentCopier contentCopier;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setScopeService(PortfolioScopeService scopeService) { this.scopeService = scopeService; }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setContentCopier(PortfolioContentCopier contentCopier) { this.contentCopier = contentCopier; }

    PortfolioScopeService scopeService() {
        if (scopeService == null) {
            scopeService = new PortfolioScopeService(portfolioRepository, templateService::isPremium);
        }
        return scopeService;
    }

    /** Downgrade/upgrade reconciliation (also hooked from billing). */
    public int reconcilePortfolios(UUID ownerId) {
        int changed = scopeService().reconcile(ownerId);
        if (changed > 0) {
            userRepository.findById(ownerId).ifPresent(u -> invalidate(u.getUsername(), null));
            // Locked portfolios must leave the public cache immediately.
            publicCache.keySet().removeIf(k -> true);
        }
        return changed;
    }

    private final Map<String, CacheEntry> publicCache = new ConcurrentHashMap<>();
    /** ipHash|username -> last recorded view, for per-minute dedupe. */
    private final Map<String, Instant> recentViews = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public PortfolioService(UserRepository userRepository,
                            ProfileRepository profileRepository,
                            PortfolioRepository portfolioRepository,
                            PortfolioPublicationRepository publicationRepository,
                            ContactInquiryRepository contactInquiryRepository,
                            AnalyticsEventRepository analyticsEventRepository,
                            PortfolioSnapshotBuilder snapshotBuilder,
                            ContactValidator contactValidator,
                            ContactRateLimiter contactRateLimiter,
                            ContactModerationService moderationService,
                            TemplateService templateService,
                            ObjectMapper objectMapper,
                            OwnerNotificationService ownerNotificationService,
                            PublicContactRateLimiter publicContactRateLimiter) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.portfolioRepository = portfolioRepository;
        this.publicationRepository = publicationRepository;
        this.contactInquiryRepository = contactInquiryRepository;
        this.analyticsEventRepository = analyticsEventRepository;
        this.snapshotBuilder = snapshotBuilder;
        this.contactValidator = contactValidator;
        this.contactRateLimiter = contactRateLimiter;
        this.moderationService = moderationService;
        this.templateService = templateService;
        // Copy so snapshot JSON always uses ISO dates, whatever the
        // application mapper is configured with.
        this.objectMapper = objectMapper.copy().findAndRegisterModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        this.ownerNotificationService = ownerNotificationService;
        this.publicContactRateLimiter = publicContactRateLimiter != null
                ? publicContactRateLimiter : new PublicContactRateLimiter(5);
    }

    /** Legacy constructor (pre-Phase-13 unit tests): no notifications/audit. */
    public PortfolioService(UserRepository userRepository,
                            ProfileRepository profileRepository,
                            PortfolioRepository portfolioRepository,
                            PortfolioPublicationRepository publicationRepository,
                            ContactInquiryRepository contactInquiryRepository,
                            AnalyticsEventRepository analyticsEventRepository,
                            PortfolioSnapshotBuilder snapshotBuilder,
                            ContactValidator contactValidator,
                            ContactRateLimiter contactRateLimiter,
                            ContactModerationService moderationService,
                            TemplateService templateService,
                            ObjectMapper objectMapper) {
        this(userRepository, profileRepository, portfolioRepository, publicationRepository,
                contactInquiryRepository, analyticsEventRepository, snapshotBuilder,
                contactValidator, contactRateLimiter, moderationService, templateService,
                objectMapper, null, new PublicContactRateLimiter(5));
    }

    // ---------------------------------------------------------------
    // Owner: status / publish / unpublish / preview
    // ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public PortfolioStatusDto getStatus(UUID ownerId) {
        User user = requireUser(ownerId);
        Portfolio portfolio = defaultPortfolio(ownerId);
        return toStatusDto(user, portfolio);
    }

    public PortfolioStatusDto publish(UUID ownerId) {
        return publishPortfolio(ownerId, null);
    }

    /** Publish one portfolio (null id = default). Snapshot per portfolio. */
    public PortfolioStatusDto publishPortfolio(UUID ownerId, UUID portfolioId) {
        User user = requireUser(ownerId);
        if (!user.isActive()) {
            throw new BadRequestException("Your account is not active, so the portfolio cannot be published.");
        }
        reconcilePortfolios(ownerId);
        Portfolio portfolio = portfolioId == null
                ? ensureDefaultPortfolio(user)
                : requireOwnedPortfolio(ownerId, portfolioId);
        if (portfolio.isLocked()) {
            throw new PortfolioLimitException(PortfolioLimitException.PREMIUM_CODE,
                    "This portfolio is locked because your plan covers fewer portfolios. "
                            + "Its content is preserved; upgrade to publish it again.");
        }
        Profile profile = scopedProfile(ownerId, portfolio);
        if (profile == null || isBlank(profile.getFullName()) || isBlank(profile.getHeadline())) {
            throw new BadRequestException(
                    "Add your full name and a headline to your profile before publishing.");
        }
        // Phase 5 publish-time template gate (defence in depth); Phase 11:
        // each portfolio carries its own template/theme. Default portfolio
        // still follows the Phase 5 preference selection.
        String templateKey = portfolio.isDefault()
                ? templateService.resolveKeyForPublish(ownerId)
                : templateService.resolveKeyForPortfolioPublish(ownerId, portfolio.getTemplateKey());
        portfolio.setTemplateKey(templateKey);
        Map<String, String> theme = portfolioTheme(portfolio, ownerId);
        portfolio.setThemeAccent(theme.get("accent"));
        portfolio.setThemeMode(theme.get("mode"));
        Instant now = Instant.now();
        PublicPortfolioDto payload = snapshotBuilder.build(
                user, profile, templateKey, theme, now,
                effectiveSlug(portfolio), effectiveName(portfolio),
                portfolio.getId(), portfolio.isDefault());

        PortfolioPublication publication = new PortfolioPublication();
        publication.setOwnerId(ownerId);
        // Portfolio must exist before the snapshot references it.
        Portfolio savedPortfolio = portfolioRepository.save(portfolio);
        publication.setPortfolioId(savedPortfolio.getId());
        publication.setPayload(serialize(payload));
        publication.setPublishedAt(now);
        publicationRepository.save(publication);

        savedPortfolio.setStatus(PortfolioStatus.PUBLISHED);
        savedPortfolio.setPublishedAt(now);
        savedPortfolio.bumpContentVersion();
        portfolioRepository.save(savedPortfolio);
        invalidate(user.getUsername(), effectiveSlug(savedPortfolio));
        if (ownerNotificationService != null) {
            ownerNotificationService.notifyOwner(ownerId, "Portfolio published",
                    "Your portfolio is live at " + publicUrl(user, savedPortfolio) + ".",
                    "SUCCESS", "MEDIUM", "PUBLISH", publicUrl(user, savedPortfolio));
            ownerNotificationService.audit(ownerId, user.getUsername(), "PUBLISH",
                    "Portfolio", savedPortfolio.getId().toString());
        }
        return toStatusDto(user, savedPortfolio);
    }

    public PortfolioStatusDto unpublish(UUID ownerId) {
        return unpublishPortfolio(ownerId, null);
    }

    public PortfolioStatusDto unpublishPortfolio(UUID ownerId, UUID portfolioId) {
        User user = requireUser(ownerId);
        Portfolio portfolio = portfolioId == null
                ? defaultPortfolio(ownerId)
                : requireOwnedPortfolio(ownerId, portfolioId);
        if (portfolio != null && portfolio.getStatus() == PortfolioStatus.PUBLISHED) {
            portfolio.setStatus(PortfolioStatus.DRAFT);
            portfolioRepository.save(portfolio);
        } else if (portfolio != null && portfolio.isLocked()
                && portfolio.getStatusBeforeLock() == PortfolioStatus.PUBLISHED) {
            // Unpublishing a locked portfolio is allowed; it stays
            // locked and restores as DRAFT on re-upgrade.
            portfolio.setStatusBeforeLock(PortfolioStatus.DRAFT);
            portfolioRepository.save(portfolio);
        }
        invalidate(user.getUsername(), portfolio != null ? effectiveSlug(portfolio) : null);
        return toStatusDto(user, portfolio);
    }

    /** Owner-only draft preview: same shape as public, publishedAt null. */
    @Transactional(readOnly = true)
    public PublicPortfolioDto preview(UUID ownerId) {
        return preview(ownerId, null);
    }

    /**
     * Owner-only draft preview, optionally rendered with another template
     * (Phase 5). Any PUBLISHED template may be previewed with the owner's
     * own draft data, including premium templates the owner is not
     * entitled to; unknown/draft/archived keys are 404. Preview never
     * changes the selection or the published snapshot. Theme options are
     * the owner's current preferences (or defaults).
     */
    @Transactional(readOnly = true)
    public PublicPortfolioDto preview(UUID ownerId, String requestedTemplateKey) {
        return previewPortfolio(ownerId, null, requestedTemplateKey);
    }

    /** Owner-only preview of one portfolio's draft content (locked = read allowed). */
    @Transactional(readOnly = true)
    public PublicPortfolioDto previewPortfolio(UUID ownerId, UUID portfolioId,
                                               String requestedTemplateKey) {
        User user = requireUser(ownerId);
        Portfolio portfolio = portfolioId == null
                ? defaultPortfolio(ownerId)
                : requireOwnedPortfolio(ownerId, portfolioId);
        Profile profile = portfolio != null ? scopedProfile(ownerId, portfolio)
                : profileRepository.findByOwnerId(ownerId).orElse(null);
        if (profile == null) {
            throw new BadRequestException(
                    "Add your full name and a headline to your profile before previewing.");
        }
        String templateKey = requestedTemplateKey != null && !requestedTemplateKey.isBlank()
                ? templateService.requirePublished(requestedTemplateKey).getKey()
                : portfolio != null && !portfolio.isDefault() && portfolio.getTemplateKey() != null
                        ? portfolio.getTemplateKey()
                        : templateService.currentSelectionKey(ownerId);
        return snapshotBuilder.build(user, profile, templateKey,
                portfolio != null ? portfolioTheme(portfolio, ownerId)
                        : templateService.themeOptionsFor(ownerId), null,
                portfolio != null ? effectiveSlug(portfolio) : DEFAULT_SLUG,
                portfolio != null ? effectiveName(portfolio) : "Main portfolio",
                portfolio != null ? portfolio.getId() : null,
                portfolio == null || portfolio.isDefault());
    }

    /** Profile belonging to this portfolio (legacy null = default). */
    private Profile scopedProfile(UUID ownerId, Portfolio portfolio) {
        var scope = new PortfolioContext.Scope(ownerId, portfolio.getId(), portfolio.isDefault(), false);
        List<Profile> all = profileRepository.findByOwnerIdOrderByCreatedAtAsc(ownerId);
        if (all != null && !all.isEmpty()) {
            return all.stream()
                    .filter(p -> PortfolioContext.matches(scope, p.getPortfolioId()))
                    .findFirst().orElse(null);
        }
        // Legacy/unit-test path: only the single-profile query is stubbed.
        return profileRepository.findByOwnerId(ownerId)
                .filter(p -> PortfolioContext.matches(scope, p.getPortfolioId()))
                .orElse(null);
    }

    // ---------------------------------------------------------------
    // Public: snapshot read, sitemap, contact
    // ---------------------------------------------------------------

    // Not readOnly: a page-view analytics row is written on each view.
    public PublicPortfolioDto getPublic(String username, String clientIp, String referrer) {
        return getPublic(username, null, clientIp, referrer);
    }

    /** slug null/blank/"main" = default portfolio at /u/{username}. */
    public PublicPortfolioDto getPublic(String username, String slug,
                                        String clientIp, String referrer) {
        String key = cacheKey(username, slug);
        CacheEntry cached = publicCache.get(key);
        if (cached != null && cached.expiresAt().isAfter(Instant.now())
                && isStillPublished(cached.portfolioId())
                && !isProfilePrivate(cached.ownerId())) {
            recordView(cached.ownerId(), cached.payload().username(),
                    cached.payload().portfolioSlug(), clientIp, referrer);
            return cached.payload();
        }
        User user = requirePublishedUser(normalize(username));
        Portfolio portfolio = requirePublishedPortfolio(user, slug);
        PortfolioPublication publication = publicationRepository
                .findFirstByPortfolioIdOrderByPublishedAtDesc(portfolio.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Portfolio not found"));
        // Pre-Phase-5 snapshots have no themeOptions; normalize to an
        // empty map on read (also enforced by the DTO compact constructor).
        PublicPortfolioDto payload = normalizeThemeOptions(deserialize(publication.getPayload()));
        publicCache.put(key, new CacheEntry(user.getId(), portfolio.getId(), payload, Instant.now().plus(CACHE_TTL)));
        recordView(user.getId(), user.getUsername(), effectiveSlug(portfolio), clientIp, referrer);
        return payload;
    }

    /** Published snapshot + owner for the Phase 13 public AI chat. */
    public record PublishedSnapshot(UUID ownerId, String username, PublicPortfolioDto payload) {}

    /**
     * Latest published snapshot for a username, without recording a page
     * view. Unknown/unpublished/suspended users are a plain 404, exactly
     * like the public portfolio read.
     */
    @Transactional(readOnly = true)
    public PublishedSnapshot publishedSnapshot(String username) {
        User user = requirePublishedUser(normalize(username));
        Portfolio portfolio = requirePublishedPortfolio(user, null);
        PortfolioPublication publication = publicationRepository
                .findFirstByPortfolioIdOrderByPublishedAtDesc(portfolio.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Portfolio not found"));
        return new PublishedSnapshot(user.getId(), user.getUsername(),
                normalizeThemeOptions(deserialize(publication.getPayload())));
    }

    @Transactional(readOnly = true)
    public List<SitemapUsernameDto> sitemapUsernames() {
        List<Portfolio> published =
                portfolioRepository.findByStatusOrderByPublishedAtDesc(PortfolioStatus.PUBLISHED);
        if (published.isEmpty()) return List.of();
        Map<UUID, User> users = userRepository
                .findAllById(published.stream().map(Portfolio::getOwnerId).toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        // VEYRA Phase 2: PRIVATE profiles leave the sitemap too.
        java.util.Set<UUID> privateOwners = profileRepository
                .findByOwnerIdIn(published.stream().map(Portfolio::getOwnerId).toList())
                .stream()
                .filter(profile -> profile.getProfileVisibility() == ProfileVisibility.PRIVATE)
                .map(Profile::getOwnerId)
                .collect(Collectors.toSet());
        return published.stream()
                .filter(p -> !p.isDeleted())
                .filter(p -> {
                    User user = users.get(p.getOwnerId());
                    return user != null && user.isActive()
                            && !privateOwners.contains(p.getOwnerId());
                })
                .map(p -> new SitemapUsernameDto(
                        users.get(p.getOwnerId()).getUsername(),
                        p.isDefault() ? null : effectiveSlug(p),
                        p.getUpdatedAt() != null ? p.getUpdatedAt() : p.getPublishedAt()))
                .toList();
    }

    /**
     * Contact intake for a published portfolio. Published check first
     * (unpublished/unknown/suspended = 404), then the shared validator,
     * per-IP rate limiter and moderation used by the legacy contact form.
     */
    public PublicContactResponse submitContact(String username, PublicContactRequest request,
                                               String clientIp, String userAgent, String referrer) {
        return submitContact(username, null, request, clientIp, userAgent, referrer);
    }

    public PublicContactResponse submitContact(String username, String slug,
                                               PublicContactRequest request,
                                               String clientIp, String userAgent, String referrer) {
        User owner = requirePublishedUser(normalize(username));
        requirePublishedPortfolio(owner, slug);

        ContactInquiryRequest legacy = new ContactInquiryRequest();
        legacy.setName(request != null ? request.getName() : null);
        legacy.setEmail(request != null ? request.getEmail() : null);
        legacy.setCompany(request != null ? request.getCompany() : null);
        legacy.setSubject(request != null ? request.getSubject() : null);
        legacy.setMessage(request != null ? request.getMessage() : null);
        ContactValidator.ValidatedContactInput validated = contactValidator.validateAndNormalize(legacy);
        // Phase 23: 5/hour per (IP, username); the legacy per-IP
        // limiter still guards the platform contact form only.
        publicContactRateLimiter.checkAndIncrement(clientIp, owner.getUsername());

        long identicalPrior = contactInquiryRepository
                .countByOwnerIdAndMessageHashAndDeletedAtIsNull(owner.getId(), validated.messageSha256());
        boolean repeat = identicalPrior > 0;
        int repeatCount = (int) identicalPrior + 1;
        ContactModerationService.ModerationResult mod = moderationService.moderateSubmission(
                validated.normalizedName(), validated.sanitizedSubject(), validated.originalMessage(),
                validated.disposableEmailDomain(), repeat, repeatCount);

        ContactInquiry inquiry = new ContactInquiry();
        inquiry.setOwnerId(owner.getId());
        inquiry.setName(validated.normalizedName());
        inquiry.setEmail(validated.normalizedEmail());
        inquiry.setCompany(validated.sanitizedCompany());
        inquiry.setSubject(validated.sanitizedSubject());
        inquiry.setMessage(validated.originalMessage());
        inquiry.setStatus(mod.isSpam() && mod.confidence() >= 0.85
                ? InquiryStatus.REJECTED : InquiryStatus.NEW);
        // Privacy (Phase 23): only the sender-provided fields
        // (name/email/company/subject/message) are stored. Client IP,
        // user-agent and referrer are used transiently for rate
        // limiting and never persisted on public inquiries.
        inquiry.setMessageHash(validated.messageSha256());
        inquiry.setDisposableEmail(validated.disposableEmailDomain());
        inquiry.setRepeatSubmission(repeat);
        inquiry.setRepeatCount(repeatCount);
        inquiry.setIntent(mod.intent());
        inquiry.setSpam(mod.isSpam());
        inquiry.setAbusive(mod.isAbusive());
        inquiry.setThreatening(mod.isThreatening());
        inquiry.setModerationConfidence(mod.confidence());
        inquiry.setModerationReason(mod.reason());
        inquiry.setRecommendedAction(mod.recommendedAction());
        inquiry.setModerationStatus(mod.moderationStatus());
        ContactInquiry saved = contactInquiryRepository.save(inquiry);
        if (ownerNotificationService != null && saved.getStatus() != InquiryStatus.REJECTED) {
            ownerNotificationService.notifyOwner(owner.getId(), "New contact inquiry",
                    "From " + saved.getName()
                            + (isBlank(saved.getSubject()) ? "" : ": " + saved.getSubject()),
                    "INFO", "HIGH", "CONTACT", "/dashboard/inbox");
        }
        return new PublicContactResponse(saved.getId(), saved.getStatus().name(), saved.getCreatedAt());
    }


    // ---------------------------------------------------------------
    // Phase 11: multiple portfolios (premium)
    // ---------------------------------------------------------------

    public PortfolioListDto listPortfolios(UUID ownerId) {
        User user = requireUser(ownerId);
        reconcilePortfolios(ownerId);
        List<Portfolio> all = scopeService().livePortfolios(ownerId);
        boolean premium = scopeService().isPremium(ownerId);
        int limit = scopeService().limitFor(ownerId);
        // A user who never published still has one (implicit) portfolio slot.
        List<PortfolioDto> dtos = all.stream().map(p -> toDto(user, p)).toList();
        return new PortfolioListDto(dtos, premium, limit, Math.max(dtos.size(), 1));
    }

    public PortfolioDto getPortfolio(UUID ownerId, UUID portfolioId) {
        User user = requireUser(ownerId);
        reconcilePortfolios(ownerId);
        return toDto(user, requireOwnedPortfolio(ownerId, portfolioId));
    }

    public PortfolioDto createPortfolio(UUID ownerId, CreatePortfolioRequest request) {
        // Pessimistic user-row lock serializes create/duplicate so the
        // count-then-insert limit check is race-safe (Phase 4). Falls
        // back to a plain read when the lock query is unavailable
        // (legacy unit-test mocks).
        User user = userRepository.findByIdForUpdate(ownerId)
                .orElseGet(() -> requireUser(ownerId));
        reconcilePortfolios(ownerId);
        ensureDefaultPortfolio(user);
        long count = scopeService().livePortfolios(ownerId).size();
        boolean premium = scopeService().isPremium(ownerId);
        int limit = scopeService().limitFor(ownerId);
        if (count >= limit) {
            if (!premium) {
                throw new PortfolioLimitException(PortfolioLimitException.PREMIUM_CODE,
                        "Multiple portfolios are a premium feature. "
                                + "Upgrade to Pro to create up to "
                                + PREMIUM_PORTFOLIO_LIMIT + " portfolios.");
            }
            throw new PortfolioLimitException(PortfolioLimitException.LIMIT_CODE,
                    "You have reached the limit of " + limit + " portfolios.");
        }
        String name = request != null && !isBlank(request.name())
                ? request.name().trim() : "Portfolio " + (count + 1);
        String slug = normalizeSlug(request != null ? request.slug() : null, name);
        assertSlugAvailable(ownerId, slug, null);
        Portfolio portfolio = new Portfolio();
        portfolio.setOwnerId(ownerId);
        portfolio.setName(name);
        portfolio.setSlug(slug);
        portfolio.setDefault(false);
        portfolio.setStatus(PortfolioStatus.DRAFT);
        if (request != null && !isBlank(request.templateKey())) {
            portfolio.setTemplateKey(
                    templateService.requireEntitledTemplate(ownerId, request.templateKey()).getKey());
        }
        Map<String, String> theme = templateService.validateTheme(
                request != null ? request.themeOptions() : null, null, null);
        portfolio.setThemeAccent(theme.get("accent"));
        portfolio.setThemeMode(theme.get("mode"));
        Portfolio saved = portfolioRepository.save(portfolio);
        seedProfileFromDefault(ownerId, saved);
        return toDto(user, saved);
    }

    /**
     * New portfolios start blank except identity: copy the default
     * portfolio's profile so the owner can publish/edit immediately
     * (duplicate deep-copies all content instead). No-op when there is
     * no default profile yet or this portfolio already has one.
     */
    private void seedProfileFromDefault(UUID ownerId, Portfolio target) {
        if (scopedProfile(ownerId, target) != null) return;
        Portfolio def = defaultPortfolio(ownerId);
        Profile source = def != null && !def.getId().equals(target.getId())
                ? scopedProfile(ownerId, def)
                : profileRepository.findByOwnerId(ownerId).orElse(null);
        if (source == null) return;
        Profile copy = PortfolioContentCopier.clonePlain(source);
        copy.setOwnerId(ownerId);
        copy.setPortfolioId(target.getId());
        copy.setSocialLinks(new java.util.ArrayList<>());
        profileRepository.save(copy);
    }

    public PortfolioDto duplicatePortfolio(UUID ownerId, UUID portfolioId) {
        Portfolio source = requireOwnedPortfolio(ownerId, portfolioId);
        if (source.isLocked()) {
            throw new PortfolioLimitException(PortfolioLimitException.PREMIUM_CODE,
                    "This portfolio is locked because your plan covers fewer portfolios. "
                            + "Upgrade to duplicate it.");
        }
        PortfolioDto created = createPortfolio(ownerId, new CreatePortfolioRequest(
                effectiveName(source) + " copy", null, null,
                Map.of("accent", source.getThemeAccent() != null ? source.getThemeAccent() : "ink",
                        "mode", source.getThemeMode() != null ? source.getThemeMode() : "auto")));
        // Copy template directly (already gated when source was selected;
        // publish re-gates). Avoids failing duplicate if registry row moved.
        Portfolio copy = requireOwnedPortfolio(ownerId, created.id());
        copy.setTemplateKey(source.getTemplateKey());
        copy.bumpContentVersion();
        Portfolio saved = portfolioRepository.save(copy);
        if (contentCopier != null) {
            // Deep-copy main content into the new portfolio (same tx).
            contentCopier.copy(ownerId, source, saved);
        }
        return toDto(requireUser(ownerId), saved);
    }

    public PortfolioDto updatePortfolio(UUID ownerId, UUID portfolioId,
                                        UpdatePortfolioRequest request) {
        User user = requireUser(ownerId);
        reconcilePortfolios(ownerId);
        Portfolio portfolio = requireOwnedPortfolio(ownerId, portfolioId);
        if (portfolio.isLocked()) {
            throw new PortfolioLimitException(PortfolioLimitException.PREMIUM_CODE,
                    "This portfolio is locked because your plan covers fewer portfolios. "
                            + "Its content is preserved; upgrade to edit it again.");
        }
        if (request == null) {
            throw new BadRequestException("Provide name, slug, templateKey, themeOptions or makeDefault.");
        }
        if (!isBlank(request.name())) {
            portfolio.setName(request.name().trim());
        }
        if (!isBlank(request.slug())) {
            if (portfolio.isDefault()) {
                throw new BadRequestException(
                        "The default portfolio slug is fixed; it serves /u/" + user.getUsername() + ".");
            }
            String slug = normalizeSlug(request.slug(), portfolio.getName());
            assertSlugAvailable(ownerId, slug, portfolio.getId());
            invalidate(user.getUsername(), effectiveSlug(portfolio));
            portfolio.setSlug(slug);
        }
        if (!isBlank(request.templateKey())) {
            portfolio.setTemplateKey(templateService
                    .requireEntitledTemplate(ownerId, request.templateKey()).getKey());
            if (portfolio.isDefault()) {
                // Keep Phase 5 preference in sync for the default portfolio.
                templateService.selectTemplate(ownerId,
                        new com.raviranjan.os.dto.template.TemplateDtos.SelectTemplateRequest(
                                portfolio.getTemplateKey(), request.themeOptions()));
            }
        }
        if (request.themeOptions() != null && !request.themeOptions().isEmpty()) {
            Map<String, String> theme = templateService.validateTheme(
                    request.themeOptions(), portfolio.getThemeAccent(), portfolio.getThemeMode());
            portfolio.setThemeAccent(theme.get("accent"));
            portfolio.setThemeMode(theme.get("mode"));
        }
        Portfolio saved = portfolioRepository.save(portfolio);
        if (Boolean.TRUE.equals(request.makeDefault()) && !saved.isDefault()) {
            Portfolio previous = defaultPortfolio(ownerId);
            if (previous != null && !previous.getId().equals(saved.getId())) {
                previous.setDefault(false);
                if (DEFAULT_SLUG.equals(effectiveSlug(previous))) {
                    previous.setSlug(uniqueSlug(ownerId, "previous-main"));
                }
                portfolioRepository.save(previous);
                invalidate(user.getUsername(), effectiveSlug(previous));
            }
            saved.setDefault(true);
            saved = portfolioRepository.save(saved);
            invalidate(user.getUsername(), effectiveSlug(saved));
        }
        return toDto(user, saved);
    }

    private String uniqueSlug(UUID ownerId, String base) {
        String candidate = base;
        int n = 2;
        while (portfolioRepository.existsByOwnerIdAndSlugIgnoreCase(ownerId, candidate)) {
            candidate = base + "-" + n++;
        }
        return candidate;
    }

    public void deletePortfolio(UUID ownerId, UUID portfolioId) {
        User user = requireUser(ownerId);
        Portfolio portfolio = requireOwnedPortfolio(ownerId, portfolioId);
        if (portfolio.isDefault()) {
            throw new BadRequestException(
                    "The default portfolio cannot be deleted. Make another portfolio default first.");
        }
        invalidate(user.getUsername(), effectiveSlug(portfolio));
        // Soft delete: content rows are preserved but unreachable;
        // the plan slot is freed and locks reconcile immediately.
        portfolio.setDeletedAt(Instant.now());
        portfolio.bumpContentVersion();
        portfolioRepository.save(portfolio);
        reconcilePortfolios(ownerId);
    }

    // ---------------------------------------------------------------
    // Owner inbox
    // ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public PageResponse<InboxItemDto> listInbox(UUID ownerId, InquiryStatus status, int page, int size) {
        return listInbox(ownerId, status, null, page, size);
    }

    @Transactional(readOnly = true)
    public PageResponse<InboxItemDto> listInbox(UUID ownerId, InquiryStatus status, String source,
                                                int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        var pageable = PageRequest.of(safePage, safeSize, Sort.by("createdAt").descending());
        String normalizedSource = normalizeInboxSource(source);
        Page<ContactInquiry> result;
        if (status == null && normalizedSource == null) {
            result = contactInquiryRepository.findByOwnerIdAndDeletedAtIsNull(ownerId, pageable);
        } else if (normalizedSource == null) {
            result = contactInquiryRepository.findByOwnerIdAndStatusAndDeletedAtIsNull(ownerId, status, pageable);
        } else if (status == null) {
            result = contactInquiryRepository.findByOwnerIdAndSourceAndDeletedAtIsNull(
                    ownerId, normalizedSource, pageable);
        } else {
            result = contactInquiryRepository.findByOwnerIdAndStatusAndSourceAndDeletedAtIsNull(
                    ownerId, status, normalizedSource, pageable);
        }
        return PageResponse.from(result.map(this::toInboxItem));
    }

    /** Only PORTFOLIO / BUSINESS are real sources; anything else is a client error. */
    static String normalizeInboxSource(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if (!value.equals("PORTFOLIO") && !value.equals("BUSINESS")) {
            throw new BadRequestException("Unknown source '" + raw + "'. Use PORTFOLIO or BUSINESS.");
        }
        return value;
    }

    public InboxItemDto updateInboxItem(UUID ownerId, UUID inquiryId, InboxStatusUpdateRequest request) {
        ContactInquiry inquiry = contactInquiryRepository
                .findByIdAndOwnerIdAndDeletedAtIsNull(inquiryId, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Inbox message not found"));
        if (request == null || (isBlank(request.getStatus()) && request.getNotes() == null)) {
            throw new BadRequestException("Provide a status (NEW, CONTACTED, INTERVIEW, "
                    + "NEGOTIATION, COMPLETED, REJECTED; READ/REPLIED and ARCHIVED are accepted aliases) "
                    + "and/or notes.");
        }
        if (!isBlank(request.getStatus())) {
            inquiry.setStatus(parseInquiryStatus(request.getStatus()));
        }
        if (request.getNotes() != null) {
            inquiry.setNotes(request.getNotes());
        }
        return toInboxItem(contactInquiryRepository.save(inquiry));
    }

    /** Soft-delete own inbox message (cross-user id = 404, same as update). */
    public void deleteInboxItem(UUID ownerId, UUID inquiryId) {
        ContactInquiry inquiry = contactInquiryRepository
                .findByIdAndOwnerIdAndDeletedAtIsNull(inquiryId, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Inbox message not found"));
        inquiry.setDeletedAt(java.time.Instant.now());
        contactInquiryRepository.save(inquiry);
    }

    static InquiryStatus parseInquiryStatus(String raw) {
        String value = raw.trim().toUpperCase(Locale.ROOT);
        return switch (value) {
            case "READ", "REPLIED" -> InquiryStatus.CONTACTED;
            case "ARCHIVED" -> InquiryStatus.COMPLETED;
            default -> {
                try {
                    yield InquiryStatus.valueOf(value);
                } catch (IllegalArgumentException e) {
                    throw new BadRequestException("Unknown status '" + raw + "'. Use NEW, CONTACTED, "
                            + "INTERVIEW, NEGOTIATION, COMPLETED or REJECTED "
                            + "(READ/REPLIED and ARCHIVED are accepted aliases).");
                }
            }
        };
    }

    // ---------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------

    /** Cache guard: LOCKED/deleted/unpublished portfolios leave public immediately. */
    private boolean isStillPublished(UUID portfolioId) {
        if (portfolioId == null) return true;
        return portfolioRepository.findById(portfolioId)
                .map(p -> !p.isDeleted() && p.getStatus() == PortfolioStatus.PUBLISHED)
                // Row always exists for a cached snapshot (soft delete
                // keeps it); empty only in legacy unit-test mocks.
                .orElse(true);
    }

    /** VEYRA Phase 2 profile privacy; no profile row = PUBLIC default. */
    private boolean isProfilePrivate(UUID ownerId) {
        return profileRepository.findByOwnerId(ownerId)
                .map(profile -> profile.getProfileVisibility() == ProfileVisibility.PRIVATE)
                .orElse(false);
    }

    private User requireUser(UUID ownerId) {
        return userRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    /** Unknown, suspended and deleted users are all a plain 404 in public. */
    private User requirePublishedUser(String normalizedUsername) {
        User user = userRepository.findByUsernameIgnoreCase(normalizedUsername)
                .orElseThrow(() -> new ResourceNotFoundException("Portfolio not found"));
        if (!user.isActive()) {
            throw new ResourceNotFoundException("Portfolio not found");
        }
        // VEYRA Phase 2: PRIVATE profile = plain 404 on every public
        // read (snapshot, activity, Ask AI, contact), like unpublished.
        if (isProfilePrivate(user.getId())) {
            throw new ResourceNotFoundException("Portfolio not found");
        }
        return user;
    }

    private Portfolio requirePublishedPortfolio(User user) {
        return requirePublishedPortfolio(user, null);
    }

    private Portfolio requirePublishedPortfolio(User user, String slug) {
        Portfolio portfolio;
        if (slug == null || slug.isBlank() || DEFAULT_SLUG.equalsIgnoreCase(slug.trim())) {
            portfolio = defaultPortfolio(user.getId());
        } else {
            portfolio = portfolioRepository
                    .findByOwnerIdAndSlugIgnoreCase(user.getId(), slug.trim())
                    .orElse(null);
        }
        if (portfolio == null || portfolio.isDeleted()
                || portfolio.getStatus() != PortfolioStatus.PUBLISHED) {
            // LOCKED (downgrade) and deleted portfolios are hidden publicly.
            throw new ResourceNotFoundException("Portfolio not found");
        }
        return portfolio;
    }

    private Portfolio defaultPortfolio(UUID ownerId) {
        return scopeService().defaultPortfolio(ownerId);
    }

    /** Create/backfill the default portfolio row (pre-V17 rows normalized). */
    private Portfolio ensureDefaultPortfolio(User user) {
        Portfolio portfolio = defaultPortfolio(user.getId());
        if (portfolio == null) {
            portfolio = new Portfolio();
            portfolio.setOwnerId(user.getId());
        }
        boolean dirty = false;
        if (!portfolio.isDefault()) { portfolio.setDefault(true); dirty = true; }
        if (isBlank(portfolio.getSlug())) { portfolio.setSlug(DEFAULT_SLUG); dirty = true; }
        if (isBlank(portfolio.getName())) { portfolio.setName("Main portfolio"); dirty = true; }
        return dirty || portfolio.getId() == null
                ? portfolioRepository.save(portfolio) : portfolio;
    }

    private Portfolio requireOwnedPortfolio(UUID ownerId, UUID portfolioId) {
        if (portfolioId == null) {
            throw new ResourceNotFoundException("Portfolio not found");
        }
        Portfolio portfolio = portfolioRepository.findByIdAndOwnerId(portfolioId, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Portfolio not found"));
        if (portfolio.isDeleted()) {
            throw new ResourceNotFoundException("Portfolio not found");
        }
        return portfolio;
    }

    static String effectiveSlug(Portfolio p) {
        return p == null || isBlank(p.getSlug()) ? DEFAULT_SLUG : p.getSlug();
    }

    static String effectiveName(Portfolio p) {
        return p == null || isBlank(p.getName()) ? "Main portfolio" : p.getName();
    }

    private Map<String, String> portfolioTheme(Portfolio portfolio, UUID ownerId) {
        if (portfolio.isDefault()
                && isBlank(portfolio.getThemeAccent()) && isBlank(portfolio.getThemeMode())) {
            return templateService.themeOptionsFor(ownerId);
        }
        return templateService.validateTheme(null,
                portfolio.getThemeAccent(), portfolio.getThemeMode());
    }

    private String publicUrl(User user, Portfolio portfolio) {
        if (portfolio == null || portfolio.isDefault()
                || DEFAULT_SLUG.equals(effectiveSlug(portfolio))) {
            return "/u/" + user.getUsername();
        }
        return "/u/" + user.getUsername() + "/" + effectiveSlug(portfolio);
    }

    private PortfolioDto toDto(User user, Portfolio p) {
        return new PortfolioDto(p.getId(), effectiveName(p), effectiveSlug(p), p.isDefault(),
                p.getStatus() != null ? p.getStatus().name() : PortfolioStatus.DRAFT.name(),
                p.getTemplateKey() != null ? p.getTemplateKey() : Portfolio.DEFAULT_TEMPLATE_KEY,
                templateService.validateTheme(null, p.getThemeAccent(), p.getThemeMode()),
                p.getPublishedAt(), publicUrl(user, p), p.getCreatedAt(), p.getUpdatedAt());
    }

    private int portfolioLimit(UUID ownerId) {
        return scopeService().limitFor(ownerId);
    }

    private String normalizeSlug(String raw, String name) {
        String slug = raw != null && !raw.isBlank() ? raw.trim().toLowerCase(Locale.ROOT)
                : slugify(name);
        if (slug == null || slug.length() > 60 || !SLUG_PATTERN.matcher(slug).matches()) {
            throw new BadRequestException(
                    "slug must match ^[a-z0-9]+(-[a-z0-9]+)*$ and be at most 60 characters.");
        }
        return slug;
    }

    private static String slugify(String name) {
        if (name == null) return null;
        String s = name.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return s.isBlank() ? null : s;
    }

    private void assertSlugAvailable(UUID ownerId, String slug, UUID excludeId) {
        if (RESERVED_SLUGS.contains(slug)) {
            throw new BadRequestException("Slug '" + slug + "' is reserved.");
        }
        portfolioRepository.findByOwnerIdAndSlugIgnoreCase(ownerId, slug)
                .filter(existing -> !existing.isDeleted())
                .filter(existing -> excludeId == null || !existing.getId().equals(excludeId))
                .ifPresent(existing -> {
                    throw new BadRequestException(
                            "You already have a portfolio with slug '" + slug + "'.");
                });
    }

    private PortfolioStatusDto toStatusDto(User user, Portfolio portfolio) {
        return new PortfolioStatusDto(
                user.getUsername(),
                portfolio != null && portfolio.getStatus() != null
                        ? portfolio.getStatus().name() : PortfolioStatus.DRAFT.name(),
                portfolio != null && portfolio.getTemplateKey() != null
                        ? portfolio.getTemplateKey() : Portfolio.DEFAULT_TEMPLATE_KEY,
                portfolio != null ? portfolio.getPublishedAt() : null,
                publicUrl(user, portfolio));
    }

    private InboxItemDto toInboxItem(ContactInquiry inquiry) {
        return new InboxItemDto(
                inquiry.getId(), inquiry.getName(), inquiry.getEmail(), inquiry.getCompany(),
                inquiry.getSource(), inquiry.getSubject(), inquiry.getMessage(),
                inquiry.getStatus() != null ? inquiry.getStatus().name() : null,
                inquiry.getNotes(), inquiry.isSpam(), inquiry.getModerationStatus(),
                inquiry.getCreatedAt(), inquiry.getUpdatedAt());
    }

    private void recordView(UUID ownerId, String username, String slug,
                            String clientIp, String referrer) {
        // ip_hash is a plain SHA-256 of the IP (no salt): enough to count
        // uniques/dedupe, never store the raw address on analytics rows.
        String ipHash = sha256Hex(clientIp != null && !clientIp.isBlank() ? clientIp.trim() : "unknown");
        String pageSlug = "/u/" + username
                + (slug == null || DEFAULT_SLUG.equals(slug) ? "" : "/" + slug);
        String dedupeKey = ipHash + "|" + pageSlug;
        Instant now = Instant.now();
        Instant last = recentViews.get(dedupeKey);
        if (last != null && last.plus(VIEW_DEDUPE_WINDOW).isAfter(now)) {
            return;
        }
        recentViews.put(dedupeKey, now);
        if (recentViews.size() > 10_000) {
            recentViews.entrySet().removeIf(e -> e.getValue().plus(VIEW_DEDUPE_WINDOW).isBefore(now));
        }
        AnalyticsEvent event = new AnalyticsEvent();
        event.setOwnerId(ownerId);
        event.setEventType("PAGE_VIEW");
        event.setPageSlug(pageSlug);
        event.setIpHash(ipHash);
        event.setReferrer(truncate(referrer, 500));
        event.setCreatedAt(now);
        analyticsEventRepository.save(event);
    }

    private void invalidate(String username) {
        invalidate(username, null);
    }

    private void invalidate(String username, String slug) {
        publicCache.remove(cacheKey(username, slug));
        publicCache.remove(cacheKey(username, null));
    }

    private static String cacheKey(String username, String slug) {
        String s = slug == null || slug.isBlank() ? DEFAULT_SLUG
                : slug.trim().toLowerCase(Locale.ROOT);
        return normalize(username) + "/" + s;
    }

    private String serialize(PublicPortfolioDto payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize portfolio snapshot", e);
        }
    }

    private static PublicPortfolioDto normalizeThemeOptions(PublicPortfolioDto payload) {
        if (payload.themeOptions() != null) {
            return payload;
        }
        return new PublicPortfolioDto(
                payload.username(), payload.templateKey(), Map.of(), payload.publishedAt(),
                payload.profile(), payload.projects(), payload.experiences(), payload.education(),
                payload.skills(), payload.achievements(), payload.certifications(),
                payload.socialLinks(), payload.articles(), payload.labExperiments(),
                payload.research(), payload.dsaProblems(), payload.stories(),
                payload.integrations(), payload.portfolioSlug(), payload.portfolioName(),
                payload.homepageSections(), payload.resume(), payload.resumePreferences());
    }

    private PublicPortfolioDto deserialize(String payload) {
        try {
            return objectMapper.readValue(payload, PublicPortfolioDto.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored portfolio snapshot is unreadable", e);
        }
    }

    private static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() > max ? value.substring(0, max) : value;
    }

    private static String sha256Hex(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
