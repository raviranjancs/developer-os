package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.writing.ArticleResponse;
import com.raviranjan.os.service.PublicArticleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Phase 8A public article page data. Lives under
 * /api/v1/public/u/{username}/articles/{slug} (the bare
 * /u/{username}/{slug} route is an additional-portfolio snapshot).
 * GET /api/v1/public/** is permitAll in SecurityConfig; visibility
 * (PUBLISHED only, private profile / locked portfolio hidden) is
 * enforced in {@link PublicArticleService}.
 */
@RestController
@RequestMapping("/api/v1/public")
@Tag(name = "Public Articles", description = "Published article by username and slug")
public class PublicArticleController {

    private final PublicArticleService publicArticleService;

    public PublicArticleController(PublicArticleService publicArticleService) {
        this.publicArticleService = publicArticleService;
    }

    @GetMapping("/u/{username}/articles/{slug}")
    @Operation(summary = "Published article for a username + slug (drafts are 404)")
    public ResponseEntity<ApiResponse<ArticleResponse>> article(
            @PathVariable String username, @PathVariable String slug) {
        return ResponseEntity.ok(ApiResponse.success(
                publicArticleService.getPublished(username, slug)));
    }
}
