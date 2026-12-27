package com.raviranjan.os.config;

import com.raviranjan.os.domain.entity.SubscriptionPlan;
import com.raviranjan.os.domain.enums.BillingEnums.PlanInterval;
import com.raviranjan.os.repository.SubscriptionPlanRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * Seeds the pro-monthly plan (₹199/mo = 19900 paise) for
 * Hibernate-created databases; V13 does the same for manually migrated
 * ones. Idempotent and non-destructive, like TemplateSeeder.
 */
@Component
public class BillingPlanSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(BillingPlanSeeder.class);

    private final SubscriptionPlanRepository planRepository;

    public BillingPlanSeeder(SubscriptionPlanRepository planRepository) {
        this.planRepository = planRepository;
    }

    @Override
    public void run(String... args) {
        try {
            seedPlan();
        } catch (Exception e) {
            log.warn("[BillingPlanSeeder] Plan seed note: {}", e.getMessage());
        }
    }

    void seedPlan() {
        if (planRepository.existsByPlanKey(SubscriptionPlan.PRO_MONTHLY)) {
            return;
        }
        SubscriptionPlan plan = new SubscriptionPlan();
        plan.setPlanKey(SubscriptionPlan.PRO_MONTHLY);
        plan.setName("Pro Monthly");
        plan.setAmountMinor(19900L);
        plan.setCurrency("INR");
        plan.setInterval(PlanInterval.MONTH);
        plan.setActive(true);
        planRepository.save(plan);
        log.info("[BillingPlanSeeder] Seeded plan '{}'", SubscriptionPlan.PRO_MONTHLY);
    }
}
