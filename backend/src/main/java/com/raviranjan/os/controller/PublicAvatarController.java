package com.raviranjan.os.controller;

import com.raviranjan.os.service.AvatarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;

/**
 * Public avatar bytes (Phase 20): GET /api/v1/public/u/{username}/avatar.
 * This is the URL placed in profile/snapshot avatarUrl (absolute, via
 * SHILP_API_PUBLIC_BASE_URL) so the web app can use it directly as an
 * img src. Content type comes from magic-byte validation at upload;
 * nosniff + strict API CSP come from SecurityConfig. ETag/304 support;
 * short cache because the DTO URL carries a ?v= version.
 */
@RestController
@RequestMapping("/api/v1/public")
@Tag(name = "Public Avatar", description = "Uploaded profile picture by username")
public class PublicAvatarController {

    private final AvatarService avatarService;

    public PublicAvatarController(AvatarService avatarService) {
        this.avatarService = avatarService;
    }

    @GetMapping("/u/{username}/avatar")
    @Operation(summary = "Profile picture for a username (404 when none uploaded)")
    public ResponseEntity<byte[]> avatar(
            @PathVariable String username,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false)
            String ifNoneMatch) {
        return imageResponse(avatarService.byUsername(username), ifNoneMatch);
    }

    static ResponseEntity<byte[]> imageResponse(AvatarService.AvatarImage image,
                                                String ifNoneMatch) {
        String etag = "\"" + sha256Hex(image.bytes()) + "\"";
        CacheControl cache = CacheControl.maxAge(300, TimeUnit.SECONDS).cachePublic();
        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                    .eTag(etag).cacheControl(cache).build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                .contentLength(image.bytes().length)
                .eTag(etag)
                .cacheControl(cache)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .header("X-Content-Type-Options", "nosniff")
                .body(image.bytes());
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            return Integer.toHexString(java.util.Arrays.hashCode(bytes));
        }
    }
}
