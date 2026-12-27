package com.raviranjan.os.config;

import com.raviranjan.os.domain.entity.Template;
import com.raviranjan.os.domain.entity.TemplateVersion;
import com.raviranjan.os.domain.enums.TemplatePricingType;
import com.raviranjan.os.domain.enums.TemplateStatus;
import com.raviranjan.os.repository.TemplateRepository;
import com.raviranjan.os.repository.TemplateVersionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Seeds the Phase 5 template registry for dev/Hibernate-created databases
 * (Flyway is disabled; V12 does the same for manually migrated databases).
 *
 * <p>Idempotent and non-destructive: a template that already exists is
 * left exactly as-is, so super-admin edits (price, status, archive) are
 * never overwritten on restart. Premium templates are seeded PUBLISHED so
 * they appear in the catalogue and can be previewed; selecting/publishing
 * them stays gated until billing/entitlements land in Phase 6.
 */
@Component
public class TemplateSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(TemplateSeeder.class);

    static final String COMPATIBILITY = "Showcase sections v1";

    record Seed(String key, String name, String category, String description,
                TemplatePricingType pricingType, BigDecimal priceAmount, int sortOrder) {}

    static final List<Seed> SEEDS = List.of(
            new Seed("showcase-default", "Showcase Default", "Signature",
                    "The original Shilp Showcase design: a bold, sectioned portfolio "
                            + "with featured projects, experience, skills and contact.",
                    TemplatePricingType.FREE, null, 1),
            new Seed("minimal-developer", "Minimal Developer", "Minimal",
                    "A clean, text-first layout that puts your work and words front "
                            + "and centre with minimal decoration.",
                    TemplatePricingType.FREE, null, 2),
            new Seed("modern-professional", "Modern Professional", "Professional",
                    "A polished corporate layout with clear hierarchy, suited to "
                            + "job applications and client work.",
                    TemplatePricingType.FREE, null, 3),
            new Seed("editorial", "Editorial", "Editorial",
                    "A magazine-inspired layout with large typography and generous "
                            + "whitespace. One-time purchase template.",
                    TemplatePricingType.ONE_TIME, new BigDecimal("499.00"), 4),
            new Seed("technical-engineer", "Technical Engineer", "Technical",
                    "A dense, detail-forward layout for engineers: projects, stack "
                            + "and achievements at a glance. Subscription template.",
                    TemplatePricingType.SUBSCRIPTION, new BigDecimal("199.00"), 5),
            new Seed("oneaios-developer", "OneAIOS Developer", "Developer",
                    "Dark developer panels with numbered mono sections and a "
                            + "terminal motif, inspired by the original OneAIOS portfolio.",
                    TemplatePricingType.FREE, null, 6)
    );

    private final TemplateRepository templateRepository;
    private final TemplateVersionRepository templateVersionRepository;

    public TemplateSeeder(TemplateRepository templateRepository,
                          TemplateVersionRepository templateVersionRepository) {
        this.templateRepository = templateRepository;
        this.templateVersionRepository = templateVersionRepository;
    }

    @Override
    public void run(String... args) {
        try {
            seedTemplates();
        } catch (Exception e) {
            // Never block startup on seeding (same policy as DatabaseSeeder).
            log.warn("[TemplateSeeder] Template seed note: {}", e.getMessage());
        }
    }

    void seedTemplates() {
        for (Seed seed : SEEDS) {
            Template template = templateRepository.findByKey(seed.key()).orElseGet(() -> {
                Template created = new Template();
                created.setKey(seed.key());
                created.setName(seed.name());
                created.setCategory(seed.category());
                created.setDescription(seed.description());
                created.setPreviewImageUrl(null);
                created.setPricingType(seed.pricingType());
                created.setPriceAmount(seed.priceAmount());
                created.setCurrency("INR");
                created.setStatus(TemplateStatus.PUBLISHED);
                created.setVersion(1);
                created.setCompatibility(COMPATIBILITY);
                created.setSortOrder(seed.sortOrder());
                Template saved = templateRepository.save(created);
                log.info("[TemplateSeeder] Seeded template '{}' ({})",
                        saved.getKey(), saved.getPricingType());
                return saved;
            });
            if (!templateVersionRepository.existsByTemplateIdAndVersion(
                    template.getId(), template.getVersion())) {
                TemplateVersion version = new TemplateVersion();
                version.setTemplateId(template.getId());
                version.setVersion(template.getVersion());
                version.setChangelog("Initial release");
                templateVersionRepository.save(version);
            }
        }
    }
}
