package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.me.MePhase13Dtos.PublicAiChatRequest;
import com.raviranjan.os.dto.me.MePhase13Dtos.PublicAiChatResponse;
import com.raviranjan.os.security.ClientIpResolver;
import com.raviranjan.os.service.MeAiAgentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Phase 13 public "Ask AI" chat for a published portfolio (no auth,
 * rate-limited per IP+username in the service). Answers are grounded
 * only in that user's published snapshot; unpublished/unknown
 * usernames are 404, disabled/unconfigured AI is an honest
 * {@code available=false} response.
 */
@RestController
@RequestMapping("/api/v1/public")
@Tag(name = "Public AI Chat", description = "Ask AI about a published portfolio")
public class PublicAiChatController {

    private final MeAiAgentService aiAgentService;
    private final ClientIpResolver clientIpResolver;

    public PublicAiChatController(MeAiAgentService aiAgentService,
                                  ClientIpResolver clientIpResolver) {
        this.aiAgentService = aiAgentService;
        this.clientIpResolver = clientIpResolver;
    }

    @PostMapping("/u/{username}/ai/chat")
    @Operation(summary = "Ask AI about this published portfolio")
    public ResponseEntity<ApiResponse<PublicAiChatResponse>> chat(
            @PathVariable String username,
            // No @Valid: unpublished username must 404 before body checks.
            @RequestBody(required = false) PublicAiChatRequest body,
            HttpServletRequest request) {
        PublicAiChatResponse response = aiAgentService.chat(
                username,
                body != null ? body.message() : null,
                clientIpResolver.resolveClientIp(request),
                body != null ? body.history() : null,
                body != null ? body.language() : null);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
