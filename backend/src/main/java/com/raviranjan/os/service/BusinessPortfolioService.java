package com.raviranjan.os.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.raviranjan.os.domain.entity.*;
import com.raviranjan.os.domain.enums.InquiryStatus;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationRole;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationVisibility;
import com.raviranjan.os.dto.business.BusinessDtos.*;
import com.raviranjan.os.dto.crm.ContactInquiryRequest;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.PlanLimitException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.*;
import com.raviranjan.os.service.OwnerNotificationService;
import com.raviranjan.os.service.security.ContactValidator;
import com.raviranjan.os.service.security.PublicContactRateLimiter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;

/**
 * Phase 4 Business Portfolio. One per user, fully separate from the
 * developer portfolio. Owner always from JWT. Public page serves only
 * the published snapshot. Enquiries land in the existing dashboard
 * inbox (contact_inquiries, source="BUSINESS", owner = business owner);
 * only sender-provided fields are stored, IP used transiently for
 * rate limiting (5/hour per IP+slug, same limiter as /u contact).
 */
@Service
public class BusinessPortfolioService {
    public static final List<String> SECTION_KEYS = List.of(
        "about", "services", "products", "gallery", "testimonials", "hours", "map", "enquiry");
    private static final Set<String> RESERVED = Set.of("admin","api","dashboard","login","signup","u","b","www","shilp");

    private final BusinessPortfolioRepository businesses;
    private final BusinessServiceItemRepository services;
    private final BusinessProductRepository products;
    private final BusinessGalleryItemRepository gallery;
    private final BusinessTestimonialRepository testimonials;
    private final ContactInquiryRepository inquiries;
    private final ObjectMapper mapper;
    private final ContactValidator validator;
    private final PublicContactRateLimiter rateLimiter;
    private final OwnerNotificationService notifications;
    /** Phase E product cap by owner plan; null in legacy tests = free. */
    private EntitlementService entitlements;
    /** Phase 10 org link/team access; null in legacy unit tests. */
    private OrganizationRepository organizations;
    private OrganizationMemberRepository orgMembers;
    private AnalyticsEventRepository analyticsEvents;

    @Autowired(required = false)
    public void setOrganizations(OrganizationRepository organizations) {
        this.organizations = organizations;
    }
    @Autowired(required = false)
    public void setOrgMembers(OrganizationMemberRepository orgMembers) {
        this.orgMembers = orgMembers;
    }
    @Autowired(required = false)
    public void setAnalyticsEvents(AnalyticsEventRepository analyticsEvents) {
        this.analyticsEvents = analyticsEvents;
    }

    /** Caller access to a business. rank mirrors OrganizationRole;
     *  the business owner outranks every org role. */
    record Access(BusinessPortfolio business, String role, int rank, boolean owner) {
        boolean canEdit() { return owner || rank >= OrganizationRole.EDITOR.rank(); }
        boolean canPublish() { return owner || rank >= OrganizationRole.ADMIN.rank(); }
    }

    @Autowired(required = false)
    public void setEntitlements(EntitlementService entitlements) {
        this.entitlements = entitlements;
    }

    @Autowired
    public BusinessPortfolioService(BusinessPortfolioRepository businesses,
            BusinessServiceItemRepository services, BusinessProductRepository products,
            BusinessGalleryItemRepository gallery, BusinessTestimonialRepository testimonials,
            ContactInquiryRepository inquiries, ObjectMapper mapper,
            ContactValidator validator, PublicContactRateLimiter rateLimiter,
            OwnerNotificationService notifications) {
        this.businesses = businesses; this.services = services; this.products = products;
        this.gallery = gallery; this.testimonials = testimonials; this.inquiries = inquiries;
        this.mapper = mapper; this.validator = validator; this.rateLimiter = rateLimiter;
        this.notifications = notifications;
    }

    // ---- owner CRUD ----
    @Transactional(readOnly = true)
    public Optional<BusinessDto> getOwn(UUID ownerId) {
        return businesses.findByOwnerId(ownerId)
            .map(b -> toDto(b, new Access(b, "OWNER", 99, true)));
    }

    /** Own business plus businesses of organizations the caller belongs to. */
    @Transactional(readOnly = true)
    public List<BusinessSummaryDto> listAccessible(UUID actorId) {
        Map<UUID, BusinessSummaryDto> out = new LinkedHashMap<>();
        businesses.findByOwnerId(actorId).ifPresent(b -> out.put(b.getId(),
            summary(b, new Access(b, "OWNER", 99, true))));
        if (orgMembers != null) {
            List<OrganizationMember> memberships =
                orgMembers.findByUserIdOrderByCreatedAtAsc(actorId);
            if (!memberships.isEmpty()) {
                Map<UUID, OrganizationRole> roleByOrg = new HashMap<>();
                memberships.forEach(m -> roleByOrg.put(m.getOrganizationId(), m.getRole()));
                for (BusinessPortfolio b : businesses
                        .findByOrganizationIdIn(roleByOrg.keySet())) {
                    OrganizationRole role = roleByOrg.get(b.getOrganizationId());
                    if (role != null && !out.containsKey(b.getId()))
                        out.put(b.getId(), summary(b,
                            new Access(b, role.name(), role.rank(), false)));
                }
            }
        }
        return List.copyOf(out.values());
    }

    @Transactional(readOnly = true)
    public BusinessDto getAccessible(UUID actorId, UUID businessId) {
        Access a = requireAccess(actorId, businessId, OrganizationRole.VIEWER.rank());
        return toDto(a.business(), a);
    }

    private BusinessSummaryDto summary(BusinessPortfolio b, Access a) {
        Organization org = orgOf(b);
        return new BusinessSummaryDto(b.getId(), b.getSlug(), b.getName(),
            b.getPublishedAt() != null, b.getOrganizationId(),
            org == null ? null : org.getName(), a.role(), a.canEdit());
    }

    @Transactional
    public BusinessDto create(UUID ownerId, BusinessRequest req) {
        if (businesses.findByOwnerId(ownerId).isPresent())
            throw new BadRequestException("You already have a business portfolio. Edit it instead.");
        BusinessPortfolio b = new BusinessPortfolio();
        b.setOwnerId(ownerId);
        apply(b, req, ownerId);
        return toDto(businesses.save(b), new Access(b, "OWNER", 99, true));
    }

    @Transactional
    public BusinessDto update(UUID ownerId, BusinessRequest req) {
        BusinessPortfolio b = requireOwn(ownerId);
        apply(b, req, b.getOwnerId());
        return toDto(businesses.save(b), new Access(b, "OWNER", 99, true));
    }

    /** Team edit: org EDITOR+ (or the owner). Slug changes need ADMIN+. */
    @Transactional
    public BusinessDto updateAccessible(UUID actorId, UUID businessId, BusinessRequest req) {
        Access a = requireAccess(actorId, businessId, OrganizationRole.EDITOR.rank());
        BusinessPortfolio b = a.business();
        String newSlug = req == null ? null
            : slugify(req.slug() != null && !req.slug().isBlank() ? req.slug()
                : req.name() == null ? "" : req.name());
        if (!a.canPublish() && newSlug != null && !newSlug.equals(b.getSlug()))
            throw new BadRequestException(
                "Only the business owner or an organization admin can change the public URL");
        apply(b, req, b.getOwnerId());
        return toDto(businesses.save(b), a);
    }

    /** Link to an organization. Caller must manage this business AND be
     *  OWNER/ADMIN of the target org. One business per organization. */
    @Transactional
    public BusinessDto linkOrganization(UUID actorId, UUID businessId, UUID organizationId) {
        Access a = requireAccess(actorId, businessId, OrganizationRole.ADMIN.rank());
        if (organizationId == null)
            throw new BadRequestException("organizationId is required");
        if (organizations == null || orgMembers == null)
            throw new BadRequestException("Organizations are unavailable");
        Organization org = organizations.findById(organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        OrganizationMember m = orgMembers
            .findByOrganizationIdAndUserId(organizationId, actorId)
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        if (!m.getRole().atLeast(OrganizationRole.ADMIN))
            throw new BadRequestException(
                "Only an organization owner or admin can link a business to it");
        businesses.findByOrganizationId(organizationId)
            .filter(other -> !other.getId().equals(businessId))
            .ifPresent(other -> { throw new BadRequestException(
                "That organization already has a linked business"); });
        BusinessPortfolio b = a.business();
        b.setOrganizationId(org.getId());
        return toDto(businesses.save(b), a);
    }

    @Transactional
    public BusinessDto unlinkOrganization(UUID actorId, UUID businessId) {
        Access a = requireAccess(actorId, businessId, OrganizationRole.ADMIN.rank());
        BusinessPortfolio b = a.business();
        b.setOrganizationId(null);
        return toDto(businesses.save(b), a);
    }

    @Transactional
    public void delete(UUID ownerId) {
        BusinessPortfolio b = requireOwn(ownerId);
        services.deleteByBusinessId(b.getId()); products.deleteByBusinessId(b.getId());
        gallery.deleteByBusinessId(b.getId()); testimonials.deleteByBusinessId(b.getId());
        businesses.delete(b);
    }

    @Transactional
    public BusinessDto publish(UUID ownerId) {
        BusinessPortfolio b = requireOwn(ownerId);
        return publishBusiness(b, new Access(b, "OWNER", 99, true));
    }

    @Transactional
    public BusinessDto publishAccessible(UUID actorId, UUID businessId) {
        Access a = requireAccess(actorId, businessId, OrganizationRole.ADMIN.rank());
        return publishBusiness(a.business(), a);
    }

    private BusinessDto publishBusiness(BusinessPortfolio b, Access a) {
        try { b.setPublishedSnapshot(mapper.writeValueAsString(snapshotNode(b))); }
        catch (Exception e) { throw new BadRequestException("Could not publish. Try again."); }
        b.setPublishedAt(Instant.now());
        return toDto(businesses.save(b), a);
    }

    @Transactional
    public BusinessDto unpublish(UUID ownerId) {
        BusinessPortfolio b = requireOwn(ownerId);
        b.setPublishedSnapshot(null); b.setPublishedAt(null);
        return toDto(businesses.save(b), new Access(b, "OWNER", 99, true));
    }

    @Transactional
    public BusinessDto unpublishAccessible(UUID actorId, UUID businessId) {
        Access a = requireAccess(actorId, businessId, OrganizationRole.ADMIN.rank());
        BusinessPortfolio b = a.business();
        b.setPublishedSnapshot(null); b.setPublishedAt(null);
        return toDto(businesses.save(b), a);
    }

    // Child CRUD. Owner shortcuts and team (EDITOR+) variants share
    // business-scoped cores; children are always looked up inside the
    // resolved business, so a foreign child id is a plain 404.
    @Transactional public ServiceItem addService(UUID o, ServiceRequest r) {
        return addServiceTo(requireOwn(o), r); }
    @Transactional public ServiceItem addService(UUID actor, UUID businessId, ServiceRequest r) {
        return addServiceTo(requireAccess(actor, businessId,
            OrganizationRole.EDITOR.rank()).business(), r); }
    private ServiceItem addServiceTo(BusinessPortfolio b, ServiceRequest r) {
        BusinessServiceItem e = new BusinessServiceItem();
        e.setBusinessId(b.getId()); e.setOwnerId(b.getOwnerId());
        e.setSortOrder(services.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).size());
        applyService(e, r); return toService(services.save(e)); }
    @Transactional public ServiceItem updateService(UUID o, UUID id, ServiceRequest r) {
        return updateServiceIn(requireOwn(o), id, r); }
    @Transactional public ServiceItem updateService(UUID actor, UUID businessId, UUID id, ServiceRequest r) {
        return updateServiceIn(requireAccess(actor, businessId,
            OrganizationRole.EDITOR.rank()).business(), id, r); }
    private ServiceItem updateServiceIn(BusinessPortfolio b, UUID id, ServiceRequest r) {
        BusinessServiceItem e = services.findByIdAndBusinessId(id, b.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Service not found"));
        applyService(e, r); return toService(services.save(e)); }
    @Transactional public void deleteService(UUID o, UUID id) { deleteServiceIn(requireOwn(o), id); }
    @Transactional public void deleteService(UUID actor, UUID businessId, UUID id) {
        deleteServiceIn(requireAccess(actor, businessId,
            OrganizationRole.EDITOR.rank()).business(), id); }
    private void deleteServiceIn(BusinessPortfolio b, UUID id) {
        services.delete(services.findByIdAndBusinessId(id, b.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Service not found"))); }

    @Transactional public Product addProduct(UUID o, ProductRequest r) {
        return addProductTo(requireOwn(o), r); }
    @Transactional public Product addProduct(UUID actor, UUID businessId, ProductRequest r) {
        return addProductTo(requireAccess(actor, businessId,
            OrganizationRole.EDITOR.rank()).business(), r); }
    private Product addProductTo(BusinessPortfolio b, ProductRequest r) {
        int existing = products.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).size();
        // Cap follows the business owner's plan, not the editor's.
        int limit = entitlements == null
                ? EntitlementService.FREE_BUSINESS_PRODUCT_LIMIT
                : entitlements.businessProductLimit(b.getOwnerId());
        if (existing >= limit)
            throw new PlanLimitException("BUSINESS_PRODUCT_LIMIT_REACHED",
                "You have reached your product limit (" + limit
                + "). Upgrade to Premium for up to "
                + EntitlementService.PREMIUM_BUSINESS_PRODUCT_LIMIT + " products.");
        BusinessProduct e = new BusinessProduct();
        e.setBusinessId(b.getId()); e.setOwnerId(b.getOwnerId());
        e.setSortOrder(existing);
        applyProduct(e, r); return toProduct(products.save(e)); }
    @Transactional public Product updateProduct(UUID o, UUID id, ProductRequest r) {
        return updateProductIn(requireOwn(o), id, r); }
    @Transactional public Product updateProduct(UUID actor, UUID businessId, UUID id, ProductRequest r) {
        return updateProductIn(requireAccess(actor, businessId,
            OrganizationRole.EDITOR.rank()).business(), id, r); }
    private Product updateProductIn(BusinessPortfolio b, UUID id, ProductRequest r) {
        BusinessProduct e = products.findByIdAndBusinessId(id, b.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        applyProduct(e, r); return toProduct(products.save(e)); }
    @Transactional public void deleteProduct(UUID o, UUID id) { deleteProductIn(requireOwn(o), id); }
    @Transactional public void deleteProduct(UUID actor, UUID businessId, UUID id) {
        deleteProductIn(requireAccess(actor, businessId,
            OrganizationRole.EDITOR.rank()).business(), id); }
    private void deleteProductIn(BusinessPortfolio b, UUID id) {
        products.delete(products.findByIdAndBusinessId(id, b.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Product not found"))); }

    @Transactional public GalleryItem addGallery(UUID o, GalleryRequest r) {
        return addGalleryTo(requireOwn(o), r); }
    @Transactional public GalleryItem addGallery(UUID actor, UUID businessId, GalleryRequest r) {
        return addGalleryTo(requireAccess(actor, businessId,
            OrganizationRole.EDITOR.rank()).business(), r); }
    private GalleryItem addGalleryTo(BusinessPortfolio b, GalleryRequest r) {
        BusinessGalleryItem e = new BusinessGalleryItem();
        e.setBusinessId(b.getId()); e.setOwnerId(b.getOwnerId());
        e.setSortOrder(gallery.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).size());
        applyGallery(e, r); return toGallery(gallery.save(e)); }
    @Transactional public GalleryItem updateGallery(UUID o, UUID id, GalleryRequest r) {
        return updateGalleryIn(requireOwn(o), id, r); }
    @Transactional public GalleryItem updateGallery(UUID actor, UUID businessId, UUID id, GalleryRequest r) {
        return updateGalleryIn(requireAccess(actor, businessId,
            OrganizationRole.EDITOR.rank()).business(), id, r); }
    private GalleryItem updateGalleryIn(BusinessPortfolio b, UUID id, GalleryRequest r) {
        BusinessGalleryItem e = gallery.findByIdAndBusinessId(id, b.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Gallery item not found"));
        applyGallery(e, r); return toGallery(gallery.save(e)); }
    @Transactional public void deleteGallery(UUID o, UUID id) { deleteGalleryIn(requireOwn(o), id); }
    @Transactional public void deleteGallery(UUID actor, UUID businessId, UUID id) {
        deleteGalleryIn(requireAccess(actor, businessId,
            OrganizationRole.EDITOR.rank()).business(), id); }
    private void deleteGalleryIn(BusinessPortfolio b, UUID id) {
        gallery.delete(gallery.findByIdAndBusinessId(id, b.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Gallery item not found"))); }

    @Transactional public Testimonial addTestimonial(UUID o, TestimonialRequest r) {
        return addTestimonialTo(requireOwn(o), r); }
    @Transactional public Testimonial addTestimonial(UUID actor, UUID businessId, TestimonialRequest r) {
        return addTestimonialTo(requireAccess(actor, businessId,
            OrganizationRole.EDITOR.rank()).business(), r); }
    private Testimonial addTestimonialTo(BusinessPortfolio b, TestimonialRequest r) {
        BusinessTestimonial e = new BusinessTestimonial();
        e.setBusinessId(b.getId()); e.setOwnerId(b.getOwnerId());
        e.setSortOrder(testimonials.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).size());
        applyTestimonial(e, r); return toTestimonial(testimonials.save(e)); }
    @Transactional public Testimonial updateTestimonial(UUID o, UUID id, TestimonialRequest r) {
        return updateTestimonialIn(requireOwn(o), id, r); }
    @Transactional public Testimonial updateTestimonial(UUID actor, UUID businessId, UUID id, TestimonialRequest r) {
        return updateTestimonialIn(requireAccess(actor, businessId,
            OrganizationRole.EDITOR.rank()).business(), id, r); }
    private Testimonial updateTestimonialIn(BusinessPortfolio b, UUID id, TestimonialRequest r) {
        BusinessTestimonial e = testimonials.findByIdAndBusinessId(id, b.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Testimonial not found"));
        applyTestimonial(e, r); return toTestimonial(testimonials.save(e)); }
    @Transactional public void deleteTestimonial(UUID o, UUID id) { deleteTestimonialIn(requireOwn(o), id); }
    @Transactional public void deleteTestimonial(UUID actor, UUID businessId, UUID id) {
        deleteTestimonialIn(requireAccess(actor, businessId,
            OrganizationRole.EDITOR.rank()).business(), id); }
    private void deleteTestimonialIn(BusinessPortfolio b, UUID id) {
        testimonials.delete(testimonials.findByIdAndBusinessId(id, b.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Testimonial not found"))); }

    /** Reorder one child collection by id list; foreign ids are ignored (404-safe). */
    @Transactional
    public void reorder(UUID ownerId, String kind, List<UUID> ids) {
        reorderIn(requireOwn(ownerId), kind, ids);
    }

    @Transactional
    public void reorder(UUID actorId, UUID businessId, String kind, List<UUID> ids) {
        reorderIn(requireAccess(actorId, businessId,
            OrganizationRole.EDITOR.rank()).business(), kind, ids);
    }

    private void reorderIn(BusinessPortfolio b, String kind, List<UUID> ids) {
        if (ids == null) return;
        switch (kind) {
            case "services" -> reorderList(services.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()), ids,
                BusinessServiceItem::getId, (e, i) -> { e.setSortOrder(i); services.save(e); });
            case "products" -> reorderList(products.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()), ids,
                BusinessProduct::getId, (e, i) -> { e.setSortOrder(i); products.save(e); });
            case "gallery" -> reorderList(gallery.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()), ids,
                BusinessGalleryItem::getId, (e, i) -> { e.setSortOrder(i); gallery.save(e); });
            case "testimonials" -> reorderList(testimonials.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()), ids,
                BusinessTestimonial::getId, (e, i) -> { e.setSortOrder(i); testimonials.save(e); });
            default -> throw new BadRequestException("Unknown collection: " + kind);
        }
    }
    private <T> void reorderList(List<T> all, List<UUID> ids,
            java.util.function.Function<T, UUID> idOf, java.util.function.BiConsumer<T, Integer> set) {
        Map<UUID, T> byId = new HashMap<>();
        all.forEach(e -> byId.put(idOf.apply(e), e));
        int i = 0;
        for (UUID id : ids) { T e = byId.remove(id); if (e != null) set.accept(e, i++); }
        for (T e : all) if (byId.containsKey(idOf.apply(e))) set.accept(e, i++);
    }

    // ---- public ----
    @Transactional(readOnly = true)
    public JsonNode getPublic(String slug) {
        BusinessPortfolio b = businesses.findBySlugIgnoreCase(slug == null ? "" : slug.trim())
            .filter(x -> x.getPublishedAt() != null && x.getPublishedSnapshot() != null)
            .orElseThrow(() -> new ResourceNotFoundException("Business page not found"));
        try { return mapper.readTree(b.getPublishedSnapshot()); }
        catch (Exception e) { throw new ResourceNotFoundException("Business page not found"); }
    }

    @Transactional(readOnly = true)
    public List<SitemapBusinessDto> sitemap() {
        return businesses.findByPublishedAtIsNotNull().stream()
            .map(b -> new SitemapBusinessDto(b.getSlug(), b.getUpdatedAt())).toList();
    }

    @Transactional
    public EnquiryResponse submitEnquiry(String slug, EnquiryRequest req, String clientIp) {
        BusinessPortfolio b = businesses.findBySlugIgnoreCase(slug == null ? "" : slug.trim())
            .filter(x -> x.getPublishedAt() != null)
            .orElseThrow(() -> new ResourceNotFoundException("Business page not found"));
        ContactInquiryRequest legacy = new ContactInquiryRequest();
        legacy.setName(req != null ? req.name() : null);
        legacy.setEmail(req != null ? req.email() : null);
        legacy.setSubject(req != null ? req.subject() : null);
        String msg = req != null && req.message() != null ? req.message() : "";
        if (req != null && req.phone() != null && !req.phone().isBlank())
            msg = msg + "\n\nPhone: " + req.phone().trim();
        legacy.setMessage(msg);
        ContactValidator.ValidatedContactInput v = validator.validateAndNormalize(legacy);
        rateLimiter.checkAndIncrement(clientIp, "b:" + b.getSlug());
        ContactInquiry inq = new ContactInquiry();
        inq.setOwnerId(b.getOwnerId());
        inq.setBusinessId(b.getId());
        inq.setSource("BUSINESS");
        inq.setName(v.normalizedName()); inq.setEmail(v.normalizedEmail());
        inq.setSubject(v.sanitizedSubject()); inq.setMessage(v.originalMessage());
        inq.setStatus(InquiryStatus.NEW);
        inq.setMessageHash(v.messageSha256());
        ContactInquiry saved = inquiries.save(inq);
        if (notifications != null) notifications.notifyOwner(b.getOwnerId(),
            "New business enquiry", "From " + saved.getName() + " via /b/" + b.getSlug(),
            "INFO", "HIGH", "CONTACT", "/dashboard/inbox");
        return new EnquiryResponse(saved.getId(), saved.getStatus().name(), saved.getCreatedAt());
    }

    // ---- Phase 10 enquiry pipeline + analytics ----

    private static final Set<String> PIPELINE_STATUSES =
        Set.of("NEW", "CONTACTED", "CLOSED", "REJECTED");

    /** Enquiries contain sender PII: business owner or org EDITOR+ only. */
    @Transactional(readOnly = true)
    public List<BusinessEnquiryDto> listEnquiries(UUID actorId, UUID businessId,
                                                  String status) {
        Access a = requireAccess(actorId, businessId, OrganizationRole.EDITOR.rank());
        String wanted = status == null || status.isBlank() ? null
            : status.trim().toUpperCase(Locale.ROOT);
        if (wanted != null && !PIPELINE_STATUSES.contains(wanted)
                && Arrays.stream(InquiryStatus.values())
                    .noneMatch(v -> v.name().equals(wanted)))
            throw new BadRequestException("Unknown enquiry status: " + status);
        return businessEnquiries(a.business()).stream()
            .filter(c -> wanted == null || c.getStatus().name().equals(wanted))
            .map(this::toEnquiry).toList();
    }

    @Transactional
    public BusinessEnquiryDto updateEnquiryStatus(UUID actorId, UUID businessId,
                                                  UUID enquiryId,
                                                  EnquiryStatusRequest req) {
        Access a = requireAccess(actorId, businessId, OrganizationRole.EDITOR.rank());
        String wanted = req == null || req.status() == null ? ""
            : req.status().trim().toUpperCase(Locale.ROOT);
        if (!PIPELINE_STATUSES.contains(wanted))
            throw new BadRequestException(
                "Status must be one of NEW, CONTACTED, CLOSED, REJECTED");
        ContactInquiry c = inquiries.findByIdAndDeletedAtIsNull(enquiryId)
            .filter(x -> belongsToBusiness(x, a.business()))
            .orElseThrow(() -> new ResourceNotFoundException("Enquiry not found"));
        c.setStatus(InquiryStatus.valueOf(wanted));
        if (c.getBusinessId() == null) c.setBusinessId(a.business().getId());
        if (req.notes() != null)
            c.setNotes(req.notes().isBlank() ? null : req.notes().trim());
        return toEnquiry(inquiries.save(c));
    }

    private boolean belongsToBusiness(ContactInquiry c, BusinessPortfolio b) {
        return "BUSINESS".equals(c.getSource())
            && (b.getId().equals(c.getBusinessId())
                || (c.getBusinessId() == null && b.getOwnerId().equals(c.getOwnerId())));
    }

    private List<ContactInquiry> businessEnquiries(BusinessPortfolio b) {
        return inquiries.findBusinessEnquiries(b.getId(), b.getOwnerId());
    }

    private BusinessEnquiryDto toEnquiry(ContactInquiry c) {
        return new BusinessEnquiryDto(c.getId(), c.getName(), c.getEmail(),
            c.getSubject(), c.getMessage(), c.getStatus().name(), c.getNotes(),
            c.getCreatedAt(), c.getUpdatedAt());
    }

    /** Aggregate only (no PII): any org member may view. Views are real
     *  Phase 5 beacon rows for /b/{slug}; enquiries are real pipeline rows. */
    @Transactional(readOnly = true)
    public BusinessAnalyticsDto analytics(UUID actorId, UUID businessId, int days) {
        Access a = requireAccess(actorId, businessId, OrganizationRole.VIEWER.rank());
        BusinessPortfolio b = a.business();
        int window = Math.max(1, Math.min(365, days));
        Instant since = Instant.now().minus(java.time.Duration.ofDays(window));
        List<AnalyticsEvent> views = analyticsEvents == null ? List.of()
            : analyticsEvents
                .findByPageSlugAndEventTypeAndCreatedAtGreaterThanEqualOrderByCreatedAtAsc(
                    "/b/" + b.getSlug(), "PAGE_VIEW", since);
        Map<String, Long> byDay = new LinkedHashMap<>();
        java.time.LocalDate first = java.time.LocalDate.now(java.time.ZoneOffset.UTC)
            .minusDays(window - 1L);
        for (int i = 0; i < window; i++) byDay.put(first.plusDays(i).toString(), 0L);
        Map<String, Long> referrers = new HashMap<>();
        for (AnalyticsEvent e : views) {
            String day = java.time.LocalDate.ofInstant(e.getCreatedAt(),
                java.time.ZoneOffset.UTC).toString();
            byDay.computeIfPresent(day, (k, v) -> v + 1);
            if (e.getReferrer() != null && !e.getReferrer().isBlank())
                referrers.merge(e.getReferrer(), 1L, Long::sum);
        }
        List<ContactInquiry> enquiries = businessEnquiries(b).stream()
            .filter(c -> !c.getCreatedAt().isBefore(since)).toList();
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (String st : List.of("NEW", "CONTACTED", "CLOSED", "REJECTED"))
            byStatus.put(st, 0L);
        enquiries.forEach(c -> byStatus.merge(c.getStatus().name(), 1L, Long::sum));
        long totalViews = views.size();
        return new BusinessAnalyticsDto(window, totalViews,
            byDay.entrySet().stream()
                .map(e -> new DayViews(e.getKey(), e.getValue())).toList(),
            referrers.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(5).map(e -> new ReferrerViews(e.getKey(), e.getValue())).toList(),
            enquiries.size(), byStatus,
            totalViews == 0 ? null : (double) enquiries.size() / totalViews,
            services.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).size(),
            products.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).size(),
            b.getPublishedAt() != null);
    }

    /**
     * Tenant isolation: unknown business, unlinked business, non-member,
     * and insufficient role are all the same 404 — nothing leaks.
     */
    Access requireAccess(UUID actorId, UUID businessId, int minRank) {
        BusinessPortfolio b = businessId == null ? null
            : businesses.findById(businessId).orElse(null);
        if (b == null) throw new ResourceNotFoundException("Business not found");
        if (b.getOwnerId().equals(actorId))
            return new Access(b, "OWNER", 99, true);
        if (b.getOrganizationId() == null || orgMembers == null)
            throw new ResourceNotFoundException("Business not found");
        OrganizationMember m = orgMembers
            .findByOrganizationIdAndUserId(b.getOrganizationId(), actorId)
            .orElseThrow(() -> new ResourceNotFoundException("Business not found"));
        if (m.getRole().rank() < minRank)
            throw new ResourceNotFoundException("Business not found");
        return new Access(b, m.getRole().name(), m.getRole().rank(), false);
    }

    private Organization orgOf(BusinessPortfolio b) {
        if (b.getOrganizationId() == null || organizations == null) return null;
        return organizations.findById(b.getOrganizationId()).orElse(null);
    }

    // ---- helpers ----
    private BusinessPortfolio requireOwn(UUID ownerId) {
        return businesses.findByOwnerId(ownerId)
            .orElseThrow(() -> new ResourceNotFoundException("No business portfolio yet"));
    }
    private void apply(BusinessPortfolio b, BusinessRequest req, UUID ownerId) {
        if (req == null || req.name() == null || req.name().isBlank())
            throw new BadRequestException("Business name is required");
        String slug = slugify(req.slug() != null && !req.slug().isBlank() ? req.slug() : req.name());
        if (slug.length() < 3) throw new BadRequestException("Business URL must be at least 3 characters");
        if (RESERVED.contains(slug)) throw new BadRequestException("That business URL is reserved");
        if (businesses.existsBySlugIgnoreCaseAndOwnerIdNot(slug, ownerId))
            throw new BadRequestException("That business URL is already taken");
        b.setName(req.name().trim()); b.setSlug(slug);
        b.setTagline(trim(req.tagline())); b.setAbout(trim(req.about()));
        b.setEmail(trim(req.email())); b.setPhone(trim(req.phone()));
        b.setWhatsapp(digits(req.whatsapp())); b.setAddress(trim(req.address()));
        b.setMapEmbedUrl(safeMapUrl(req.mapEmbedUrl()));
        b.setHoursJson(req.hours() == null ? null : req.hours().toString());
        b.setSectionsJson(writeSections(normalizeSections(req.sections())));
    }
    static String slugify(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "").substring(0, Math.min(120,
                    s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "").length()));
    }
    private String safeMapUrl(String url) {
        String u = trim(url); if (u == null) return null;
        // Only Google Maps embed URLs are iframed; anything else becomes a plain address link client-side.
        if (u.startsWith("https://www.google.com/maps/embed") || u.startsWith("https://maps.google.com/maps"))
            return u;
        throw new BadRequestException("Map embed URL must be a Google Maps embed link");
    }
    private List<SectionConfig> normalizeSections(List<SectionConfig> in) {
        Map<String, Boolean> vis = new LinkedHashMap<>();
        List<String> order = new ArrayList<>();
        if (in != null) for (SectionConfig s : in)
            if (s != null && SECTION_KEYS.contains(s.key()) && !order.contains(s.key())) {
                order.add(s.key()); vis.put(s.key(), s.visible()); }
        for (String k : SECTION_KEYS) if (!order.contains(k)) { order.add(k); vis.put(k, true); }
        return order.stream().map(k -> new SectionConfig(k, vis.getOrDefault(k, true))).toList();
    }
    private String writeSections(List<SectionConfig> s) {
        try { return mapper.writeValueAsString(s); } catch (Exception e) { return null; } }
    private List<SectionConfig> readSections(String json) {
        if (json == null) return normalizeSections(null);
        try { return normalizeSections(Arrays.asList(mapper.readValue(json, SectionConfig[].class))); }
        catch (Exception e) { return normalizeSections(null); } }
    private JsonNode readJson(String json) {
        if (json == null) return null;
        try { return mapper.readTree(json); } catch (Exception e) { return null; } }
    private static String trim(String s) { return s == null || s.isBlank() ? null : s.trim(); }
    private static String digits(String s) {
        if (s == null) return null; String d = s.replaceAll("[^0-9]", "");
        return d.isBlank() ? null : d; }
    private static String require(String s, String label) {
        if (s == null || s.isBlank()) throw new BadRequestException(label + " is required");
        return s.trim(); }
    private static String safeUrl(String s, String label) {
        String u = require(s, label);
        if (!u.startsWith("https://") && !u.startsWith("http://"))
            throw new BadRequestException(label + " must be an http(s) URL");
        return u; }

    private void applyService(BusinessServiceItem e, ServiceRequest r) {
        e.setTitle(require(r.title(), "Service title"));
        e.setDescription(trim(r.description())); e.setPriceText(trim(r.priceText())); }
    private void applyProduct(BusinessProduct e, ProductRequest r) {
        e.setName(require(r.name(), "Product name")); e.setDescription(trim(r.description()));
        if (r.price() != null && r.price().signum() < 0)
            throw new BadRequestException("Price cannot be negative");
        e.setPrice(r.price());
        e.setCurrency(r.currency() == null || r.currency().isBlank() ? "INR" : r.currency().trim().toUpperCase(Locale.ROOT));
        e.setImageUrl(r.imageUrl() == null || r.imageUrl().isBlank() ? null : safeUrl(r.imageUrl(), "Image URL")); }
    private void applyGallery(BusinessGalleryItem e, GalleryRequest r) {
        e.setImageUrl(safeUrl(r.imageUrl(), "Image URL")); e.setCaption(trim(r.caption())); }
    private void applyTestimonial(BusinessTestimonial e, TestimonialRequest r) {
        e.setAuthor(require(r.author(), "Author")); e.setRole(trim(r.role()));
        e.setQuote(require(r.quote(), "Quote"));
        if (r.rating() != null && (r.rating() < 1 || r.rating() > 5))
            throw new BadRequestException("Rating must be 1-5");
        e.setRating(r.rating()); }

    private ServiceItem toService(BusinessServiceItem e) {
        return new ServiceItem(e.getId(), e.getTitle(), e.getDescription(), e.getPriceText(), e.getSortOrder()); }
    private Product toProduct(BusinessProduct e) {
        return new Product(e.getId(), e.getName(), e.getDescription(), e.getPrice(), e.getCurrency(), e.getImageUrl(), e.getSortOrder()); }
    private GalleryItem toGallery(BusinessGalleryItem e) {
        return new GalleryItem(e.getId(), e.getImageUrl(), e.getCaption(), e.getSortOrder()); }
    private Testimonial toTestimonial(BusinessTestimonial e) {
        return new Testimonial(e.getId(), e.getAuthor(), e.getRole(), e.getQuote(), e.getRating(), e.getSortOrder()); }

    private BusinessDto toDto(BusinessPortfolio b) {
        return toDto(b, new Access(b, "OWNER", 99, true));
    }
    private BusinessDto toDto(BusinessPortfolio b, Access a) {
        Organization org = orgOf(b);
        return new BusinessDto(b.getId(), b.getSlug(), b.getName(), b.getTagline(), b.getAbout(),
            b.getEmail(), b.getPhone(), b.getWhatsapp(), b.getAddress(), b.getMapEmbedUrl(),
            readJson(b.getHoursJson()), readSections(b.getSectionsJson()),
            b.getPublishedAt() != null, b.getPublishedAt(),
            services.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).stream().map(this::toService).toList(),
            products.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).stream().map(this::toProduct).toList(),
            gallery.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).stream().map(this::toGallery).toList(),
            testimonials.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).stream().map(this::toTestimonial).toList(),
            b.getOrganizationId(), org == null ? null : org.getName(),
            org == null ? null : org.getSlug(), a.role(), a.canEdit(), a.canPublish());
    }
    private ObjectNode snapshotNode(BusinessPortfolio b) {
        BusinessDto d = toDto(b);
        ObjectNode n = mapper.createObjectNode();
        n.put("slug", d.slug()); n.put("name", d.name());
        put(n, "tagline", d.tagline()); put(n, "about", d.about()); put(n, "email", d.email());
        put(n, "phone", d.phone()); put(n, "whatsapp", d.whatsapp()); put(n, "address", d.address());
        put(n, "mapEmbedUrl", d.mapEmbedUrl());
        if (d.hours() != null) n.set("hours", d.hours());
        n.set("sections", mapper.valueToTree(d.sections()));
        n.set("services", mapper.valueToTree(d.services()));
        n.set("products", mapper.valueToTree(d.products()));
        n.set("gallery", mapper.valueToTree(d.gallery()));
        n.set("testimonials", mapper.valueToTree(d.testimonials()));
        Organization org = orgOf(b);
        if (org != null && org.getVisibility() == OrganizationVisibility.PUBLIC) {
            ObjectNode o = n.putObject("organization");
            o.put("name", org.getName()); o.put("slug", org.getSlug());
        }
        n.put("publishedAt", Instant.now().toString());
        return n;
    }
    private void put(ObjectNode n, String k, String v) { if (v != null) n.put(k, v); }
}
