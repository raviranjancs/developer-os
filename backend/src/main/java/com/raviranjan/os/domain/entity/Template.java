package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import com.raviranjan.os.domain.enums.TemplatePricingType;
import com.raviranjan.os.domain.enums.TemplateStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * One entry in the Showcase template registry (Phase 5).
 *
 * <p>A template is a trusted frontend component identified by {@code key};
 * the registry only stores metadata (name, pricing, status, version).
 * No user- or seller-supplied code is ever stored or executed — adding a
 * template means shipping a component in {@code web/} and registering its
 * key here.
 *
 * <p>The column is {@code template_key} rather than {@code key} to avoid
 * the reserved-ish bare {@code key} column name in PostgreSQL/Hibernate.
 */
@Entity
@Table(name = "templates")
public class Template extends BaseEntity {

    @Column(name = "template_key", nullable = false, unique = true, length = 100)
    private String key;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 100)
    private String category;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "preview_image_url", length = 1000)
    private String previewImageUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_type", nullable = false, length = 20)
    private TemplatePricingType pricingType = TemplatePricingType.FREE;

    /** Null for FREE templates; required (>= 0) for premium ones. */
    @Column(name = "price_amount", precision = 12, scale = 2)
    private BigDecimal priceAmount;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TemplateStatus status = TemplateStatus.DRAFT;

    /** Current published version; bumped on re-publish (see TemplateVersion). */
    @Column(nullable = false)
    private int version = 1;

    /** Free-form compatibility note, e.g. which Showcase sections it renders. */
    @Column(length = 255)
    private String compatibility;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;

    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getPreviewImageUrl() { return previewImageUrl; }
    public void setPreviewImageUrl(String previewImageUrl) { this.previewImageUrl = previewImageUrl; }
    public TemplatePricingType getPricingType() { return pricingType; }
    public void setPricingType(TemplatePricingType pricingType) { this.pricingType = pricingType; }
    public BigDecimal getPriceAmount() { return priceAmount; }
    public void setPriceAmount(BigDecimal priceAmount) { this.priceAmount = priceAmount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public TemplateStatus getStatus() { return status; }
    public void setStatus(TemplateStatus status) { this.status = status; }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public String getCompatibility() { return compatibility; }
    public void setCompatibility(String compatibility) { this.compatibility = compatibility; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
