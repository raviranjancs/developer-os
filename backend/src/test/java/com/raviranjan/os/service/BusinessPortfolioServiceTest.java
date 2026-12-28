package com.raviranjan.os.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.*;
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

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** Phase 4: owner isolation, slug rules, publish snapshot, enquiry inbox. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BusinessPortfolioServiceTest {
    @Mock BusinessPortfolioRepository businesses;
    @Mock BusinessServiceItemRepository services;
    @Mock BusinessProductRepository products;
    @Mock BusinessGalleryItemRepository gallery;
    @Mock BusinessTestimonialRepository testimonials;
    @Mock ContactInquiryRepository inquiries;

    final UUID alice = UUID.randomUUID(), bob = UUID.randomUUID();
    final AtomicReference<BusinessPortfolio> stored = new AtomicReference<>();
    final List<BusinessProduct> productList = new ArrayList<>();
    final AtomicReference<ContactInquiry> savedInquiry = new AtomicReference<>();
    BusinessPortfolioService svc;

    @BeforeEach void setUp() {
        svc = new BusinessPortfolioService(businesses, services, products, gallery,
            testimonials, inquiries, new ObjectMapper(), new ContactValidator(),
            new PublicContactRateLimiter(5), null);
        when(businesses.findByOwnerId(alice)).thenAnswer(i -> Optional.ofNullable(stored.get()));
        when(businesses.findByOwnerId(bob)).thenReturn(Optional.empty());
        when(businesses.save(any())).thenAnswer(i -> { BusinessPortfolio b = i.getArgument(0);
            if (b.getId() == null) b.setId(UUID.randomUUID()); stored.set(b); return b; });
        when(businesses.existsBySlugIgnoreCaseAndOwnerIdNot(any(), any())).thenReturn(false);
        when(businesses.findBySlugIgnoreCase(any())).thenAnswer(i -> Optional.ofNullable(stored.get())
            .filter(b -> b.getSlug().equalsIgnoreCase(i.getArgument(0))));
        when(services.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(any())).thenReturn(List.of());
        when(products.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(any()))
            .thenAnswer(i -> new ArrayList<>(productList));
        when(gallery.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(any())).thenReturn(List.of());
        when(testimonials.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(any())).thenReturn(List.of());
        when(products.save(any())).thenAnswer(i -> { BusinessProduct p = i.getArgument(0);
            if (p.getId() == null) { p.setId(UUID.randomUUID()); productList.add(p); } return p; });
        when(inquiries.save(any())).thenAnswer(i -> { ContactInquiry c = i.getArgument(0);
            c.setId(UUID.randomUUID()); savedInquiry.set(c); return c; });
    }
    private BusinessRequest req(String name) {
        return new BusinessRequest(name, null, "Tag", "About us", null, null,
            "+91 98765 43210", "Addr", null, null,
            List.of(new SectionConfig("products", true), new SectionConfig("about", false))); }

    @Test void createSlugifiesAndOnePerUser() {
        BusinessDto d = svc.create(alice, req("Ravi Digital Studio!"));
        assertEquals("ravi-digital-studio", d.slug());
        assertEquals("919876543210", d.whatsapp());
        assertEquals("products", d.sections().get(0).key());
        assertFalse(d.sections().get(1).visible());
        assertThrows(BadRequestException.class, () -> svc.create(alice, req("Second Biz")));
    }
    @Test void bobCannotTouchAliceBusiness() {
        svc.create(alice, req("Alice Biz"));
        assertTrue(svc.getOwn(bob).isEmpty());
        assertThrows(ResourceNotFoundException.class, () -> svc.update(bob, req("Hijack")));
        assertThrows(ResourceNotFoundException.class, () -> svc.publish(bob));
        assertThrows(ResourceNotFoundException.class,
            () -> svc.addProduct(bob, new ProductRequest("X", null, BigDecimal.TEN, "INR", null)));
    }
    @Test void publicOnlyAfterPublishAndSnapshotFrozen() {
        svc.create(alice, req("Alice Biz"));
        assertThrows(ResourceNotFoundException.class, () -> svc.getPublic("alice-biz"));
        svc.addProduct(alice, new ProductRequest("Widget", "Nice", new BigDecimal("499"), "INR", null));
        svc.publish(alice);
        var pub = svc.getPublic("ALICE-BIZ");
        assertEquals("Alice Biz", pub.get("name").asText());
        assertEquals(499, pub.get("products").get(0).get("price").asInt());
        svc.update(alice, req("Alice Biz Renamed"));
        assertEquals("Alice Biz", svc.getPublic("alice-biz-renamed").get("name").asText());
        svc.unpublish(alice);
        assertThrows(ResourceNotFoundException.class, () -> svc.getPublic("alice-biz-renamed"));
    }
    @Test void enquiryGoesToOwnerInboxLabelledBusiness() {
        svc.create(alice, req("Alice Biz")); svc.publish(alice);
        AtomicReference<ContactInquiry> saved = savedInquiry;
        var r = svc.submitEnquiry("alice-biz",
            new EnquiryRequest("Jane Doe", "jane@example.com", "999", "Quote", "Please send a quote."),
            "1.2.3.4");
        assertEquals("NEW", r.status());
        assertEquals(alice, saved.get().getOwnerId());
        assertEquals("BUSINESS", saved.get().getSource());
        assertTrue(saved.get().getMessage().contains("Phone: 999"));
        assertNull(saved.get().getIpAddress());
    }
    @Test void validationRules() {
        assertThrows(BadRequestException.class, () -> svc.create(alice,
            new BusinessRequest("Biz", "admin", null, null, null, null, null, null, null, null, null)));
        svc.create(alice, req("Alice Biz"));
        assertThrows(BadRequestException.class, () -> svc.addProduct(alice,
            new ProductRequest("X", null, new BigDecimal("-1"), "INR", null)));
        assertThrows(BadRequestException.class, () -> svc.addGallery(alice,
            new GalleryRequest("javascript:alert(1)", null)));
    }
}
