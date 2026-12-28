package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.common.PageResponse;
import com.raviranjan.os.domain.enums.InquiryStatus;
import com.raviranjan.os.dto.showcase.PortfolioDtos.CreatePortfolioRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.InboxItemDto;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PortfolioDto;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PortfolioListDto;
import com.raviranjan.os.dto.showcase.PortfolioDtos.UpdatePortfolioRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.InboxStatusUpdateRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PortfolioStatusDto;
import com.raviranjan.os.dto.showcase.PublicPortfolioDto;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.PortfolioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Owner publication controls + inbox (Phase 4), sharing the /api/v1/me
 * base path. Owner is derived from the JWT principal only; ROLE_USER is
 * enforced in SecurityConfig. Cross-user ids return 404.
 */
@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "My Portfolio", description = "Publish/unpublish/preview and contact inbox")
public class MePortfolioController {

    private final PortfolioService portfolioService;

    public MePortfolioController(PortfolioService portfolioService) {
        this.portfolioService = portfolioService;
    }

    @GetMapping("/portfolio")
    @Operation(summary = "Own portfolio publication status, template and public URL")
    public ResponseEntity<ApiResponse<PortfolioStatusDto>> getPortfolio(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(portfolioService.getStatus(ownerId(authentication))));
    }

    @PostMapping("/portfolio/publish")
    @Operation(summary = "Publish a snapshot of the current draft to /u/{username}")
    public ResponseEntity<ApiResponse<PortfolioStatusDto>> publish(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Portfolio published",
                portfolioService.publish(ownerId(authentication))));
    }

    @PostMapping("/portfolio/unpublish")
    @Operation(summary = "Unpublish: public page returns 404 until re-published")
    public ResponseEntity<ApiResponse<PortfolioStatusDto>> unpublish(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Portfolio unpublished",
                portfolioService.unpublish(ownerId(authentication))));
    }

    @GetMapping("/portfolio/preview")
    @Operation(summary = "Owner-only draft preview; ?template=key previews any published "
            + "template (incl. premium) without changing selection or the published snapshot")
    public ResponseEntity<ApiResponse<PublicPortfolioDto>> preview(
            @RequestParam(required = false) String template, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                portfolioService.preview(ownerId(authentication), template)));
    }

    // Phase 11: multiple portfolios (premium up to 5, free 1)
    @GetMapping("/portfolios")
    @Operation(summary = "List own portfolios with plan limit")
    public ResponseEntity<ApiResponse<PortfolioListDto>> listPortfolios(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(portfolioService.listPortfolios(ownerId(authentication))));
    }

    @PostMapping("/portfolios")
    @Operation(summary = "Create portfolio (premium; free = 403 PREMIUM_REQUIRED)")
    public ResponseEntity<ApiResponse<PortfolioDto>> createPortfolio(
            @Valid @RequestBody(required = false) CreatePortfolioRequest request,
            Authentication authentication) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(ApiResponse.success("Portfolio created",
                        portfolioService.createPortfolio(ownerId(authentication), request)));
    }

    @GetMapping("/portfolios/{id}")
    public ResponseEntity<ApiResponse<PortfolioDto>> getPortfolio(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                portfolioService.getPortfolio(ownerId(authentication), id)));
    }

    @PutMapping("/portfolios/{id}")
    @Operation(summary = "Update name/slug/template/theme or make default")
    public ResponseEntity<ApiResponse<PortfolioDto>> updatePortfolio(
            @PathVariable UUID id,
            @Valid @RequestBody UpdatePortfolioRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                portfolioService.updatePortfolio(ownerId(authentication), id, request)));
    }

    @DeleteMapping("/portfolios/{id}")
    @Operation(summary = "Delete a non-default portfolio")
    public ResponseEntity<ApiResponse<Void>> deletePortfolio(
            @PathVariable UUID id, Authentication authentication) {
        portfolioService.deletePortfolio(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Portfolio deleted", null));
    }

    @PostMapping("/portfolios/{id}/duplicate")
    public ResponseEntity<ApiResponse<PortfolioDto>> duplicatePortfolio(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(ApiResponse.success("Portfolio duplicated",
                        portfolioService.duplicatePortfolio(ownerId(authentication), id)));
    }

    @GetMapping("/portfolios/{id}/preview")
    @Operation(summary = "Owner-only draft preview of one portfolio's content")
    public ResponseEntity<ApiResponse<PublicPortfolioDto>> previewPortfolio(
            @PathVariable UUID id,
            @RequestParam(required = false) String template, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                portfolioService.previewPortfolio(ownerId(authentication), id, template)));
    }

    @PostMapping("/portfolios/{id}/publish")
    public ResponseEntity<ApiResponse<PortfolioStatusDto>> publishPortfolio(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Portfolio published",
                portfolioService.publishPortfolio(ownerId(authentication), id)));
    }

    @PostMapping("/portfolios/{id}/unpublish")
    public ResponseEntity<ApiResponse<PortfolioStatusDto>> unpublishPortfolio(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Portfolio unpublished",
                portfolioService.unpublishPortfolio(ownerId(authentication), id)));
    }

    @GetMapping("/inbox")
    @Operation(summary = "Own contact inbox, newest first (optional status + source PORTFOLIO/BUSINESS filters)")
    public ResponseEntity<ApiResponse<PageResponse<InboxItemDto>>> inbox(
            @RequestParam(required = false) InquiryStatus status,
            @RequestParam(required = false) String source,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                portfolioService.listInbox(ownerId(authentication), status, source, page, size)));
    }

    @PatchMapping("/inbox/{id}")
    @Operation(summary = "Update an inbox message status/notes (cross-user id = 404)")
    public ResponseEntity<ApiResponse<InboxItemDto>> updateInboxItem(
            @PathVariable UUID id,
            @Valid @RequestBody InboxStatusUpdateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                portfolioService.updateInboxItem(ownerId(authentication), id, request)));
    }

    @DeleteMapping("/inbox/{id}")
    @Operation(summary = "Delete an inbox message (soft delete, cross-user id = 404)")
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> deleteInboxItem(
            @PathVariable UUID id, Authentication authentication) {
        portfolioService.deleteInboxItem(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Inbox message deleted",
                java.util.Map.of("deleted", true)));
    }

    private UUID ownerId(Authentication authentication) {
        if (authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                && !principal.isAdmin()) {
            return principal.getId();
        }
        // SecurityConfig already requires ROLE_USER; this is defence in depth.
        throw new AccessDeniedException("User access required");
    }
}
