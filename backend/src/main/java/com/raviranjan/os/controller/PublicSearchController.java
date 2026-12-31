package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.common.PageResponse;
import com.raviranjan.os.dto.search.SearchDtos.SearchResultDto;
import com.raviranjan.os.dto.search.SearchDtos.SearchSuggestionDto;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.SearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * VEYRA Phase 5 public search. Anonymous by default (GET
 * /api/v1/public/** is permitAll); when a user JWT is present the
 * viewer id only widens post visibility to FOLLOWERS posts of
 * authors they follow (and their own) — everything else stays
 * public-only. See SearchService for the visibility rules.
 */
@RestController
@Tag(name = "Public Search", description = "Search people, organizations, businesses, projects, posts and articles")
public class PublicSearchController {

    private final SearchService searchService;

    public PublicSearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping("/api/v1/public/search")
    @Operation(summary = "Search public people/orgs/businesses/projects/posts/articles "
            + "(type=all|people|organizations|businesses|projects|posts|articles, paginated)")
    public ResponseEntity<ApiResponse<PageResponse<SearchResultDto>>> search(
            @RequestParam(required = false, defaultValue = "") String q,
            @RequestParam(required = false, defaultValue = "all") String type,
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "20") int size,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(searchService.search(
                viewerId(authentication), q, type, page, size)));
    }

    @GetMapping("/api/v1/public/search/suggestions")
    @Operation(summary = "Typeahead suggestions (same visibility rules, max 20)")
    public ResponseEntity<ApiResponse<List<SearchSuggestionDto>>> suggestions(
            @RequestParam(required = false, defaultValue = "") String q,
            @RequestParam(required = false, defaultValue = "8") int limit,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(searchService.suggestions(
                viewerId(authentication), q, limit)));
    }

    static UUID viewerId(Authentication authentication) {
        if (authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                && !principal.isAdmin()) {
            return principal.getId();
        }
        return null;
    }
}
