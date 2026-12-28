package com.raviranjan.os.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.raviranjan.os.domain.entity.IntegrationAccount;
import com.raviranjan.os.domain.entity.IntegrationStatsCache;
import com.raviranjan.os.domain.enums.ProviderHealth;
import com.raviranjan.os.domain.enums.ProviderType;
import com.raviranjan.os.dto.integration.IntegrationStatsDtos.IntegrationSyncResponse;
import com.raviranjan.os.dto.integration.IntegrationStatsDtos.PublicActivityResponse;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.integration.stats.StatsFetcher;
import com.raviranjan.os.repository.IntegrationAccountRepository;
import com.raviranjan.os.repository.IntegrationStatsCacheRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Phase 23 per-user integration stats: public activity feed + owner
 * "Sync Now", backed by the owner-scoped
 * {@link IntegrationStatsCache} (one row per owner+provider).
 *
 * <p>Rules:
 * <ul>
 *   <li>Cache TTL {@link #CACHE_TTL} (6h). Fresh cache is served
 *       without any outbound call.</li>
 *   <li>Stale-on-error: a failed refresh serves the cached payload
 *       with {@code stale=true} instead of erroring the page.</li>
 *   <li>Hide-on-failure: no cache + failed fetch (or not connected /
 *       disabled) = provider absent from the response. Numbers are
 *       never fabricated.</li>
 *   <li>Username change invalidates: cached data fetched for a
 *       different platform username is never served.</li>
 *   <li>Owner isolation: accounts and cache rows are always looked up
 *       by (ownerId, provider); the public path resolves the owner
 *       from the published portfolio only (unpublished/unknown/
 *       suspended username = 404, same as the public page).</li>
 * </ul>
 */
@Service
public class IntegrationStatsService {

    private static final Logger log = LoggerFactory.getLogger(IntegrationStatsService.class);

    static final Duration CACHE_TTL = Duration.ofHours(6);

    private final IntegrationAccountRepository accountRepository;
    private final IntegrationStatsCacheRepository cacheRepository;
    private final PortfolioService portfolioService;
    private final Map<ProviderType, StatsFetcher> fetchers;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    /** Per (owner,provider) locks so concurrent refreshes upsert once. */
    private final Map<String, Object> refreshLocks = new ConcurrentHashMap<>();

    @Autowired
    public IntegrationStatsService(IntegrationAccountRepository accountRepository,
                                   IntegrationStatsCacheRepository cacheRepository,
                                   PortfolioService portfolioService,
                                   List<StatsFetcher> fetchers,
                                   ObjectMapper objectMapper) {
        this(accountRepository, cacheRepository, portfolioService, fetchers,
                objectMapper, Clock.systemUTC());
    }

    IntegrationStatsService(IntegrationAccountRepository accountRepository,
                            IntegrationStatsCacheRepository cacheRepository,
                            PortfolioService portfolioService,
                            List<StatsFetcher> fetchers,
                            ObjectMapper objectMapper,
                            Clock clock) {
        this.accountRepository = accountRepository;
        this.cacheRepository = cacheRepository;
        this.portfolioService = portfolioService;
        this.fetchers = new EnumMap<>(ProviderType.class);
        if (fetchers != null) {
            for (StatsFetcher fetcher : fetchers) {
                this.fetchers.put(fetcher.provider(), fetcher);
            }
        }
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    // ---------------------------------------------------------------
    // Public activity
    // ---------------------------------------------------------------

    /**
     * Activity for a published portfolio. 404 for unknown/unpublished/
     * suspended usernames (via PortfolioService, same rule as the
     * public page and Ask AI).
     */
    public PublicActivityResponse publicActivity(String username) {
        UUID ownerId = portfolioService.publishedSnapshot(username).ownerId();
        return activityForOwner(ownerId);
    }

    /** Owner-scoped activity (also the shape Sync Now refreshes into). */
    public PublicActivityResponse activityForOwner(UUID ownerId) {
        Map<String, JsonNode> providers = new LinkedHashMap<>();
        Instant newest = null;
        for (IntegrationAccount account : accountRepository
                .findByOwnerIdAndEnabledTrueOrderByProviderAsc(ownerId)) {
            if (!IntegrationProfileUrls.isUserConnectable(account.getProvider())) {
                continue;
            }
            Optional<Served> served = serve(ownerId, account, false);
            if (served.isEmpty()) continue;
            providers.put(key(account.getProvider()), served.get().payload());
            if (newest == null || served.get().fetchedAt().isAfter(newest)) {
                newest = served.get().fetchedAt();
            }
        }
        return new PublicActivityResponse(providers, newest);
    }

    // ---------------------------------------------------------------
    // Owner Sync Now
    // ---------------------------------------------------------------

    /**
     * Force-refresh the caller's own stats for one provider and return
     * the summary. Provider outcomes are reported in-band
     * ({@code synced}/{@code stale}); only request errors throw
     * (400 unknown/disabled provider, 404 not connected).
     */
    public IntegrationSyncResponse syncOwn(UUID ownerId, String providerRaw) {
        ProviderType provider = parseProvider(providerRaw);
        IntegrationAccount account = accountRepository
                .findByOwnerIdAndProvider(ownerId, provider)
                .orElseThrow(() -> new ResourceNotFoundException("Integration not found"));
        if (!account.isEnabled()) {
            throw new BadRequestException(
                    "This integration is disabled. Enable it before syncing.");
        }
        String username = account.getAccountIdentifier();
        synchronized (lockFor(ownerId, provider)) {
            StatsFetcher.FetchOutcome outcome = fetchDetailed(provider, username);
            Optional<JsonNode> fetched = outcome.payload();
            if (fetched.isPresent()) {
                Instant now = Instant.now(clock);
                IntegrationStatsCache row = upsert(ownerId, provider, username,
                        fetched.get(), now);
                account.setLastSyncAt(now);
                account.setHealthStatus(ProviderHealth.HEALTHY);
                accountRepository.save(account);
                String message = provider.name() + " stats synced."
                        + (outcome.detail() != null ? " " + outcome.detail() : "");
                return new IntegrationSyncResponse(true, provider.name(), username,
                        false, row.getFetchedAt(), message,
                        annotate(fetched.get(), row.getFetchedAt(), false));
            }
            // Phase 25: surface the specific cause to the owner (rate
            // limit / rejected token / unknown user / timeout) instead
            // of a generic "try again" that hides a fixable problem.
            String detail = outcome.detail() != null ? outcome.detail()
                    : "Could not fetch " + provider.name() + " stats for '"
                            + username + "'. Check the username is correct and public.";
            log.warn("[stats] sync failed provider={} username={} detail={}",
                    provider, username, detail);
            account.setHealthStatus(ProviderHealth.DEGRADED);
            accountRepository.save(account);
            Optional<IntegrationStatsCache> cached = matchingCache(ownerId, account);
            if (cached.isPresent()) {
                IntegrationStatsCache row = cached.get();
                return new IntegrationSyncResponse(false, provider.name(), username,
                        true, row.getFetchedAt(),
                        detail + " Showing last synced data.",
                        annotate(parsePayload(row), row.getFetchedAt(), true));
            }
            return new IntegrationSyncResponse(false, provider.name(), username,
                    false, null, detail, null);
        }
    }

    // ---------------------------------------------------------------
    // Cache serve / refresh
    // ---------------------------------------------------------------

    private record Served(JsonNode payload, Instant fetchedAt) {}

    private Optional<Served> serve(UUID ownerId, IntegrationAccount account,
                                   boolean forceRefresh) {
        ProviderType provider = account.getProvider();
        String username = account.getAccountIdentifier();
        if (username == null || username.isBlank()) return Optional.empty();
        Optional<IntegrationStatsCache> cached = matchingCache(ownerId, account);
        Instant now = Instant.now(clock);
        if (!forceRefresh && cached.isPresent()
                && cached.get().getFetchedAt().plus(CACHE_TTL).isAfter(now)) {
            JsonNode payload = parsePayload(cached.get());
            if (payload != null) {
                return Optional.of(new Served(
                        annotate(payload, cached.get().getFetchedAt(), false),
                        cached.get().getFetchedAt()));
            }
        }
        synchronized (lockFor(ownerId, provider)) {
            // Re-check inside the lock: another thread may have refreshed.
            cached = matchingCache(ownerId, account);
            now = Instant.now(clock);
            if (!forceRefresh && cached.isPresent()
                    && cached.get().getFetchedAt().plus(CACHE_TTL).isAfter(now)) {
                JsonNode payload = parsePayload(cached.get());
                if (payload != null) {
                    return Optional.of(new Served(
                            annotate(payload, cached.get().getFetchedAt(), false),
                            cached.get().getFetchedAt()));
                }
            }
            Optional<JsonNode> fetched = fetch(provider, username);
            if (fetched.isPresent()) {
                IntegrationStatsCache row = upsert(ownerId, provider, username,
                        fetched.get(), now);
                return Optional.of(new Served(
                        annotate(fetched.get(), row.getFetchedAt(), false),
                        row.getFetchedAt()));
            }
            if (cached.isPresent()) {
                JsonNode payload = parsePayload(cached.get());
                if (payload != null) {
                    return Optional.of(new Served(
                            annotate(payload, cached.get().getFetchedAt(), true),
                            cached.get().getFetchedAt()));
                }
            }
            return Optional.empty();
        }
    }

    private Optional<JsonNode> fetch(ProviderType provider, String username) {
        return fetchDetailed(provider, username).payload();
    }

    private StatsFetcher.FetchOutcome fetchDetailed(ProviderType provider, String username) {
        StatsFetcher fetcher = fetchers.get(provider);
        if (fetcher == null) {
            return StatsFetcher.FetchOutcome.failed(
                    "No stats fetcher is available for " + provider.name() + ".");
        }
        try {
            return fetcher.fetchDetailed(username.trim());
        } catch (Exception e) {
            log.warn("[stats] {} fetch failed: {}", provider, e.getClass().getSimpleName());
            return StatsFetcher.FetchOutcome.failed(
                    provider.name() + " fetch failed unexpectedly ("
                            + e.getClass().getSimpleName() + ").");
        }
    }

    /** Cache row only if it was fetched for the currently connected username. */
    private Optional<IntegrationStatsCache> matchingCache(UUID ownerId,
                                                          IntegrationAccount account) {
        return cacheRepository.findByOwnerIdAndProvider(ownerId, account.getProvider())
                .filter(row -> row.getUsername() != null
                        && account.getAccountIdentifier() != null
                        && row.getUsername().equalsIgnoreCase(
                                account.getAccountIdentifier().trim()));
    }

    private IntegrationStatsCache upsert(UUID ownerId, ProviderType provider,
                                         String username, JsonNode payload, Instant now) {
        IntegrationStatsCache row = cacheRepository
                .findByOwnerIdAndProvider(ownerId, provider)
                .orElseGet(IntegrationStatsCache::new);
        row.setOwnerId(ownerId);
        row.setProvider(provider);
        row.setUsername(username.trim());
        try {
            row.setPayload(objectMapper.writeValueAsString(payload));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize stats payload", e);
        }
        row.setFetchedAt(now);
        return cacheRepository.save(row);
    }

    private JsonNode parsePayload(IntegrationStatsCache row) {
        try {
            JsonNode payload = objectMapper.readTree(row.getPayload());
            return payload != null && payload.isObject() ? payload : null;
        } catch (Exception e) {
            log.warn("[stats] unreadable cached payload for provider {}", row.getProvider());
            return null;
        }
    }

    /** Copy + serve-time annotations; the stored payload stays clean. */
    private JsonNode annotate(JsonNode payload, Instant fetchedAt, boolean stale) {
        ObjectNode copy = payload.deepCopy();
        copy.put("fetchedAt", fetchedAt.toString());
        copy.put("stale", stale);
        return copy;
    }

    private Object lockFor(UUID ownerId, ProviderType provider) {
        return refreshLocks.computeIfAbsent(ownerId + "|" + provider, k -> new Object());
    }

    static ProviderType parseProvider(String providerRaw) {
        ProviderType type;
        try {
            type = ProviderType.valueOf(providerRaw == null ? ""
                    : providerRaw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Provider must be one of GITHUB, LEETCODE, GFG");
        }
        if (!IntegrationProfileUrls.isUserConnectable(type)) {
            throw new BadRequestException("Provider must be one of GITHUB, LEETCODE, GFG");
        }
        return type;
    }

    private static String key(ProviderType provider) {
        return provider.name().toLowerCase(Locale.ROOT);
    }
}
