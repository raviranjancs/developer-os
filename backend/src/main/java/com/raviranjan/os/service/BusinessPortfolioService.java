package com.raviranjan.os.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.raviranjan.os.domain.entity.*;
import com.raviranjan.os.domain.enums.InquiryStatus;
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
        return businesses.findByOwnerId(ownerId).map(this::toDto);
    }

    @Transactional
    public BusinessDto create(UUID ownerId, BusinessRequest req) {
        if (businesses.findByOwnerId(ownerId).isPresent())
            throw new BadRequestException("You already have a business portfolio. Edit it instead.");
        BusinessPortfolio b = new BusinessPortfolio();
        b.setOwnerId(ownerId);
        apply(b, req, ownerId);
        return toDto(businesses.save(b));
    }

    @Transactional
    public BusinessDto update(UUID ownerId, BusinessRequest req) {
        BusinessPortfolio b = requireOwn(ownerId);
        apply(b, req, ownerId);
        return toDto(businesses.save(b));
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
        try { b.setPublishedSnapshot(mapper.writeValueAsString(snapshotNode(b))); }
        catch (Exception e) { throw new BadRequestException("Could not publish. Try again."); }
        b.setPublishedAt(Instant.now());
        return toDto(businesses.save(b));
    }

    @Transactional
    public BusinessDto unpublish(UUID ownerId) {
        BusinessPortfolio b = requireOwn(ownerId);
        b.setPublishedSnapshot(null); b.setPublishedAt(null);
        return toDto(businesses.save(b));
    }

    // child CRUD (generic helpers keep owner isolation in one place)
    @Transactional public ServiceItem addService(UUID o, ServiceRequest r) {
        BusinessPortfolio b = requireOwn(o); BusinessServiceItem e = new BusinessServiceItem();
        e.setBusinessId(b.getId()); e.setOwnerId(o);
        e.setSortOrder(services.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).size());
        applyService(e, r); return toService(services.save(e)); }
    @Transactional public ServiceItem updateService(UUID o, UUID id, ServiceRequest r) {
        BusinessServiceItem e = services.findByIdAndOwnerId(id, o)
            .orElseThrow(() -> new ResourceNotFoundException("Service not found"));
        applyService(e, r); return toService(services.save(e)); }
    @Transactional public void deleteService(UUID o, UUID id) {
        services.delete(services.findByIdAndOwnerId(id, o)
            .orElseThrow(() -> new ResourceNotFoundException("Service not found"))); }

    @Transactional public Product addProduct(UUID o, ProductRequest r) {
        BusinessPortfolio b = requireOwn(o);
        int existing = products.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).size();
        int limit = entitlements == null
                ? EntitlementService.FREE_BUSINESS_PRODUCT_LIMIT
                : entitlements.businessProductLimit(o);
        if (existing >= limit)
            throw new PlanLimitException("BUSINESS_PRODUCT_LIMIT_REACHED",
                "You have reached your product limit (" + limit
                + "). Upgrade to Premium for up to "
                + EntitlementService.PREMIUM_BUSINESS_PRODUCT_LIMIT + " products.");
        BusinessProduct e = new BusinessProduct();
        e.setBusinessId(b.getId()); e.setOwnerId(o);
        e.setSortOrder(existing);
        applyProduct(e, r); return toProduct(products.save(e)); }
    @Transactional public Product updateProduct(UUID o, UUID id, ProductRequest r) {
        BusinessProduct e = products.findByIdAndOwnerId(id, o)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        applyProduct(e, r); return toProduct(products.save(e)); }
    @Transactional public void deleteProduct(UUID o, UUID id) {
        products.delete(products.findByIdAndOwnerId(id, o)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found"))); }

    @Transactional public GalleryItem addGallery(UUID o, GalleryRequest r) {
        BusinessPortfolio b = requireOwn(o); BusinessGalleryItem e = new BusinessGalleryItem();
        e.setBusinessId(b.getId()); e.setOwnerId(o);
        e.setSortOrder(gallery.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).size());
        applyGallery(e, r); return toGallery(gallery.save(e)); }
    @Transactional public GalleryItem updateGallery(UUID o, UUID id, GalleryRequest r) {
        BusinessGalleryItem e = gallery.findByIdAndOwnerId(id, o)
            .orElseThrow(() -> new ResourceNotFoundException("Gallery item not found"));
        applyGallery(e, r); return toGallery(gallery.save(e)); }
    @Transactional public void deleteGallery(UUID o, UUID id) {
        gallery.delete(gallery.findByIdAndOwnerId(id, o)
            .orElseThrow(() -> new ResourceNotFoundException("Gallery item not found"))); }

    @Transactional public Testimonial addTestimonial(UUID o, TestimonialRequest r) {
        BusinessPortfolio b = requireOwn(o); BusinessTestimonial e = new BusinessTestimonial();
        e.setBusinessId(b.getId()); e.setOwnerId(o);
        e.setSortOrder(testimonials.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).size());
        applyTestimonial(e, r); return toTestimonial(testimonials.save(e)); }
    @Transactional public Testimonial updateTestimonial(UUID o, UUID id, TestimonialRequest r) {
        BusinessTestimonial e = testimonials.findByIdAndOwnerId(id, o)
            .orElseThrow(() -> new ResourceNotFoundException("Testimonial not found"));
        applyTestimonial(e, r); return toTestimonial(testimonials.save(e)); }
    @Transactional public void deleteTestimonial(UUID o, UUID id) {
        testimonials.delete(testimonials.findByIdAndOwnerId(id, o)
            .orElseThrow(() -> new ResourceNotFoundException("Testimonial not found"))); }

    /** Reorder one child collection by id list; foreign ids are ignored (404-safe). */
    @Transactional
    public void reorder(UUID ownerId, String kind, List<UUID> ids) {
        BusinessPortfolio b = requireOwn(ownerId);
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
        return new BusinessDto(b.getId(), b.getSlug(), b.getName(), b.getTagline(), b.getAbout(),
            b.getEmail(), b.getPhone(), b.getWhatsapp(), b.getAddress(), b.getMapEmbedUrl(),
            readJson(b.getHoursJson()), readSections(b.getSectionsJson()),
            b.getPublishedAt() != null, b.getPublishedAt(),
            services.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).stream().map(this::toService).toList(),
            products.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).stream().map(this::toProduct).toList(),
            gallery.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).stream().map(this::toGallery).toList(),
            testimonials.findByBusinessIdOrderBySortOrderAscCreatedAtAsc(b.getId()).stream().map(this::toTestimonial).toList());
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
        n.put("publishedAt", Instant.now().toString());
        return n;
    }
    private void put(ObjectNode n, String k, String v) { if (v != null) n.put(k, v); }
}
