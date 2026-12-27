package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Template;
import com.raviranjan.os.domain.enums.TemplatePricingType;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Phase 5 default entitlement rule: FREE templates are entitled for
 * everyone; premium templates are entitled for nobody yet, because there
 * is no billing/entitlements table until Phase 6. Premium templates can
 * still be previewed with the owner's own draft data.
 */
@Service
public class DefaultTemplateEntitlementService implements TemplateEntitlementService {

    @Override
    public boolean isEntitled(UUID userId, Template template) {
        return template != null && template.getPricingType() == TemplatePricingType.FREE;
    }
}
