package com.raviranjan.os.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.IntegrationAccount;
import com.raviranjan.os.domain.entity.IntegrationStatsCache;
import com.raviranjan.os.domain.enums.ProviderType;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.integration.stats.StatsFetcher;
import com.raviranjan.os.repository.IntegrationAccountRepository;
import com.raviranjan.os.repository.IntegrationStatsCacheRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** Phase 23 stats cache: TTL, stale-on-error, hide-on-failure, isolation, Sync Now. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IntegrationStatsServiceTest {

    @Mock IntegrationAccountRepository accountRepository;
    @Mock IntegrationStatsCacheRepository cacheRepository;
    @Mock PortfolioService portfolioService;

    final ObjectMapper mapper = new ObjectMapper();
    final UUID aliceId = UUID.randomUUID();
    final UUID bobId = UUID.randomUUID();
    final Map<String, IntegrationStatsCache> cache = new HashMap<>();
    final Map<String, IntegrationAccount> accounts = new HashMap<>();
    final AtomicInteger fetchCalls = new AtomicInteger();
    Function<String, Optional<JsonNode>> fetchBehaviour =
            u -> Optional.of(payload(u, 1));

    static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-28T00:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    final MutableClock clock = new MutableClock();
    IntegrationStatsService service;

    private JsonNode payload(String username, int marker) {
        var node = mapper.createObjectNode();
        node.put("provider", "github");
        node.put("username", username);
        node.put("publicRepos", marker);
        return node;
    }

    private IntegrationAccount account(UUID owner, ProviderType provider, String username) {
        IntegrationAccount a = new IntegrationAccount();
        a.setId(UUID.randomUUID());
        a.setOwnerId(owner);
        a.setProvider(provider);
        a.setAccountIdentifier(username);
        a.setEnabled(true);
        accounts.put(owner + "|" + provider, a);
        return a;
    }

    private void seedCache(UUID owner, ProviderType provider, String username,
                           Instant fetchedAt, int marker) throws Exception {
        IntegrationStatsCache row = new IntegrationStatsCache();
        row.setId(UUID.randomUUID());
        row.setOwnerId(owner);
        row.setProvider(provider);
        row.setUsername(username);
        row.setPayload(mapper.writeValueAsString(payload(username, marker)));
        row.setFetchedAt(fetchedAt);
        cache.put(owner + "|" + provider, row);
    }

    @BeforeEach
    void setUp() {
        StatsFetcher github = new StatsFetcher() {
            @Override public ProviderType provider() { return ProviderType.GITHUB; }
            @Override public Optional<JsonNode> fetch(String username) {
                fetchCalls.incrementAndGet();
                return fetchBehaviour.apply(username);
            }
        };
        service = new IntegrationStatsService(accountRepository, cacheRepository,
                portfolioService, List.of(github), mapper, clock);
        when(accountRepository.findByOwnerIdAndEnabledTrueOrderByProviderAsc(any()))
                .thenAnswer(inv -> accounts.values().stream()
                        .filter(a -> a.getOwnerId().equals(inv.getArgument(0)) && a.isEnabled())
                        .toList());
        when(accountRepository.findByOwnerIdAndProvider(any(), any()))
                .thenAnswer(inv -> Optional.ofNullable(
                        accounts.get(inv.getArgument(0) + "|" + inv.getArgument(1))));
        when(accountRepository.save(any(IntegrationAccount.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(cacheRepository.findByOwnerIdAndProvider(any(), any()))
                .thenAnswer(inv -> Optional.ofNullable(
                        cache.get(inv.getArgument(0) + "|" + inv.getArgument(1))));
        when(cacheRepository.save(any(IntegrationStatsCache.class))).thenAnswer(inv -> {
            IntegrationStatsCache row = inv.getArgument(0);
            if (row.getId() == null) row.setId(UUID.randomUUID());
            cache.put(row.getOwnerId() + "|" + row.getProvider(), row);
            return row;
        });
    }

    @Test
    void freshCacheServedWithoutFetch() throws Exception {
        account(aliceId, ProviderType.GITHUB, "alice-dev");
        seedCache(aliceId, ProviderType.GITHUB, "alice-dev",
                clock.now.minus(Duration.ofHours(1)), 7);
        var result = service.activityForOwner(aliceId);
        assertEquals(0, fetchCalls.get());
        JsonNode github = result.providers().get("github");
        assertNotNull(github);
        assertEquals(7, github.path("publicRepos").asInt());
        assertFalse(github.path("stale").asBoolean());
        assertEquals(clock.now.minus(Duration.ofHours(1)), result.fetchedAt());
    }

    @Test
    void expiredCacheRefreshesAndUpdatesRow() throws Exception {
        account(aliceId, ProviderType.GITHUB, "alice-dev");
        seedCache(aliceId, ProviderType.GITHUB, "alice-dev",
                clock.now.minus(Duration.ofHours(7)), 7);
        fetchBehaviour = u -> Optional.of(payload(u, 9));
        var result = service.activityForOwner(aliceId);
        assertEquals(1, fetchCalls.get());
        assertEquals(9, result.providers().get("github").path("publicRepos").asInt());
        assertFalse(result.providers().get("github").path("stale").asBoolean());
        assertEquals(clock.now,
                cache.get(aliceId + "|" + ProviderType.GITHUB).getFetchedAt());
    }

    @Test
    void staleOnErrorServesCachedPayload() throws Exception {
        account(aliceId, ProviderType.GITHUB, "alice-dev");
        seedCache(aliceId, ProviderType.GITHUB, "alice-dev",
                clock.now.minus(Duration.ofDays(2)), 7);
        fetchBehaviour = u -> Optional.empty();
        var result = service.activityForOwner(aliceId);
        JsonNode github = result.providers().get("github");
        assertNotNull(github, "stale cache must be served on fetch failure");
        assertEquals(7, github.path("publicRepos").asInt());
        assertTrue(github.path("stale").asBoolean());
    }

    @Test
    void hideOnFailureAndUsernameChangeInvalidatesCache() throws Exception {
        account(aliceId, ProviderType.GITHUB, "alice-dev");
        fetchBehaviour = u -> Optional.empty();
        assertTrue(service.activityForOwner(aliceId).providers().isEmpty(),
                "no cache + failed fetch = provider absent");

        // Cache fetched for a previous username is never served.
        seedCache(aliceId, ProviderType.GITHUB, "old-name",
                clock.now.minus(Duration.ofMinutes(5)), 7);
        assertTrue(service.activityForOwner(aliceId).providers().isEmpty());
    }

    @Test
    void ownerIsolationBobNeverSeesAliceStats() throws Exception {
        account(aliceId, ProviderType.GITHUB, "alice-dev");
        account(bobId, ProviderType.GITHUB, "bob-dev");
        seedCache(aliceId, ProviderType.GITHUB, "alice-dev",
                clock.now.minus(Duration.ofMinutes(5)), 7);
        fetchBehaviour = u -> Optional.empty();
        assertTrue(service.activityForOwner(bobId).providers().isEmpty(),
                "bob has no cache and fetch fails: alice's stats must not leak");
        assertEquals(7, service.activityForOwner(aliceId)
                .providers().get("github").path("publicRepos").asInt());
    }

    @Test
    void publicActivityRequiresPublishedPortfolio() {
        when(portfolioService.publishedSnapshot("ghost"))
                .thenThrow(new ResourceNotFoundException("Portfolio not found"));
        assertThrows(ResourceNotFoundException.class,
                () -> service.publicActivity("ghost"));
    }

    @Test
    void syncOwnForceRefreshesAndReportsOutcomes() throws Exception {
        IntegrationAccount alice = account(aliceId, ProviderType.GITHUB, "alice-dev");
        seedCache(aliceId, ProviderType.GITHUB, "alice-dev",
                clock.now.minus(Duration.ofMinutes(5)), 7);
        fetchBehaviour = u -> Optional.of(payload(u, 11));
        var synced = service.syncOwn(aliceId, "github");
        assertTrue(synced.synced(), "Sync Now bypasses the TTL");
        assertFalse(synced.stale());
        assertEquals(11, synced.stats().path("publicRepos").asInt());
        assertEquals(clock.now, alice.getLastSyncAt());

        fetchBehaviour = u -> Optional.empty();
        var stale = service.syncOwn(aliceId, "GITHUB");
        assertFalse(stale.synced());
        assertTrue(stale.stale());
        assertEquals(11, stale.stats().path("publicRepos").asInt());

        // Another user's account is a plain 404; bad provider 400; disabled 400.
        assertThrows(ResourceNotFoundException.class,
                () -> service.syncOwn(bobId, "github"));
        assertThrows(BadRequestException.class,
                () -> service.syncOwn(aliceId, "whatsapp"));
        alice.setEnabled(false);
        assertThrows(BadRequestException.class,
                () -> service.syncOwn(aliceId, "github"));
    }

    @Test
    void syncOwnFailureWithoutCacheIsHonest() {
        account(aliceId, ProviderType.GITHUB, "alice-dev");
        fetchBehaviour = u -> Optional.empty();
        var result = service.syncOwn(aliceId, "github");
        assertFalse(result.synced());
        assertFalse(result.stale());
        assertNull(result.stats());
        assertNull(result.fetchedAt());
    }
}
