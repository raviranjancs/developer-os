package com.raviranjan.os.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.*;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationRole;
import com.raviranjan.os.dto.business.BusinessDtos.ProductRequest;
import com.raviranjan.os.dto.organization.OrganizationDtos.CreateInviteRequest;
import com.raviranjan.os.exception.PlanLimitException;
import com.raviranjan.os.repository.*;
import com.raviranjan.os.service.security.ContactValidator;
import com.raviranjan.os.service.security.PublicContactRateLimiter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Social Phase E caps: org members Free 5/Premium 50 (owner plan),
 *  business products Free 10/Premium 100, entitlements snapshot. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlanLimitsPhaseETest {
    @Mock OrganizationRepository organizations;
    @Mock OrganizationMemberRepository members;
    @Mock OrganizationInviteRepository invites;
    @Mock UserRepository users;
    @Mock BusinessPortfolioRepository businesses;
    @Mock BusinessServiceItemRepository bizServices;
    @Mock BusinessProductRepository products;
    @Mock BusinessGalleryItemRepository gallery;
    @Mock BusinessTestimonialRepository testimonials;
    @Mock ContactInquiryRepository inquiries;
    @Mock EntitlementRepository entitlementRepo;
    @Mock SubscriptionRepository subscriptionRepo;
    @Mock PortfolioRepository portfolioRepo;

    final UUID owner = UUID.randomUUID(), invitee = UUID.randomUUID(),
            orgId = UUID.randomUUID();

    private OrganizationService orgSvc(long memberCount, boolean premiumOwner) {
        Organization org = new Organization();
        org.setId(orgId); org.setSlug("acme"); org.setName("Acme");
        org.setCreatedById(owner);
        OrganizationMember me = new OrganizationMember();
        me.setOrganizationId(orgId); me.setUserId(owner);
        me.setRole(OrganizationRole.OWNER);
        User inv = new User(); inv.setId(invitee); inv.setUsername("invitee");
        when(members.findByOrganizationIdAndUserId(orgId, owner)).thenReturn(Optional.of(me));
        when(members.findByOrganizationIdAndUserId(orgId, invitee)).thenReturn(Optional.empty());
        when(members.countByOrganizationId(orgId)).thenReturn(memberCount);
        when(users.findByUsernameIgnoreCase("invitee")).thenReturn(Optional.of(inv));
        when(invites.existsByOrganizationIdAndInvitedUserIdAndStatus(any(), any(), any()))
            .thenReturn(false);
        when(invites.findByOrganizationIdOrderByCreatedAtDesc(orgId)).thenReturn(List.of());
        when(organizations.findById(orgId)).thenReturn(Optional.of(org));
        when(invites.save(any())).thenAnswer(i -> i.getArgument(0));
        OrganizationService svc = new OrganizationService(
            organizations, members, invites, users);
        if (premiumOwner) {
            EntitlementService ent = mock(EntitlementService.class);
            when(ent.orgMemberLimit(owner)).thenReturn(EntitlementService.PREMIUM_ORG_MEMBER_LIMIT);
            svc.setEntitlements(ent);
        }
        return svc;
    }

    @Test void freeOrgInviteBlockedAtFiveMembers() {
        var ex = assertThrows(PlanLimitException.class, () ->
            orgSvc(5, false).createInvite(owner, orgId,
                new CreateInviteRequest("invitee", null, OrganizationRole.MEMBER)));
        assertEquals("ORG_MEMBER_LIMIT_REACHED", ex.getCode());
    }

    @Test void freeOrgInviteAllowedBelowFiveAndPremiumUpToFifty() {
        assertNotNull(orgSvc(4, false).createInvite(owner, orgId,
            new CreateInviteRequest("invitee", null, OrganizationRole.MEMBER)).token());
        assertNotNull(orgSvc(49, true).createInvite(owner, orgId,
            new CreateInviteRequest("invitee", null, OrganizationRole.MEMBER)).token());
        assertThrows(PlanLimitException.class, () ->
            orgSvc(50, true).createInvite(owner, orgId,
                new CreateInviteRequest("invitee", null, OrganizationRole.MEMBER)));
    }

    private BusinessPortfolioService bizSvc(int existingProducts, boolean premium) {
        BusinessPortfolio b = new BusinessPortfolio();
        b.setId(UUID.randomUUID()); b.setOwnerId(owner); b.setSlug("biz");
        when(businesses.findByOwnerId(owner)).thenReturn(Optional.of(b));
        when(products.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(any()))
            .thenReturn(IntStream.range(0, existingProducts)
                .mapToObj(i -> new BusinessProduct()).toList());
        when(products.save(any())).thenAnswer(i -> i.getArgument(0));
        BusinessPortfolioService svc = new BusinessPortfolioService(
            businesses, bizServices, products, gallery, testimonials, inquiries,
            new ObjectMapper(), new ContactValidator(),
            new PublicContactRateLimiter(5), null);
        if (premium) {
            EntitlementService ent = mock(EntitlementService.class);
            when(ent.businessProductLimit(owner))
                .thenReturn(EntitlementService.PREMIUM_BUSINESS_PRODUCT_LIMIT);
            svc.setEntitlements(ent);
        }
        return svc;
    }

    private ProductRequest product() {
        return new ProductRequest("Widget", "Desc", BigDecimal.TEN, "INR", null);
    }

    @Test void businessProductCapFree10Premium100() {
        var ex = assertThrows(PlanLimitException.class,
            () -> bizSvc(10, false).addProduct(owner, product()));
        assertEquals("BUSINESS_PRODUCT_LIMIT_REACHED", ex.getCode());
        assertNotNull(bizSvc(9, false).addProduct(owner, product()));
        assertNotNull(bizSvc(99, true).addProduct(owner, product()));
        assertThrows(PlanLimitException.class,
            () -> bizSvc(100, true).addProduct(owner, product()));
    }

    @Test void entitlementsSnapshotReportsPhaseELimits() {
        when(subscriptionRepo.findByUserIdOrderByCreatedAtDesc(owner)).thenReturn(List.of());
        when(entitlementRepo.findByUserIdOrderByGrantedAtDesc(owner)).thenReturn(List.of());
        when(portfolioRepo.countByOwnerIdAndDeletedAtIsNull(owner)).thenReturn(1L);
        var snap = new EntitlementService(entitlementRepo, subscriptionRepo, portfolioRepo)
            .snapshot(owner);
        assertEquals("FREE", snap.plan());
        assertEquals(1, snap.limits().portfolios());
        assertEquals(100, snap.limits().aiMonthly());
        assertEquals(5, snap.limits().orgMembers());
        assertEquals(10, snap.limits().businessProducts());
        assertTrue(snap.features().stream()
            .anyMatch(f -> f.key().equals("GIF_POSTS") && !f.enabled()));
        assertTrue(snap.features().stream()
            .anyMatch(f -> f.key().equals("IMAGE_UPLOAD") && !f.enabled()));
    }
}
