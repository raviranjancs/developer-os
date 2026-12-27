package com.raviranjan.os.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.service.billing.BillingProviderRegistry;
import com.raviranjan.os.service.billing.PaymentProvider;
import com.raviranjan.os.service.billing.RazorpayProvider;
import com.raviranjan.os.service.billing.SandboxProvider;
import com.raviranjan.os.service.billing.StripeProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Billing provider selection (Phase 6).
 *
 * <p>SHILP_BILLING_PROVIDER=sandbox|razorpay|stripe picks explicitly.
 * Unset: sandbox when allowed (dev/test profile or
 * SHILP_BILLING_SANDBOX=true), otherwise no provider — checkout then
 * returns 503 PAYMENTS_NOT_CONFIGURED and never fakes success. The
 * sandbox is refused outright when the prod profile is active.
 * Secret values are never logged.
 */
@Configuration
public class BillingConfig {

    private static final Logger log = LoggerFactory.getLogger(BillingConfig.class);

    @Bean
    public BillingProviderRegistry billingProviderRegistry(
            Environment environment,
            ObjectMapper objectMapper,
            @Value("${app.billing.provider:}") String providerSetting,
            @Value("${app.billing.sandbox:false}") boolean sandboxFlag,
            @Value("${app.billing.sandbox-secret:}") String sandboxSecret,
            @Value("${app.billing.razorpay.key-id:}") String razorpayKeyId,
            @Value("${app.billing.razorpay.key-secret:}") String razorpayKeySecret,
            @Value("${app.billing.razorpay.webhook-secret:}") String razorpayWebhookSecret,
            @Value("${app.billing.razorpay.plan-id-pro:}") String razorpayPlanIdPro,
            @Value("${app.billing.stripe.secret-key:}") String stripeSecretKey,
            @Value("${app.billing.stripe.webhook-secret:}") String stripeWebhookSecret,
            @Value("${app.billing.stripe.price-id-pro:}") String stripePriceIdPro,
            @Value("${app.web.base-url:http://localhost:3000}") String webBaseUrl) {
        List<String> profiles = Arrays.asList(environment.getActiveProfiles());
        boolean sandboxAllowed = SandboxProvider.isAllowed(profiles, sandboxFlag);
        if (sandboxFlag && profiles.contains("prod")) {
            log.error("[billing] SHILP_BILLING_SANDBOX=true ignored: sandbox billing "
                    + "is refused in the prod profile");
        }

        Map<String, PaymentProvider> byKey = new LinkedHashMap<>();
        byKey.put(SandboxProvider.KEY,
                new SandboxProvider(sandboxAllowed, sandboxSecret, objectMapper));
        byKey.put(RazorpayProvider.KEY, new RazorpayProvider(
                razorpayKeyId, razorpayKeySecret, razorpayWebhookSecret,
                razorpayPlanIdPro, objectMapper));
        byKey.put(StripeProvider.KEY, new StripeProvider(
                stripeSecretKey, stripeWebhookSecret, stripePriceIdPro,
                webBaseUrl, objectMapper));

        PaymentProvider selected = select(providerSetting, sandboxAllowed, byKey);
        if (selected == null) {
            log.warn("[billing] No payment provider configured: checkout returns "
                    + "503 PAYMENTS_NOT_CONFIGURED (set SHILP_BILLING_PROVIDER + keys)");
        } else if (!selected.isConfigured()) {
            log.warn("[billing] Provider '{}' selected but not configured "
                    + "(missing keys): checkout returns 503 PAYMENTS_NOT_CONFIGURED",
                    selected.providerKey());
        } else if (selected.isSandbox()) {
            log.warn("[billing] SANDBOX billing active: no real payments; "
                    + "simulate endpoint enabled (dev/test only)");
        } else {
            log.info("[billing] Payment provider '{}' active", selected.providerKey());
        }
        return new BillingProviderRegistry(selected, byKey);
    }

    /** Selection logic, extracted for tests. */
    static PaymentProvider select(String providerSetting, boolean sandboxAllowed,
                                  Map<String, PaymentProvider> byKey) {
        String setting = providerSetting == null ? "" : providerSetting.trim().toLowerCase();
        if (!setting.isEmpty()) {
            PaymentProvider provider = byKey.get(setting);
            if (provider == null) {
                log.error("[billing] Unknown SHILP_BILLING_PROVIDER '{}': "
                        + "payments disabled", setting);
                return null;
            }
            if (provider.isSandbox() && !sandboxAllowed) {
                log.error("[billing] SHILP_BILLING_PROVIDER=sandbox refused here "
                        + "(prod profile or sandbox not enabled): payments disabled");
                return null;
            }
            return provider;
        }
        return sandboxAllowed ? byKey.get(SandboxProvider.KEY) : null;
    }
}
