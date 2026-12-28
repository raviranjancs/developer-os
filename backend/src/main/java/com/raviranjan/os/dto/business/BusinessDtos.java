package com.raviranjan.os.dto.business;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Phase 4 Business Portfolio DTOs. */
public final class BusinessDtos {
    private BusinessDtos() {}

    public record SectionConfig(String key, boolean visible) {}
    public record BusinessRequest(String name, String slug, String tagline, String about,
        String email, String phone, String whatsapp, String address, String mapEmbedUrl,
        JsonNode hours, List<SectionConfig> sections) {}
    public record ServiceItem(UUID id, String title, String description, String priceText, int sortOrder) {}
    public record ServiceRequest(String title, String description, String priceText) {}
    public record Product(UUID id, String name, String description, BigDecimal price,
        String currency, String imageUrl, int sortOrder) {}
    public record ProductRequest(String name, String description, BigDecimal price,
        String currency, String imageUrl) {}
    public record GalleryItem(UUID id, String imageUrl, String caption, int sortOrder) {}
    public record GalleryRequest(String imageUrl, String caption) {}
    public record Testimonial(UUID id, String author, String role, String quote, Integer rating, int sortOrder) {}
    public record TestimonialRequest(String author, String role, String quote, Integer rating) {}
    public record BusinessDto(UUID id, String slug, String name, String tagline, String about,
        String email, String phone, String whatsapp, String address, String mapEmbedUrl,
        JsonNode hours, List<SectionConfig> sections, boolean published, Instant publishedAt,
        List<ServiceItem> services, List<Product> products, List<GalleryItem> gallery,
        List<Testimonial> testimonials) {}
    public record EnquiryRequest(String name, String email, String phone, String subject, String message) {}
    public record EnquiryResponse(UUID id, String status, Instant createdAt) {}
    public record SitemapBusinessDto(String slug, Instant updatedAt) {}
}
