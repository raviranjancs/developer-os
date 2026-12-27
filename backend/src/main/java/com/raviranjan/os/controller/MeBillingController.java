package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.billing.BillingDtos.BillingOverviewDto;
import com.raviranjan.os.dto.billing.BillingDtos.CheckoutRequest;
import com.raviranjan.os.dto.billing.BillingDtos.CheckoutResponse;
import com.raviranjan.os.dto.billing.BillingDtos.SimulateRequest;
import com.raviranjan.os.dto.billing.BillingDtos.SubscriptionDto;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.BillingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Owner billing (Phase 6). Owner comes from the JWT principal only;
 * ROLE_USER is enforced in SecurityConfig (/api/v1/me/**). Checkout
 * never grants anything — entitlements arrive via verified webhooks
 * (or the sandbox simulate endpoint in dev/test).
 */
@RestController
@RequestMapping("/api/v1/me/billing")
@Tag(name = "My Billing", description = "Own checkout, entitlements and subscription")
public class MeBillingController {

    private final BillingService billingService;

    public MeBillingController(BillingService billingService) {
        this.billingService = billingService;
    }

    @GetMapping
    @Operation(summary = "Billing overview: provider state, entitlements, subscription, recent transactions")
    public ResponseEntity<ApiResponse<BillingOverviewDto>> overview(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                billingService.overview(owner(authentication).getId())));
    }

    @PostMapping("/checkout")
    @Operation(summary = "Start checkout for a templateKey (one-time/subscription) or planKey; price is server-side, 503 when payments unconfigured")
    public ResponseEntity<ApiResponse<CheckoutResponse>> checkout(
            @RequestBody CheckoutRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            Authentication authentication) {
        UserPrincipal principal = owner(authentication);
        return ResponseEntity.ok(ApiResponse.success("Checkout created",
                billingService.checkout(principal.getId(), principal.getEmail(),
                        request, idempotencyKey)));
    }

    @PostMapping("/subscription/cancel")
    @Operation(summary = "Cancel own subscription at period end (access continues until then)")
    public ResponseEntity<ApiResponse<SubscriptionDto>> cancelSubscription(
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Subscription will cancel at period end",
                billingService.cancelSubscription(owner(authentication).getId())));
    }

    @PostMapping("/sandbox/simulate")
    @Operation(summary = "SANDBOX ONLY (dev/test): simulate a successful verified webhook for own transaction; 404 otherwise")
    public ResponseEntity<ApiResponse<BillingOverviewDto>> simulate(
            @RequestBody SimulateRequest request, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Sandbox payment simulated",
                billingService.simulateSandboxPayment(owner(authentication).getId(),
                        request != null ? request.transactionId() : null)));
    }

    private UserPrincipal owner(Authentication authentication) {
        if (authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                && !principal.isAdmin()) {
            return principal;
        }
        throw new AccessDeniedException("User access required");
    }
}
