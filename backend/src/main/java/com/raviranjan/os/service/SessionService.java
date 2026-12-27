package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.RefreshToken;
import com.raviranjan.os.dto.auth.AuthResponse;
import com.raviranjan.os.exception.UnauthorizedException;
import com.raviranjan.os.repository.AdminUserRepository;
import com.raviranjan.os.repository.RefreshTokenRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.security.JwtTokenProvider;
import com.raviranjan.os.security.TokenHasher;
import com.raviranjan.os.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Issues short-lived JWT access tokens plus opaque, hashed, rotating
 * refresh tokens (stored in refresh_tokens) for both platform users and
 * the admin account. Reuse of an already-rotated/revoked refresh token
 * revokes the entire token family.
 */
@Service
@Transactional
public class SessionService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final AdminUserRepository adminUserRepository;
    private final JwtTokenProvider tokenProvider;
    private final long refreshTokenDays;

    public SessionService(RefreshTokenRepository refreshTokenRepository,
                          UserRepository userRepository,
                          AdminUserRepository adminUserRepository,
                          JwtTokenProvider tokenProvider,
                          @Value("${app.auth.refresh-token-days:30}") long refreshTokenDays) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.userRepository = userRepository;
        this.adminUserRepository = adminUserRepository;
        this.tokenProvider = tokenProvider;
        this.refreshTokenDays = refreshTokenDays;
    }

    public AuthResponse issue(UserPrincipal principal) {
        return issue(principal, UUID.randomUUID());
    }

    private AuthResponse issue(UserPrincipal principal, UUID familyId) {
        Authentication auth = new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
        String accessToken = tokenProvider.generateAccessToken(auth);
        String rawRefresh = TokenHasher.newOpaqueToken();
        RefreshToken record = new RefreshToken();
        record.setTokenHash(TokenHasher.hash(rawRefresh));
        record.setFamilyId(familyId);
        if (principal.isAdmin()) {
            record.setAdminUserId(principal.getId());
        } else {
            record.setUserId(principal.getId());
        }
        record.setExpiresAt(Instant.now().plus(refreshTokenDays, ChronoUnit.DAYS));
        refreshTokenRepository.save(record);

        List<String> roles = principal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).collect(Collectors.toList());
        AuthResponse response = new AuthResponse(accessToken, rawRefresh,
                principal.getUsername(), principal.getEmail(), roles);
        response.setUserId(principal.getId() != null ? principal.getId().toString() : null);
        response.setPrincipalType(principal.getPrincipalType());
        return response;
    }

    public AuthResponse refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new UnauthorizedException("Invalid or expired refresh token");
        }
        RefreshToken record = refreshTokenRepository
                .findByTokenHash(TokenHasher.hash(rawRefreshToken.trim()))
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired refresh token"));
        Instant now = Instant.now();
        if (record.getRevokedAt() != null || record.getUsedAt() != null) {
            // Reuse of a rotated/revoked token: treat as theft, kill family.
            refreshTokenRepository.revokeFamily(record.getFamilyId(), now);
            throw new UnauthorizedException("Invalid or expired refresh token");
        }
        if (record.getExpiresAt() == null || !record.getExpiresAt().isAfter(now)) {
            throw new UnauthorizedException("Invalid or expired refresh token");
        }
        UserPrincipal principal = loadPrincipal(record);
        if (!principal.isEnabled()) {
            refreshTokenRepository.revokeFamily(record.getFamilyId(), now);
            throw new UnauthorizedException("Invalid or expired refresh token");
        }
        AuthResponse response = issue(principal, record.getFamilyId());
        record.setUsedAt(now);
        record.setRevokedAt(now);
        refreshTokenRepository.save(record);
        return response;
    }

    private UserPrincipal loadPrincipal(RefreshToken record) {
        if (record.getUserId() != null) {
            return userRepository.findById(record.getUserId())
                    .map(UserPrincipal::create)
                    .orElseThrow(() -> new UnauthorizedException("Invalid or expired refresh token"));
        }
        return adminUserRepository.findById(record.getAdminUserId())
                .filter(u -> u.getDeletedAt() == null)
                .map(UserPrincipal::create)
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired refresh token"));
    }

    /** Revokes the presented refresh token's family. Idempotent/generic. */
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) return;
        refreshTokenRepository.findByTokenHash(TokenHasher.hash(rawRefreshToken.trim()))
                .ifPresent(record -> refreshTokenRepository.revokeFamily(record.getFamilyId(), Instant.now()));
    }

    public void revokeAllForUser(UUID userId) {
        refreshTokenRepository.revokeAllForUser(userId, Instant.now());
    }

    public void revokeAllForAdmin(UUID adminId) {
        refreshTokenRepository.revokeAllForAdmin(adminId, Instant.now());
    }
}
