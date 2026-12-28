package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.entity.UserAvatar;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.UserAvatarRepository;
import com.raviranjan.os.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Serves uploaded avatar bytes (Phase 20).
 *
 * GET /api/v1/public/u/{username}/avatar is intentionally not gated on
 * the portfolio being published: the same URL is the dashboard
 * {@code <img src>} (no auth header on an img tag), so gating would
 * break the owner's own dashboard before first publish. An avatar is
 * treated as a public asset keyed by the public username (like a
 * GitHub avatar); deleting the avatar removes it. Unknown username /
 * no avatar / external-URL-only avatar is a plain 404.
 *
 * Backward compatibility: a legacy data URL still sitting in
 * profiles.avatar_url (pre-Phase-20 upload, if V18 was applied) is
 * decoded and served the same way.
 */
@Service
@Transactional(readOnly = true)
public class AvatarService {

    public record AvatarImage(byte[] bytes, String contentType, Instant updatedAt) {}

    private final UserRepository userRepository;
    private final UserAvatarRepository avatarRepository;
    private final ProfileRepository profileRepository;

    public AvatarService(UserRepository userRepository,
                         UserAvatarRepository avatarRepository,
                         ProfileRepository profileRepository) {
        this.userRepository = userRepository;
        this.avatarRepository = avatarRepository;
        this.profileRepository = profileRepository;
    }

    public AvatarImage byUsername(String username) {
        User user = userRepository.findByUsernameIgnoreCase(
                        username != null ? username.trim() : "")
                .orElseThrow(() -> new ResourceNotFoundException("Avatar not found"));
        return byOwnerId(user.getId());
    }

    public AvatarImage byOwnerId(UUID ownerId) {
        var row = avatarRepository.findByOwnerId(ownerId);
        if (row.isPresent()) {
            UserAvatar avatar = row.get();
            return new AvatarImage(avatar.getImageData(), avatar.getContentType(),
                    avatar.getUpdatedAt());
        }
        // Legacy fallback: data URL stored on the profile row.
        Profile profile = profileRepository.findByOwnerId(ownerId).orElse(null);
        AvatarImage legacy = decodeDataUrl(profile != null ? profile.getAvatarUrl() : null,
                profile != null ? profile.getUpdatedAt() : null);
        if (legacy != null) return legacy;
        throw new ResourceNotFoundException("Avatar not found");
    }

    static AvatarImage decodeDataUrl(String value, Instant updatedAt) {
        if (value == null || !value.startsWith("data:image/")) return null;
        int comma = value.indexOf(',');
        if (comma < 0) return null;
        String meta = value.substring(5, comma);
        if (!meta.endsWith(";base64")) return null;
        String mime = meta.substring(0, meta.length() - ";base64".length());
        if (!mime.equals("image/jpeg") && !mime.equals("image/png")
                && !mime.equals("image/webp")) {
            return null;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(value.substring(comma + 1));
            if (bytes.length == 0 || bytes.length > MeService.MAX_AVATAR_BYTES) return null;
            if (!mime.equals(MeService.detectImageMime(bytes))) return null;
            return new AvatarImage(bytes, mime, updatedAt);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
