package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PublicContactRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PublicContactResponse;
import com.raviranjan.os.dto.showcase.PortfolioDtos.SitemapUsernameDto;
import com.raviranjan.os.dto.showcase.PublicPortfolioDto;
import com.raviranjan.os.security.ClientIpResolver;
import com.raviranjan.os.dto.integration.IntegrationStatsDtos.PublicActivityResponse;
import com.raviranjan.os.service.IntegrationStatsService;
import com.raviranjan.os.service.PortfolioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Public Showcase API (Phase 4, no auth): published snapshots only.
 * Unknown, unpublished, suspended and deleted usernames are all 404.
 */
@RestController
@RequestMapping("/api/v1/public")
@Tag(name = "Public Portfolio", description = "Published /u/{username} snapshots and contact")
public class PublicPortfolioController {

    private final PortfolioService portfolioService;
    private final IntegrationStatsService integrationStatsService;
    private final ClientIpResolver clientIpResolver;

    public PublicPortfolioController(PortfolioService portfolioService,
                                     IntegrationStatsService integrationStatsService,
                                     ClientIpResolver clientIpResolver) {
        this.portfolioService = portfolioService;
        this.integrationStatsService = integrationStatsService;
        this.clientIpResolver = clientIpResolver;
    }

    @GetMapping("/u/{username}")
    @Operation(summary = "Published portfolio snapshot for a username (case-insensitive)")
    public ResponseEntity<ApiResponse<PublicPortfolioDto>> getPublicPortfolio(
            @PathVariable String username, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(portfolioService.getPublic(
                username,
                clientIpResolver.resolveClientIp(request),
                request.getHeader("Referer"))));
    }

    @GetMapping("/u/{username}/activity")
    @Operation(summary = "Public coding-platform activity (GitHub/LeetCode/GFG) "
            + "for a published portfolio; absent provider = not connected or unavailable")
    public ResponseEntity<ApiResponse<PublicActivityResponse>> getPublicActivity(
            @PathVariable String username) {
        return ResponseEntity.ok(ApiResponse.success(
                integrationStatsService.publicActivity(username)));
    }

    @GetMapping("/u/{username}/{slug}")
    @Operation(summary = "Published additional portfolio snapshot /u/{username}/{slug}")
    public ResponseEntity<ApiResponse<PublicPortfolioDto>> getPublicPortfolioBySlug(
            @PathVariable String username, @PathVariable String slug,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(portfolioService.getPublic(
                username, slug,
                clientIpResolver.resolveClientIp(request),
                request.getHeader("Referer"))));
    }

    @PostMapping("/u/{username}/{slug}/contact")
    @Operation(summary = "Contact via an additional portfolio page")
    public ResponseEntity<ApiResponse<PublicContactResponse>> contactBySlug(
            @PathVariable String username, @PathVariable String slug,
            @RequestBody(required = false) PublicContactRequest body,
            HttpServletRequest request) {
        PublicContactResponse response = portfolioService.submitContact(
                username, slug, body,
                clientIpResolver.resolveClientIp(request),
                request.getHeader("User-Agent"),
                request.getHeader("Referer"));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Thank you for reaching out. Your message has been received.", response));
    }

    @PostMapping("/u/{username}/contact")
    @Operation(summary = "Send a contact message to a published portfolio (rate-limited, moderated)")
    public ResponseEntity<ApiResponse<PublicContactResponse>> contact(
            @PathVariable String username,
            // No @Valid here: the service checks published-ness first so an
            // unpublished username is 404 even with an invalid body, then
            // runs the shared contact validator.
            @RequestBody(required = false) PublicContactRequest body,
            HttpServletRequest request) {
        PublicContactResponse response = portfolioService.submitContact(
                username, body,
                clientIpResolver.resolveClientIp(request),
                request.getHeader("User-Agent"),
                request.getHeader("Referer"));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Thank you for reaching out. Your message has been received.", response));
    }

    @GetMapping("/sitemap-usernames")
    @Operation(summary = "Published, active usernames for sitemap generation")
    public ResponseEntity<ApiResponse<List<SitemapUsernameDto>>> sitemapUsernames() {
        return ResponseEntity.ok(ApiResponse.success(portfolioService.sitemapUsernames()));
    }
}
