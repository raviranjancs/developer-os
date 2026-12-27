package com.raviranjan.os.analytics;

import com.raviranjan.os.controller.MeAnalyticsController;
import com.raviranjan.os.controller.SuperAdminOverviewController;
import com.raviranjan.os.domain.entity.AdminUser;
import com.raviranjan.os.domain.entity.AnalyticsEvent;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.BillingEnums.TransactionStatus;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.analytics.AnalyticsDtos.MeAnalyticsDto;
import com.raviranjan.os.dto.analytics.AnalyticsDtos.SuperAdminOverviewDto;
import com.raviranjan.os.repository.AiUsageLogRepository;
import com.raviranjan.os.repository.AnalyticsEventRepository;
import com.raviranjan.os.repository.BillingTransactionRepository;
import com.raviranjan.os.repository.EntitlementRepository;
import com.raviranjan.os.repository.PortfolioRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.AnalyticsService;
import com.raviranjan.os.service.SuperAdminOverviewService;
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
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AnalyticsAndOverviewTest {

    @Mock AnalyticsEventRepository analyticsRepo;
    @Mock UserRepository userRepo;
    @Mock PortfolioRepository portfolioRepo;
    @Mock BillingTransactionRepository txRepo;
    @Mock EntitlementRepository entitlementRepo;
    @Mock AiUsageLogRepository aiUsageRepo;

    private AnalyticsEvent view(UUID owner, String ipHash, String referrer, LocalDate day) {
        AnalyticsEvent e = new AnalyticsEvent();
        e.setOwnerId(owner);
        e.setEventType("PAGE_VIEW");
        e.setIpHash(ipHash);
        e.setReferrer(referrer);
        e.setCreatedAt(day.atTime(12, 0).toInstant(ZoneOffset.UTC));
        return e;
    }

    @Test
    void analyticsAggregatesOnlyOwnersViewsWithUniquesSeriesAndReferrers() {
        UUID alice = UUID.randomUUID();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        when(analyticsRepo.findByOwnerIdAndEventTypeAndCreatedAtGreaterThanEqualOrderByCreatedAtAsc(
                eq(alice), eq("PAGE_VIEW"), any())).thenReturn(List.of(
                view(alice, "hash-a", "https://google.com", today),
                view(alice, "hash-a", "https://google.com", today),
                view(alice, "hash-b", null, today),
                view(alice, "hash-b", "  ", today.minusDays(2)),
                view(alice, "hash-c", "https://github.com", today.minusDays(2))));

        MeAnalyticsDto dto = new AnalyticsService(analyticsRepo).myAnalytics(alice, 7);

        assertEquals(7, dto.days());
        assertEquals(5, dto.totalViews());
        assertEquals(3, dto.uniqueVisitors());
        assertEquals(7, dto.series().size());
        assertEquals(today.toString(), dto.series().get(6).date());
        assertEquals(3, dto.series().get(6).views());
        assertEquals(2, dto.series().get(6).uniqueVisitors());
        assertEquals(0, dto.series().get(5).views()); // zero-filled gap day
        assertEquals(2, dto.series().get(4).views());
        assertEquals(2, dto.topReferrers().size()); // blank/null referrers excluded
        assertEquals("https://google.com", dto.topReferrers().get(0).referrer());
        assertEquals(2, dto.topReferrers().get(0).views());
        // Owner scoping is in the query itself.
        verify(analyticsRepo).findByOwnerIdAndEventTypeAndCreatedAtGreaterThanEqualOrderByCreatedAtAsc(
                eq(alice), eq("PAGE_VIEW"), any());
    }

    @Test
    void analyticsDaysClampedAndEmptyIsZeros() {
        UUID alice = UUID.randomUUID();
        when(analyticsRepo.findByOwnerIdAndEventTypeAndCreatedAtGreaterThanEqualOrderByCreatedAtAsc(
                any(), any(), any())).thenReturn(List.of());
        AnalyticsService service = new AnalyticsService(analyticsRepo);
        assertEquals(365, service.myAnalytics(alice, 100000).days());
        MeAnalyticsDto one = service.myAnalytics(alice, 0);
        assertEquals(1, one.days());
        assertEquals(0, one.totalViews());
        assertEquals(0, one.uniqueVisitors());
        assertTrue(one.topReferrers().isEmpty());
    }

    @Test
    void overviewReturnsRealCounts() {
        when(userRepo.count()).thenReturn(10L);
        when(userRepo.countByStatus(UserStatus.ACTIVE)).thenReturn(8L);
        when(portfolioRepo.countByStatus(PortfolioStatus.PUBLISHED)).thenReturn(4L);
        when(txRepo.count()).thenReturn(6L);
        when(txRepo.countByStatus(TransactionStatus.PAID)).thenReturn(5L);
        when(entitlementRepo.count()).thenReturn(7L);
        when(aiUsageRepo.countByCreatedAtGreaterThanEqual(any(Instant.class))).thenReturn(42L);

        SuperAdminOverviewDto dto = new SuperAdminOverviewService(
                userRepo, portfolioRepo, txRepo, entitlementRepo, aiUsageRepo).overview();
        assertEquals(10, dto.totalUsers());
        assertEquals(8, dto.activeUsers());
        assertEquals(4, dto.publishedPortfolios());
        assertEquals(6, dto.totalTransactions());
        assertEquals(5, dto.paidTransactions());
        assertEquals(7, dto.totalEntitlements());
        assertEquals(42, dto.aiCallsLast30Days());
    }

    @Test
    void overviewControllerRejectsRegularUserAndAnonymous() {
        SuperAdminOverviewService service = mock(SuperAdminOverviewService.class);
        SuperAdminOverviewController controller = new SuperAdminOverviewController(service);

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("alice");
        Authentication userAuth = new UsernamePasswordAuthenticationToken(
                UserPrincipal.create(user), null, UserPrincipal.create(user).getAuthorities());
        assertThrows(AccessDeniedException.class, () -> controller.overview(userAuth));
        assertThrows(AccessDeniedException.class, () -> controller.overview(null));
        verifyNoInteractions(service);

        AdminUser admin = new AdminUser();
        admin.setId(UUID.randomUUID());
        admin.setUsername("root");
        Authentication adminAuth = new UsernamePasswordAuthenticationToken(
                UserPrincipal.create(admin), null, UserPrincipal.create(admin).getAuthorities());
        when(service.overview()).thenReturn(new SuperAdminOverviewDto(1, 1, 0, 0, 0, 0, 0));
        assertEquals(200, controller.overview(adminAuth).getStatusCode().value());
    }

    @Test
    void meAnalyticsControllerRejectsAdminPrincipal() {
        AnalyticsService service = mock(AnalyticsService.class);
        MeAnalyticsController controller = new MeAnalyticsController(service);
        AdminUser admin = new AdminUser();
        admin.setId(UUID.randomUUID());
        admin.setUsername("root");
        Authentication adminAuth = new UsernamePasswordAuthenticationToken(
                UserPrincipal.create(admin), null, UserPrincipal.create(admin).getAuthorities());
        assertThrows(AccessDeniedException.class, () -> controller.myAnalytics(30, adminAuth));
        assertThrows(AccessDeniedException.class, () -> controller.myAnalytics(30, null));
        verifyNoInteractions(service);
    }
}
