package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.billing.BillingDtos.AdminEntitlementDto;
import com.raviranjan.os.dto.billing.BillingDtos.AdminSubscriptionDto;
import com.raviranjan.os.dto.billing.BillingDtos.AdminTransactionDto;
import com.raviranjan.os.dto.billing.BillingDtos.CouponDto;
import com.raviranjan.os.dto.billing.BillingDtos.CouponRequest;
import com.raviranjan.os.dto.billing.BillingDtos.GrantEntitlementRequest;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.BillingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Super-admin billing (Phase 6): transactions/subscriptions/
 * entitlements, manual entitlement grant/revoke, coupon CRUD.
 * SUPER_ADMIN only (SecurityConfig matcher + re-check here, same
 * pattern as SuperAdminTemplateController). Every mutation is
 * audit-logged in the service. DTOs never expose secrets/raw payloads.
 */
@RestController
@RequestMapping("/api/v1/super-admin/billing")
@Tag(name = "Super Admin Billing", description = "Billing management (SUPER_ADMIN)")
public class SuperAdminBillingController {

    private final BillingService billingService;

    public SuperAdminBillingController(BillingService billingService) {
        this.billingService = billingService;
    }

    @GetMapping("/transactions")
    @Operation(summary = "Recent transactions (latest 100)")
    public ResponseEntity<ApiResponse<List<AdminTransactionDto>>> transactions(
            Authentication authentication) {
        requireSuperAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.success(billingService.adminTransactions()));
    }

    @GetMapping("/subscriptions")
    @Operation(summary = "Recent subscriptions (latest 100)")
    public ResponseEntity<ApiResponse<List<AdminSubscriptionDto>>> subscriptions(
            Authentication authentication) {
        requireSuperAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.success(billingService.adminSubscriptions()));
    }

    @GetMapping("/entitlements")
    @Operation(summary = "Recent entitlements (latest 100)")
    public ResponseEntity<ApiResponse<List<AdminEntitlementDto>>> entitlements(
            Authentication authentication) {
        requireSuperAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.success(billingService.adminEntitlements()));
    }

    @PostMapping("/entitlements/grant")
    @Operation(summary = "Grant a template entitlement manually (audited)")
    public ResponseEntity<ApiResponse<AdminEntitlementDto>> grant(
            @RequestBody GrantEntitlementRequest request, Authentication authentication) {
        String principal = requireSuperAdmin(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Entitlement granted", billingService.grantEntitlement(principal, request)));
    }

    @PostMapping("/entitlements/{id}/revoke")
    @Operation(summary = "Revoke an entitlement (audited)")
    public ResponseEntity<ApiResponse<AdminEntitlementDto>> revoke(
            @PathVariable UUID id, Authentication authentication) {
        String principal = requireSuperAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.success("Entitlement revoked",
                billingService.revokeEntitlement(principal, id)));
    }

    @GetMapping("/coupons")
    @Operation(summary = "All coupons")
    public ResponseEntity<ApiResponse<List<CouponDto>>> coupons(Authentication authentication) {
        requireSuperAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.success(billingService.adminCoupons()));
    }

    @PostMapping("/coupons")
    @Operation(summary = "Create a coupon (exactly one of percentOff/amountOffMinor)")
    public ResponseEntity<ApiResponse<CouponDto>> createCoupon(
            @RequestBody CouponRequest request, Authentication authentication) {
        String principal = requireSuperAdmin(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Coupon created", billingService.createCoupon(principal, request)));
    }

    @PutMapping("/coupons/{id}")
    @Operation(summary = "Update a coupon (code immutable; null fields keep current values)")
    public ResponseEntity<ApiResponse<CouponDto>> updateCoupon(
            @PathVariable UUID id, @RequestBody CouponRequest request,
            Authentication authentication) {
        String principal = requireSuperAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.success("Coupon updated",
                billingService.updateCoupon(principal, id, request)));
    }

    @DeleteMapping("/coupons/{id}")
    @Operation(summary = "Deactivate a coupon (soft delete; history preserved)")
    public ResponseEntity<ApiResponse<CouponDto>> deleteCoupon(
            @PathVariable UUID id, Authentication authentication) {
        String principal = requireSuperAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.success("Coupon deactivated",
                billingService.deleteCoupon(principal, id)));
    }

    private String requireSuperAdmin(Authentication authentication) {
        if (authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                && principal.isAdmin()
                && principal.getAuthorities().stream()
                        .anyMatch(a -> "ROLE_SUPER_ADMIN".equals(a.getAuthority()))) {
            return principal.getUsername();
        }
        throw new AccessDeniedException("Super-admin access required");
    }
}
