package com.raviranjan.os.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.Entitlement;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementSource;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementStatus;
import com.raviranjan.os.dto.billing.BillingDtos.BillingOverviewDto;
import com.raviranjan.os.dto.me.MeAccountUpdateRequest;
import com.raviranjan.os.dto.me.MeProfileDto;
import com.raviranjan.os.repository.*;
import com.raviranjan.os.service.AiStudioService;
import com.raviranjan.os.service.BillingService;
import com.raviranjan.os.service.MeService;
import com.raviranjan.os.service.ai.AiProvider;
import com.raviranjan.os.service.billing.BillingProviderRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Phase 8 isolation gaps not already covered by phases 2-7 suites
 * (projects/experience/skills/inbox/entitlement-expiry/webhook-replay/
 * cache/unpublished/self-register-role are covered there): profile,
 * billing overview entitlements, AI usage, account-update role fields.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IsolationGapTest {

    @Mock UserRepository userRepo;
    @Mock ProfileRepository profileRepo;
    @Mock ProjectRepository projectRepo;

    @Test
    void profileReadAndUpdateTouchOnlyOwnersRow() {
        UUID alice = UUID.randomUUID(), bob = UUID.randomUUID();
        Profile aliceProfile = new Profile();
        aliceProfile.setOwnerId(alice);
        aliceProfile.setFullName("Alice");
        Profile bobProfile = new Profile();
        bobProfile.setOwnerId(bob);
        bobProfile.setFullName("Bob");
        when(profileRepo.findByOwnerId(alice)).thenReturn(Optional.of(aliceProfile));
        when(profileRepo.findByOwnerId(bob)).thenReturn(Optional.of(bobProfile));
        when(profileRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        MeService me = new MeService(userRepo, profileRepo, projectRepo);

        assertEquals("Alice", me.getProfile(alice).getFullName());
        MeProfileDto update = new MeProfileDto();
        update.setFullName("Alice Updated");
        update.setHeadline("Engineer");
        assertEquals("Alice Updated", me.updateProfile(alice, update).getFullName());
        assertEquals("Bob", bobProfile.getFullName()); // B untouched
        verify(profileRepo, never()).findByOwnerId(bob);
    }

    @Test
    void billingOverviewEntitlementsScopedToOwner() {
        UUID alice = UUID.randomUUID(), bob = UUID.randomUUID();
        EntitlementRepository entitlementRepo = mock(EntitlementRepository.class);
        SubscriptionRepository subscriptionRepo = mock(SubscriptionRepository.class);
        BillingTransactionRepository txRepo = mock(BillingTransactionRepository.class);
        BillingProviderRegistry providers = mock(BillingProviderRegistry.class);
        Entitlement aliceEnt = new Entitlement();
        aliceEnt.setId(UUID.randomUUID());
        aliceEnt.setUserId(alice);
        aliceEnt.setTemplateKey("editorial");
        aliceEnt.setSource(EntitlementSource.ONE_TIME_PURCHASE);
        aliceEnt.setStatus(EntitlementStatus.ACTIVE);
        aliceEnt.setGrantedAt(Instant.now());
        when(entitlementRepo.findByUserIdOrderByGrantedAtDesc(alice)).thenReturn(List.of(aliceEnt));
        when(entitlementRepo.findByUserIdOrderByGrantedAtDesc(bob)).thenReturn(List.of());
        when(subscriptionRepo.findFirstByUserIdOrderByCreatedAtDesc(any())).thenReturn(Optional.empty());
        when(txRepo.findTop20ByUserIdOrderByCreatedAtDesc(any())).thenReturn(List.of());
        BillingService billing = new BillingService(
                mock(TemplateRepository.class), mock(SubscriptionPlanRepository.class),
                mock(CouponRepository.class), txRepo, entitlementRepo, subscriptionRepo,
                mock(WebhookEventRepository.class), mock(AuditLogRepository.class), userRepo,
                mock(com.raviranjan.os.service.TemplateEntitlementService.class), providers);

        BillingOverviewDto bobView = billing.overview(bob);
        assertTrue(bobView.entitlements().isEmpty());
        assertEquals(1, billing.overview(alice).entitlements().size());
        verify(entitlementRepo, never()).findTop100ByOrderByGrantedAtDesc();
    }

    @Test
    void aiUsageCountsScopedToOwner() {
        UUID alice = UUID.randomUUID(), bob = UUID.randomUUID();
        AiProvider provider = mock(AiProvider.class);
        UserAiKeyRepository keyRepo = mock(UserAiKeyRepository.class);
        AiUsageLogRepository usageRepo = mock(AiUsageLogRepository.class);
        SubscriptionRepository subscriptionRepo = mock(SubscriptionRepository.class);
        when(keyRepo.findByUserId(any())).thenReturn(Optional.empty());
        when(subscriptionRepo.findFirstByUserIdOrderByCreatedAtDesc(any())).thenReturn(Optional.empty());
        when(subscriptionRepo.findByUserIdOrderByCreatedAtDesc(any())).thenReturn(List.of());
        when(usageRepo.countByUserIdAndByokFalseAndStatusAndCreatedAtGreaterThanEqual(
                eq(alice), anyString(), any())).thenReturn(3L);
        when(usageRepo.countByUserIdAndByokFalseAndStatusAndCreatedAtGreaterThanEqual(
                eq(bob), anyString(), any())).thenReturn(0L);
        AiStudioService ai = new AiStudioService(provider, keyRepo, usageRepo,
                profileRepo, projectRepo, mock(SkillRepository.class),
                mock(ExperienceRepository.class), mock(EducationRepository.class),
                mock(PortfolioRepository.class), subscriptionRepo,
                mock(AuditLogRepository.class), mock(CredentialEncryptionService.class),
                mock(MeService.class), new ObjectMapper(), 10, 100, 100, 1000, 10);

        assertEquals(3, ai.usage(alice).usedToday());
        assertEquals(0, ai.usage(bob).usedToday());
        verify(keyRepo).findByUserId(alice);
        verify(keyRepo).findByUserId(bob);
    }

    @Test
    void accountUpdateIgnoresClientSuppliedRoleFields() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        MeAccountUpdateRequest req = mapper.readValue(
                "{\"displayName\":\"Alice\",\"role\":\"SUPER_ADMIN\",\"roles\":[\"ADMIN\"],"
                        + "\"username\":\"root\",\"email\":\"root@example.com\"}",
                MeAccountUpdateRequest.class);
        assertEquals("Alice", req.getDisplayName());
        // DTO has no role/username/email fields at all: nothing to escalate.
        assertEquals(1, MeAccountUpdateRequest.class.getDeclaredFields().length);
    }
}
