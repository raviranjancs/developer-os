package com.raviranjan.os.controller;

import com.raviranjan.os.service.BillingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;

/**
 * Provider webhooks (Phase 6): POST /api/v1/billing/webhooks/{provider}
 * where provider is sandbox|razorpay|stripe.
 *
 * <p>permitAll in SecurityConfig because providers cannot send a JWT —
 * authenticity comes from the provider signature over the RAW body,
 * verified in BillingService before anything is granted. Replays return
 * 200 {@code {status:"duplicate"}} and never grant twice.
 */
@RestController
@RequestMapping("/api/v1/billing/webhooks")
@Tag(name = "Billing Webhooks", description = "Signature-verified payment provider webhooks")
public class BillingWebhookController {

    private final BillingService billingService;

    public BillingWebhookController(BillingService billingService) {
        this.billingService = billingService;
    }

    @PostMapping(value = "/{provider}", consumes = MediaType.ALL_VALUE)
    @Operation(summary = "Receive a provider webhook (raw body, signature-verified)")
    public ResponseEntity<Map<String, String>> webhook(
            @PathVariable String provider,
            @RequestBody(required = false) String rawBody,
            HttpServletRequest request) {
        Map<String, String> headers = new HashMap<>();
        Enumeration<String> names = request.getHeaderNames();
        while (names != null && names.hasMoreElements()) {
            String name = names.nextElement();
            headers.put(name.toLowerCase(), request.getHeader(name));
        }
        BillingService.WebhookResult result =
                billingService.processWebhook(provider, rawBody == null ? "" : rawBody, headers);
        return ResponseEntity.ok(Map.of("status", result.status()));
    }
}
