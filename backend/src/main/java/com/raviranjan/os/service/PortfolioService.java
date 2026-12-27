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
import com.raviranjan.os.dto.crm.ContactInquiryRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.InboxItemDto;
import com.raviranjan.os.dto.showcase.PortfolioDtos.InboxStatusUpdateRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PortfolioStatusDto;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PublicContactRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PublicContactResponse;
import com.raviranjan.os.dto.showcase.PortfolioDtos.SitemapUsernameDto;
import com.raviranjan.os.dto.showcase.PublicPortfolioDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.AnalyticsEventRepository;
import com.raviranjan.os.repository.ContactInquiryRepository;
import com.raviranjan.os.repository.PortfolioPublicationRepository;
import com.raviranjan.os.repository.PortfolioRepository;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.service.security.ContactModerationService;
import com.raviranjan.os.service.security.ContactRateLimiter;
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
    private static final Duration VIEW_DEDUPE_WINDOW = Duration.ofMinutes(1);

    private record CacheEntry(UUID ownerId, PublicPortfolioDto payload, Instant expiresAt) {}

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

    private final Map<String, CacheEntry> publicCache = new ConcurrentHashMap<>();
    /** ipHash|username -> last recorded view, for per-minute dedupe. */
    private final Map<String, Instant> recentViews = new ConcurrentHashMap<>();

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
    }

    // ---------------------------------------------------------------
    // Owner: status / publish / unpublish / preview
    // ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public PortfolioStatusDto getStatus(UUID ownerId) {
        User user = requireUser(ownerId);
        Portfolio portfolio = portfolioRepository.findByOwnerId(ownerId).orElse(null);
        return toStatusDto(user, portfolio);
    }

    public PortfolioStatusDto publish(UUID ownerId) {
        User user = requireUser(ownerId);
        if (!user.isActive()) {
            throw new BadRequestException("Your account is not active, so the portfolio cannot be published.");
        }
        Profile profile = profileRepository.findByOwnerId(ownerId).orElse(null);
        if (profile == null || isBlank(profile.getFullName()) || isBlank(profile.getHeadline())) {
            throw new BadRequestException(
                    "Add your full name and a headline to your profile before publishing.");
        }
        Portfolio portfolio = portfolioRepository.findByOwnerId(ownerId).orElseGet(() -> {
            Portfolio created = new Portfolio();
            created.setOwnerId(ownerId);
            return created;
        });
        // Phase 5 publish-time template gate (defence in depth): premium
        // without entitlement = 403 TEMPLATE_ENTITLEMENT_REQUIRED; a
        // missing/draft/archived selected template falls back to
        // showcase-default instead of breaking publish (preference kept).
        String templateKey = templateService.resolveKeyForPublish(ownerId);
        portfolio.setTemplateKey(templateKey);
        Instant now = Instant.now();
        PublicPortfolioDto payload = snapshotBuilder.build(
                user, profile, templateKey, templateService.themeOptionsFor(ownerId), now);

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
        portfolioRepository.save(savedPortfolio);
        invalidate(user.getUsername());
        return toStatusDto(user, savedPortfolio);
    }

    public PortfolioStatusDto unpublish(UUID ownerId) {
        User user = requireUser(ownerId);
        Portfolio portfolio = portfolioRepository.findByOwnerId(ownerId).orElse(null);
        if (portfolio != null && portfolio.getStatus() == PortfolioStatus.PUBLISHED) {
            portfolio.setStatus(PortfolioStatus.DRAFT);
            portfolioRepository.save(portfolio);
        }
        invalidate(user.getUsername());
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
        User user = requireUser(ownerId);
        Profile profile = profileRepository.findByOwnerId(ownerId)
                .orElseThrow(() -> new BadRequestException(
                        "Add your full name and a headline to your profile before previewing."));
        String templateKey = requestedTemplateKey != null && !requestedTemplateKey.isBlank()
                ? templateService.requirePublished(requestedTemplateKey).getKey()
                : templateService.currentSelectionKey(ownerId);
        return snapshotBuilder.build(user, profile, templateKey,
                templateService.themeOptionsFor(ownerId), null);
    }

    // ---------------------------------------------------------------
    // Public: snapshot read, sitemap, contact
    // ---------------------------------------------------------------

    // Not readOnly: a page-view analytics row is written on each view.
    public PublicPortfolioDto getPublic(String username, String clientIp, String referrer) {
        String key = normalize(username);
        CacheEntry cached = publicCache.get(key);
        if (cached != null && cached.expiresAt().isAfter(Instant.now())) {
            recordView(cached.ownerId(), cached.payload().username(), clientIp, referrer);
            return cached.payload();
        }
        User user = requirePublishedUser(key);
        Portfolio portfolio = requirePublishedPortfolio(user);
        PortfolioPublication publication = publicationRepository
                .findFirstByPortfolioIdOrderByPublishedAtDesc(portfolio.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Portfolio not found"));
        // Pre-Phase-5 snapshots have no themeOptions; normalize to an
        // empty map on read (also enforced by the DTO compact constructor).
        PublicPortfolioDto payload = normalizeThemeOptions(deserialize(publication.getPayload()));
        publicCache.put(key, new CacheEntry(user.getId(), payload, Instant.now().plus(CACHE_TTL)));
        recordView(user.getId(), user.getUsername(), clientIp, referrer);
        return payload;
    }

    @Transactional(readOnly = true)
    public List<SitemapUsernameDto> sitemapUsernames() {
        List<Portfolio> published =
                portfolioRepository.findByStatusOrderByPublishedAtDesc(PortfolioStatus.PUBLISHED);
        if (published.isEmpty()) return List.of();
        Map<UUID, User> users = userRepository
                .findAllById(published.stream().map(Portfolio::getOwnerId).toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return published.stream()
                .filter(p -> {
                    User user = users.get(p.getOwnerId());
                    return user != null && user.isActive();
                })
                .map(p -> new SitemapUsernameDto(
                        users.get(p.getOwnerId()).getUsername(),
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
        User owner = requirePublishedUser(normalize(username));
        requirePublishedPortfolio(owner);

        ContactInquiryRequest legacy = new ContactInquiryRequest();
        legacy.setName(request != null ? request.getName() : null);
        legacy.setEmail(request != null ? request.getEmail() : null);
        legacy.setSubject(request != null ? request.getSubject() : null);
        legacy.setMessage(request != null ? request.getMessage() : null);
        ContactValidator.ValidatedContactInput validated = contactValidator.validateAndNormalize(legacy);
        contactRateLimiter.checkAndIncrement(clientIp);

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
        inquiry.setSubject(validated.sanitizedSubject());
        inquiry.setMessage(validated.originalMessage());
        inquiry.setStatus(mod.isSpam() && mod.confidence() >= 0.85
                ? InquiryStatus.REJECTED : InquiryStatus.NEW);
        inquiry.setIpAddress(clientIp);
        inquiry.setUserAgent(truncate(userAgent, 512));
        inquiry.setReferrer(truncate(referrer, 512));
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
        return new PublicContactResponse(saved.getId(), saved.getStatus().name(), saved.getCreatedAt());
    }

    // ---------------------------------------------------------------
    // Owner inbox
    // ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public PageResponse<InboxItemDto> listInbox(UUID ownerId, InquiryStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        var pageable = PageRequest.of(safePage, safeSize, Sort.by("createdAt").descending());
        Page<ContactInquiry> result = status == null
                ? contactInquiryRepository.findByOwnerIdAndDeletedAtIsNull(ownerId, pageable)
                : contactInquiryRepository.findByOwnerIdAndStatusAndDeletedAtIsNull(ownerId, status, pageable);
        return PageResponse.from(result.map(this::toInboxItem));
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
        return user;
    }

    private Portfolio requirePublishedPortfolio(User user) {
        Portfolio portfolio = portfolioRepository.findByOwnerId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Portfolio not found"));
        if (portfolio.getStatus() != PortfolioStatus.PUBLISHED) {
            throw new ResourceNotFoundException("Portfolio not found");
        }
        return portfolio;
    }

    private PortfolioStatusDto toStatusDto(User user, Portfolio portfolio) {
        return new PortfolioStatusDto(
                user.getUsername(),
                portfolio != null && portfolio.getStatus() != null
                        ? portfolio.getStatus().name() : PortfolioStatus.DRAFT.name(),
                portfolio != null && portfolio.getTemplateKey() != null
                        ? portfolio.getTemplateKey() : Portfolio.DEFAULT_TEMPLATE_KEY,
                portfolio != null ? portfolio.getPublishedAt() : null,
                "/u/" + user.getUsername());
    }

    private InboxItemDto toInboxItem(ContactInquiry inquiry) {
        return new InboxItemDto(
                inquiry.getId(), inquiry.getName(), inquiry.getEmail(), inquiry.getCompany(),
                inquiry.getSubject(), inquiry.getMessage(),
                inquiry.getStatus() != null ? inquiry.getStatus().name() : null,
                inquiry.getNotes(), inquiry.isSpam(), inquiry.getModerationStatus(),
                inquiry.getCreatedAt(), inquiry.getUpdatedAt());
    }

    private void recordView(UUID ownerId, String username, String clientIp, String referrer) {
        // ip_hash is a plain SHA-256 of the IP (no salt): enough to count
        // uniques/dedupe, never store the raw address on analytics rows.
        String ipHash = sha256Hex(clientIp != null && !clientIp.isBlank() ? clientIp.trim() : "unknown");
        String dedupeKey = ipHash + "|" + normalize(username);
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
        event.setPageSlug("/u/" + username);
        event.setIpHash(ipHash);
        event.setReferrer(truncate(referrer, 500));
        event.setCreatedAt(now);
        analyticsEventRepository.save(event);
    }

    private void invalidate(String username) {
        publicCache.remove(normalize(username));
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
                payload.integrations());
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
