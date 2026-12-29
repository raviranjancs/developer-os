package com.raviranjan.os.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.*;
import com.raviranjan.os.domain.enums.InquiryStatus;
import com.raviranjan.os.domain.enums.OrganizationEnums.*;
import com.raviranjan.os.dto.business.BusinessDtos.*;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.*;
import com.raviranjan.os.service.security.ContactValidator;
import com.raviranjan.os.service.security.PublicContactRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** Phase 10: org link, team roles, tenant isolation, pipeline, analytics. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BusinessPhase10Test {
    @Mock BusinessPortfolioRepository businesses;
    @Mock BusinessServiceItemRepository services;
    @Mock BusinessProductRepository products;
    @Mock BusinessGalleryItemRepository gallery;
    @Mock BusinessTestimonialRepository testimonials;
    @Mock ContactInquiryRepository inquiries;
    @Mock OrganizationRepository organizations;
    @Mock OrganizationMemberRepository orgMembers;
    @Mock AnalyticsEventRepository analyticsEvents;

    final UUID owner = UUID.randomUUID(), admin = UUID.randomUUID(),
        editor = UUID.randomUUID(), viewer = UUID.randomUUID(),
        outsider = UUID.randomUUID(), orgId = UUID.randomUUID();
    final AtomicReference<BusinessPortfolio> stored = new AtomicReference<>();
    final List<BusinessServiceItem> serviceList = new ArrayList<>();
    final List<ContactInquiry> enquiryList = new ArrayList<>();
    BusinessPortfolioService svc;
    UUID businessId;

    private OrganizationMember member(UUID user, OrganizationRole role) {
        OrganizationMember m = new OrganizationMember();
        m.setOrganizationId(orgId); m.setUserId(user); m.setRole(role);
        return m;
    }

    @BeforeEach void setUp() {
        svc = new BusinessPortfolioService(businesses, services, products, gallery,
            testimonials, inquiries, new ObjectMapper(), new ContactValidator(),
            new PublicContactRateLimiter(5), null);
        svc.setOrganizations(organizations);
        svc.setOrgMembers(orgMembers);
        svc.setAnalyticsEvents(analyticsEvents);

        Organization org = new Organization();
        org.setId(orgId); org.setSlug("acme"); org.setName("Acme");
        org.setVisibility(OrganizationVisibility.PUBLIC);
        when(organizations.findById(orgId)).thenReturn(Optional.of(org));
        when(orgMembers.findByOrganizationIdAndUserId(orgId, owner))
            .thenReturn(Optional.of(member(owner, OrganizationRole.OWNER)));
        when(orgMembers.findByOrganizationIdAndUserId(orgId, admin))
            .thenReturn(Optional.of(member(admin, OrganizationRole.ADMIN)));
        when(orgMembers.findByOrganizationIdAndUserId(orgId, editor))
            .thenReturn(Optional.of(member(editor, OrganizationRole.EDITOR)));
        when(orgMembers.findByOrganizationIdAndUserId(orgId, viewer))
            .thenReturn(Optional.of(member(viewer, OrganizationRole.VIEWER)));
        when(orgMembers.findByOrganizationIdAndUserId(orgId, outsider))
            .thenReturn(Optional.empty());

        when(businesses.findByOwnerId(owner)).thenAnswer(i -> Optional.ofNullable(stored.get()));
        when(businesses.findById(any())).thenAnswer(i -> Optional.ofNullable(stored.get())
            .filter(b -> b.getId().equals(i.getArgument(0))));
        when(businesses.save(any())).thenAnswer(i -> {
            BusinessPortfolio b = i.getArgument(0);
            if (b.getId() == null) b.setId(UUID.randomUUID());
            stored.set(b); return b; });
        when(businesses.existsBySlugIgnoreCaseAndOwnerIdNot(any(), any())).thenReturn(false);
        when(businesses.findByOrganizationId(orgId)).thenAnswer(i ->
            Optional.ofNullable(stored.get())
                .filter(b -> orgId.equals(b.getOrganizationId())));
        when(services.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(any()))
            .thenAnswer(i -> new ArrayList<>(serviceList));
        when(services.save(any())).thenAnswer(i -> {
            BusinessServiceItem e = i.getArgument(0);
            if (e.getId() == null) { e.setId(UUID.randomUUID()); serviceList.add(e); }
            return e; });
        when(products.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(any()))
            .thenReturn(List.of());
        when(gallery.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(any()))
            .thenReturn(List.of());
        when(testimonials.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(any()))
            .thenReturn(List.of());
        when(inquiries.findBusinessEnquiries(any(), any()))
            .thenAnswer(i -> new ArrayList<>(enquiryList));
        when(inquiries.findByIdAndDeletedAtIsNull(any())).thenAnswer(i ->
            enquiryList.stream().filter(c -> c.getId().equals(i.getArgument(0)))
                .findFirst());
        when(inquiries.save(any())).thenAnswer(i -> i.getArgument(0));

        BusinessDto d = svc.create(owner, new BusinessRequest("Acme Studio", null,
            "Tag", "About", null, null, null, null, null, null, null));
        businessId = d.id();
    }

    @Test void linkRequiresOrgAdminAndOneBusinessPerOrg() {
        // Outsider cannot even see the business.
        assertThrows(ResourceNotFoundException.class,
            () -> svc.linkOrganization(outsider, businessId, orgId));
        // Editor is not business manager before linking.
        assertThrows(ResourceNotFoundException.class,
            () -> svc.linkOrganization(editor, businessId, orgId));
        BusinessDto linked = svc.linkOrganization(owner, businessId, orgId);
        assertEquals(orgId, linked.organizationId());
        assertEquals("Acme", linked.organizationName());
        assertEquals("OWNER", linked.accessRole());
    }

    @Test void teamRolesEditPublishAndIsolation() {
        svc.linkOrganization(owner, businessId, orgId);
        // Viewer: read-only.
        BusinessDto seen = svc.getAccessible(viewer, businessId);
        assertEquals("VIEWER", seen.accessRole());
        assertFalse(seen.canEdit());
        assertThrows(ResourceNotFoundException.class, () -> svc.updateAccessible(
            viewer, businessId, new BusinessRequest("Hijack", "acme-studio",
                null, null, null, null, null, null, null, null, null)));
        assertThrows(ResourceNotFoundException.class,
            () -> svc.addService(viewer, businessId, new ServiceRequest("X", null, null)));
        // Editor: edits content + children, cannot publish or change slug.
        svc.addService(editor, businessId, new ServiceRequest("Design", null, "From 999"));
        assertEquals(owner, serviceList.get(0).getOwnerId());
        assertThrows(ResourceNotFoundException.class,
            () -> svc.publishAccessible(editor, businessId));
        assertThrows(BadRequestException.class, () -> svc.updateAccessible(
            editor, businessId, new BusinessRequest("Acme Studio", "new-slug",
                null, null, null, null, null, null, null, null, null)));
        // Admin publishes; snapshot carries public org.
        BusinessDto pub = svc.publishAccessible(admin, businessId);
        assertTrue(pub.published());
        assertTrue(stored.get().getPublishedSnapshot().contains("\"organization\""));
        // Outsider: everything 404, indistinguishable from missing.
        assertThrows(ResourceNotFoundException.class,
            () -> svc.getAccessible(outsider, businessId));
        assertThrows(ResourceNotFoundException.class,
            () -> svc.listEnquiries(outsider, businessId, null));
        assertThrows(ResourceNotFoundException.class,
            () -> svc.analytics(outsider, businessId, 30));
        assertThrows(ResourceNotFoundException.class,
            () -> svc.getAccessible(owner, UUID.randomUUID()));
    }

    @Test void enquiryPipelineEditorOnlyAndStatusValidation() {
        svc.linkOrganization(owner, businessId, orgId);
        ContactInquiry c = new ContactInquiry();
        c.setId(UUID.randomUUID()); c.setOwnerId(owner); c.setBusinessId(businessId);
        c.setSource("BUSINESS"); c.setName("Jane"); c.setEmail("jane@example.com");
        c.setMessage("Quote please"); c.setStatus(InquiryStatus.NEW);
        enquiryList.add(c);
        // Viewer cannot see sender PII.
        assertThrows(ResourceNotFoundException.class,
            () -> svc.listEnquiries(viewer, businessId, null));
        assertEquals(1, svc.listEnquiries(editor, businessId, "NEW").size());
        var updated = svc.updateEnquiryStatus(editor, businessId, c.getId(),
            new EnquiryStatusRequest("contacted", "Called her"));
        assertEquals("CONTACTED", updated.status());
        assertEquals("Called her", updated.notes());
        var closed = svc.updateEnquiryStatus(admin, businessId, c.getId(),
            new EnquiryStatusRequest("CLOSED", null));
        assertEquals("CLOSED", closed.status());
        assertThrows(BadRequestException.class, () -> svc.updateEnquiryStatus(
            editor, businessId, c.getId(), new EnquiryStatusRequest("INTERVIEW", null)));
        // Enquiry of another business is 404.
        ContactInquiry foreign = new ContactInquiry();
        foreign.setId(UUID.randomUUID()); foreign.setOwnerId(outsider);
        foreign.setBusinessId(UUID.randomUUID()); foreign.setSource("BUSINESS");
        foreign.setName("X"); foreign.setEmail("x@example.com"); foreign.setMessage("hi");
        enquiryList.add(foreign);
        assertThrows(ResourceNotFoundException.class, () -> svc.updateEnquiryStatus(
            editor, businessId, foreign.getId(), new EnquiryStatusRequest("CLOSED", null)));
    }

    @Test void analyticsFromRealBeaconAndEnquiryRows() {
        svc.linkOrganization(owner, businessId, orgId);
        AnalyticsEvent v1 = new AnalyticsEvent();
        v1.setEventType("PAGE_VIEW"); v1.setPageSlug("/b/acme-studio");
        v1.setReferrer("https://google.com/"); v1.setCreatedAt(Instant.now());
        AnalyticsEvent v2 = new AnalyticsEvent();
        v2.setEventType("PAGE_VIEW"); v2.setPageSlug("/b/acme-studio");
        v2.setCreatedAt(Instant.now());
        when(analyticsEvents
            .findByPageSlugAndEventTypeAndCreatedAtGreaterThanEqualOrderByCreatedAtAsc(
                any(), any(), any())).thenReturn(List.of(v1, v2));
        ContactInquiry c = new ContactInquiry();
        c.setId(UUID.randomUUID()); c.setOwnerId(owner); c.setBusinessId(businessId);
        c.setSource("BUSINESS"); c.setName("Jane"); c.setEmail("jane@example.com");
        c.setMessage("hi"); c.setStatus(InquiryStatus.NEW);
        enquiryList.add(c);
        var a = svc.analytics(viewer, businessId, 30);
        assertEquals(2, a.totalViews());
        assertEquals(30, a.series().size());
        assertEquals(1, a.enquiriesInWindow());
        assertEquals(1L, a.enquiriesByStatus().get("NEW"));
        assertEquals(0.5, a.conversionRate());
        assertEquals("https://google.com/", a.topReferrers().get(0).referrer());
    }
}
