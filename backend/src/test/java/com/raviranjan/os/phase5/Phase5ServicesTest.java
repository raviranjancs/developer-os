package com.raviranjan.os.phase5;

import com.raviranjan.os.controller.MeEntitlementsController;
import com.raviranjan.os.controller.MeNotificationPreferenceController;
import com.raviranjan.os.domain.entity.AnalyticsEvent;
import com.raviranjan.os.domain.entity.EmailOutbox;
import com.raviranjan.os.domain.entity.Entitlement;
import com.raviranjan.os.domain.entity.Notification;
import com.raviranjan.os.domain.entity.NotificationPreference;
import com.raviranjan.os.domain.entity.Subscription;
import com.raviranjan.os.domain.entity.Template;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementSource;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementStatus;
import com.raviranjan.os.domain.enums.BillingEnums.SubscriptionStatus;
import com.raviranjan.os.domain.enums.NotificationCategory;
import com.raviranjan.os.domain.enums.TemplatePricingType;
import com.raviranjan.os.dto.analytics.AnalyticsDtos.BeaconRequest;
import com.raviranjan.os.dto.notification.NotificationPreferenceDtos.PreferenceDto;
import com.raviranjan.os.dto.notification.NotificationPreferenceDtos.UpdatePreferencesRequest;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.repository.AnalyticsEventRepository;
import com.raviranjan.os.repository.AuditLogRepository;
import com.raviranjan.os.repository.EmailOutboxRepository;
import com.raviranjan.os.repository.EntitlementRepository;
import com.raviranjan.os.repository.NotificationPreferenceRepository;
import com.raviranjan.os.repository.NotificationRepository;
import com.raviranjan.os.repository.PortfolioRepository;
import com.raviranjan.os.repository.SubscriptionRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.AnalyticsBeaconService;
import com.raviranjan.os.service.EmailOutboxService;
import com.raviranjan.os.service.EntitlementService;
import com.raviranjan.os.service.NotificationPreferenceService;
import com.raviranjan.os.service.OwnerNotificationService;
import com.raviranjan.os.service.mail.MailTransport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Phase 5 services: notification preferences respected by
 * notifyOwner, email outbox honest-disabled + dispatch/retry,
 * central entitlements + portfolio limit, no-IP analytics beacon.
 * Mock repositories, existing test style.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class Phase5ServicesTest {

    @Mock NotificationPreferenceRepository preferenceRepo;
    @Mock EmailOutboxRepository outboxRepo;
    @Mock NotificationRepository notificationRepo;
    @Mock AuditLogRepository auditRepo;
    @Mock UserRepository userRepo;
    @Mock EntitlementRepository entitlementRepo;
    @Mock SubscriptionRepository subscriptionRepo;
    @Mock PortfolioRepository portfolioRepo;
    @Mock AnalyticsEventRepository analyticsRepo;

    final UUID alice = UUID.randomUUID();

    static class FakeTransport implements MailTransport {
        boolean configured;
        boolean fail;
        final List<String> sentTo = new ArrayList<>();
        @Override public boolean isConfigured() { return configured; }
        @Override public void send(String to, String subject, String text, String html)
                throws Exception {
            if (fail) throw new IllegalStateException("provider down");
            sentTo.add(to);
        }
    }

    private Map<NotificationPreference.Id, NotificationPreference> stubPreferences() {
        Map<NotificationPreference.Id, NotificationPreference> store = new HashMap<>();
        when(preferenceRepo.findById(any())).thenAnswer(i ->
                Optional.ofNullable(store.get(i.getArgument(0))));
        when(preferenceRepo.findById_UserId(any())).thenAnswer(i ->
                store.values().stream()
                        .filter(p -> p.getId().getUserId().equals(i.getArgument(0)))
                        .toList());
        when(preferenceRepo.save(any())).thenAnswer(i -> {
            NotificationPreference p = i.getArgument(0);
            store.put(p.getId(), p);
            return p;
        });
        return store;
    }

    private List<EmailOutbox> stubOutbox() {
        List<EmailOutbox> store = new ArrayList<>();
        when(outboxRepo.save(any())).thenAnswer(i -> {
            EmailOutbox row = i.getArgument(0);
            if (row.getId() == null) row.setId(UUID.randomUUID());
            if (!store.contains(row)) store.add(row);
            return row;
        });
        when(outboxRepo.findByDedupeKey(any())).thenAnswer(i -> store.stream()
                .filter(r -> java.util.Objects.equals(r.getDedupeKey(), i.getArgument(0)))
                .findFirst());
        when(outboxRepo.findDue(any(), any(), any())).thenAnswer(i -> store.stream()
                .filter(r -> r.getStatus() == EmailOutbox.Status.PENDING
                        || r.getStatus() == EmailOutbox.Status.FAILED)
                .filter(r -> r.getNextAttemptAt() == null
                        || !r.getNextAttemptAt().isAfter(Instant.now()))
                .toList());
        when(outboxRepo.countByStatus(any())).thenAnswer(i -> store.stream()
                .filter(r -> r.getStatus() == i.getArgument(0)).count());
        return store;
    }

    // ------------------------------------------------------------ preferences

    @Test
    void preferenceDefaultsAndUpdateValidation() {
        stubPreferences();
        NotificationPreferenceService svc = new NotificationPreferenceService(preferenceRepo);

        var defaults = svc.preferences(alice);
        assertFalse(defaults.emailDeliveryConfigured()); // no mail wired
        assertEquals(NotificationCategory.values().length, defaults.preferences().size());
        assertTrue(defaults.preferences().stream()
                .allMatch(p -> p.inAppEnabled() && !p.emailEnabled()));

        var updated = svc.update(alice, new UpdatePreferencesRequest(List.of(
                new PreferenceDto("CONTACT", false, true),
                new PreferenceDto("social", null, true))));
        var contact = updated.preferences().stream()
                .filter(p -> p.category().equals("CONTACT")).findFirst().orElseThrow();
        assertFalse(contact.inAppEnabled());
        assertTrue(contact.emailEnabled());
        var social = updated.preferences().stream()
                .filter(p -> p.category().equals("SOCIAL")).findFirst().orElseThrow();
        assertTrue(social.inAppEnabled()); // null flag = unchanged (default)
        assertTrue(social.emailEnabled());

        assertThrows(BadRequestException.class, () -> svc.update(alice,
                new UpdatePreferencesRequest(List.of(
                        new PreferenceDto("NOPE", true, true)))));
        assertThrows(BadRequestException.class, () -> svc.update(alice,
                new UpdatePreferencesRequest(List.of())));
        // category mapping from notification types
        assertEquals(NotificationCategory.CONTACT,
                NotificationCategory.fromType("CONTACT"));
        assertEquals(NotificationCategory.ORGANIZATION,
                NotificationCategory.fromType("ORGANIZATION_INVITE"));
        assertEquals(NotificationCategory.SYSTEM,
                NotificationCategory.fromType("WHATEVER"));
    }

    @Test
    void notifyOwnerRespectsPreferencesAndQueuesEmail() {
        stubPreferences();
        List<EmailOutbox> outbox = stubOutbox();
        FakeTransport transport = new FakeTransport(); // not configured
        EmailOutboxService outboxService = new EmailOutboxService(outboxRepo, transport);
        NotificationPreferenceService prefService =
                new NotificationPreferenceService(preferenceRepo);
        prefService.setEmailOutboxService(outboxService);

        User owner = new User();
        owner.setId(alice); owner.setUsername("alice");
        owner.setEmail("alice@example.com"); owner.setPasswordHash("x");
        when(userRepo.findById(alice)).thenReturn(Optional.of(owner));
        List<Notification> saved = new ArrayList<>();
        when(notificationRepo.save(any())).thenAnswer(i -> {
            Notification n = i.getArgument(0);
            if (n.getId() == null) n.setId(UUID.randomUUID());
            saved.add(n);
            return n;
        });

        OwnerNotificationService svc = new OwnerNotificationService(notificationRepo, auditRepo);
        svc.setPreferenceService(prefService);
        svc.setEmailOutboxService(outboxService);
        svc.setUserRepository(userRepo);

        // default: in-app only, no email queued
        assertNotNull(svc.notifyOwner(alice, "New contact inquiry", "hi",
                "INFO", "HIGH", "CONTACT", "/dashboard/inbox"));
        assertEquals(1, saved.size());
        assertTrue(outbox.isEmpty());

        // opt out of in-app, opt in to email for CONTACT
        prefService.update(alice, new UpdatePreferencesRequest(List.of(
                new PreferenceDto("CONTACT", false, true))));
        assertNull(svc.notifyOwner(alice, "New contact inquiry", "hi again",
                "INFO", "HIGH", "CONTACT", "/dashboard/inbox"));
        assertEquals(1, saved.size()); // no new in-app row
        assertEquals(1, outbox.size());
        assertEquals("alice@example.com", outbox.get(0).getRecipientEmail());
        assertEquals(EmailOutbox.Status.PENDING, outbox.get(0).getStatus());

        // other categories unaffected
        assertNotNull(svc.notifyOwner(alice, "Portfolio published", "live",
                "SUCCESS", "MEDIUM", "PUBLISH", "/u/alice"));
        assertEquals(2, saved.size());
    }

    // ------------------------------------------------------------ outbox

    @Test
    void outboxHonestDisabledThenDispatchAndRetry() {
        List<EmailOutbox> store = stubOutbox();
        FakeTransport transport = new FakeTransport();
        EmailOutboxService svc = new EmailOutboxService(outboxRepo, transport);

        EmailOutbox row = svc.enqueue(alice, "alice@example.com", "Hello",
                "body", null, "CONTACT", "notification:1");
        assertNotNull(row);
        // dedupe: same key returns the same row, no second queue entry
        assertSame(row, svc.enqueue(alice, "alice@example.com", "Hello",
                "body", null, "CONTACT", "notification:1"));
        assertEquals(1, store.size());
        assertNull(svc.enqueue(alice, "not-an-email", "x", "y", null, null, null));

        // mail not configured: dispatch is a no-op, row stays PENDING
        assertFalse(svc.isDeliveryConfigured());
        assertEquals(0, svc.dispatchDue());
        assertEquals(EmailOutbox.Status.PENDING, row.getStatus());
        assertTrue(transport.sentTo.isEmpty());

        // configured but failing: FAILED + backoff + lastError, not sent
        transport.configured = true;
        transport.fail = true;
        assertEquals(0, svc.dispatchDue());
        assertEquals(EmailOutbox.Status.FAILED, row.getStatus());
        assertEquals(1, row.getAttempts());
        assertNotNull(row.getLastError());
        assertTrue(row.getNextAttemptAt().isAfter(Instant.now()));

        // due again and provider healthy: SENT
        row.setNextAttemptAt(Instant.now().minusSeconds(1));
        transport.fail = false;
        assertEquals(1, svc.dispatchDue());
        assertEquals(EmailOutbox.Status.SENT, row.getStatus());
        assertNotNull(row.getSentAt());
        assertEquals(List.of("alice@example.com"), transport.sentTo);
    }

    // ------------------------------------------------------------ entitlements

    private Subscription subscription(SubscriptionStatus status, Instant periodEnd,
                                      boolean cancelAtPeriodEnd) {
        Subscription s = new Subscription();
        s.setUserId(alice);
        s.setPlanKey("pro");
        s.setProvider("sandbox");
        s.setStatus(status);
        s.setCurrentPeriodEnd(periodEnd);
        s.setCancelAtPeriodEnd(cancelAtPeriodEnd);
        return s;
    }

    @Test
    void entitlementServiceCentralPremiumLimitAndSnapshot() {
        EntitlementService svc =
                new EntitlementService(entitlementRepo, subscriptionRepo, portfolioRepo);
        when(subscriptionRepo.findByUserIdOrderByCreatedAtDesc(alice))
                .thenReturn(List.of());
        when(entitlementRepo.findByUserIdOrderByGrantedAtDesc(alice))
                .thenReturn(List.of());
        when(portfolioRepo.countByOwnerIdAndDeletedAtIsNull(alice)).thenReturn(1L);

        assertFalse(svc.isPremium(alice));
        assertEquals(1, svc.portfolioLimit(alice));
        var free = svc.snapshot(alice);
        assertEquals("FREE", free.plan());
        assertEquals(1, free.limits().portfolios());
        assertEquals(0, free.usage().portfoliosRemaining());
        assertFalse(free.features().stream()
                .filter(f -> f.key().equals("MULTIPLE_PORTFOLIOS"))
                .findFirst().orElseThrow().enabled());

        // premium via active subscription
        when(subscriptionRepo.findByUserIdOrderByCreatedAtDesc(alice)).thenReturn(
                List.of(subscription(SubscriptionStatus.ACTIVE,
                        Instant.now().plus(30, ChronoUnit.DAYS), false)));
        assertTrue(svc.isPremium(alice));
        assertEquals(5, svc.portfolioLimit(alice));
        var premium = svc.snapshot(alice);
        assertEquals("PREMIUM", premium.plan());
        assertEquals(5, premium.limits().portfolios());
        assertEquals(4, premium.usage().portfoliosRemaining());
        assertEquals("pro", premium.subscription().planKey());

        // expired subscription is not premium; cancelled-until-period-end is
        when(subscriptionRepo.findByUserIdOrderByCreatedAtDesc(alice)).thenReturn(
                List.of(subscription(SubscriptionStatus.ACTIVE,
                        Instant.now().minus(1, ChronoUnit.DAYS), false)));
        assertFalse(svc.isPremium(alice));
        when(subscriptionRepo.findByUserIdOrderByCreatedAtDesc(alice)).thenReturn(
                List.of(subscription(SubscriptionStatus.CANCELLED,
                        Instant.now().plus(5, ChronoUnit.DAYS), true)));
        assertTrue(svc.isPremium(alice));

        // template entitlement: free for all, paid needs row or premium
        Template freeTemplate = new Template();
        freeTemplate.setKey("free-one");
        freeTemplate.setPricingType(TemplatePricingType.FREE);
        assertTrue(svc.isEntitled(null, freeTemplate));

        Template paid = new Template();
        paid.setKey("paid-one");
        paid.setPricingType(TemplatePricingType.ONE_TIME);
        when(entitlementRepo.findByUserIdAndTemplateKeyAndStatus(
                alice, "paid-one", EntitlementStatus.ACTIVE)).thenReturn(List.of());
        assertFalse(svc.isEntitled(alice, paid));

        Entitlement row = new Entitlement();
        row.setUserId(alice);
        row.setTemplateKey("paid-one");
        row.setSource(EntitlementSource.ONE_TIME_PURCHASE);
        row.setStatus(EntitlementStatus.ACTIVE);
        when(entitlementRepo.findByUserIdAndTemplateKeyAndStatus(
                alice, "paid-one", EntitlementStatus.ACTIVE)).thenReturn(List.of(row));
        assertTrue(svc.isEntitled(alice, paid));
    }

    // ------------------------------------------------------------ beacon

    @Test
    void beaconStoresNoIpAndSanitizes() {
        List<AnalyticsEvent> saved = new ArrayList<>();
        when(analyticsRepo.save(any())).thenAnswer(i -> {
            AnalyticsEvent e = i.getArgument(0);
            saved.add(e);
            return e;
        });
        User owner = new User();
        owner.setId(alice); owner.setUsername("alice");
        owner.setEmail("alice@example.com"); owner.setPasswordHash("x");
        when(userRepo.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(owner));
        when(userRepo.findByUsernameIgnoreCase("nobody")).thenReturn(Optional.empty());

        AnalyticsBeaconService svc = new AnalyticsBeaconService(analyticsRepo, userRepo);
        var ok = svc.record(new BeaconRequest("page_view", "/u/alice?ref=secret#top",
                "alice", "https://user:pass@google.com/search?q=secret"));
        assertTrue(ok.accepted());
        assertEquals(1, saved.size());
        AnalyticsEvent event = saved.get(0);
        assertEquals("PAGE_VIEW", event.getEventType());
        assertEquals("/u/alice", event.getPageSlug());
        assertEquals("https://google.com/search", event.getReferrer());
        assertNull(event.getIpHash());
        assertEquals(alice, event.getOwnerId());

        // unknown username: accepted=false, nothing stored (no probing)
        assertFalse(svc.record(new BeaconRequest("PAGE_VIEW", "/u/nobody",
                "nobody", null)).accepted());
        assertEquals(1, saved.size());

        // allow-list + path validation
        assertThrows(BadRequestException.class, () -> svc.record(
                new BeaconRequest("DROP_TABLE", "/x", null, null)));
        assertThrows(BadRequestException.class, () -> svc.record(
                new BeaconRequest("PAGE_VIEW", "https://evil.example/x", null, null)));
        assertThrows(BadRequestException.class, () -> svc.record(
                new BeaconRequest("PAGE_VIEW", "  ", null, null)));
    }

    // ------------------------------------------------------------ controllers

    @Test
    void meControllersRejectAnonymousAndAdmin() {
        EntitlementService entitlements =
                new EntitlementService(entitlementRepo, subscriptionRepo, portfolioRepo);
        MeEntitlementsController entController = new MeEntitlementsController(entitlements);
        assertThrows(AccessDeniedException.class, () -> entController.entitlements(null));

        NotificationPreferenceService prefService =
                new NotificationPreferenceService(preferenceRepo);
        MeNotificationPreferenceController prefController =
                new MeNotificationPreferenceController(prefService);
        assertThrows(AccessDeniedException.class, () -> prefController.preferences(null));

        User user = new User();
        user.setId(alice); user.setUsername("alice");
        user.setEmail("alice@example.com"); user.setPasswordHash("x");
        Authentication auth = new UsernamePasswordAuthenticationToken(
                UserPrincipal.create(user), null,
                UserPrincipal.create(user).getAuthorities());
        when(subscriptionRepo.findByUserIdOrderByCreatedAtDesc(alice))
                .thenReturn(List.of());
        when(entitlementRepo.findByUserIdOrderByGrantedAtDesc(alice))
                .thenReturn(List.of());
        when(portfolioRepo.countByOwnerIdAndDeletedAtIsNull(alice)).thenReturn(0L);
        stubPreferences();
        assertEquals(200, entController.entitlements(auth).getStatusCode().value());
        assertEquals(200, prefController.preferences(auth).getStatusCode().value());
        verifyNoInteractions(analyticsRepo);
    }
}
