package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.EmailVerificationToken;
import com.raviranjan.os.domain.entity.PasswordResetToken;
import com.raviranjan.os.domain.entity.Role;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.auth.RegisterRequest;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.UnauthorizedException;
import com.raviranjan.os.repository.AdminUserRepository;
import com.raviranjan.os.repository.EmailVerificationTokenRepository;
import com.raviranjan.os.repository.PasswordResetTokenRepository;
import com.raviranjan.os.repository.RoleRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.security.TokenHasher;
import com.raviranjan.os.security.UsernamePolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Platform-user account lifecycle: registration (always ROLE_USER),
 * email verification, forgot/reset password, change password.
 * Reset/verification tokens are opaque, hashed at rest, expiring,
 * single-use. Email delivery is behind AuthMailService (Resend when
 * configured, otherwise dev log-only — see AuthMailConfig).
 */
@Service
@Transactional
public class UserAccountService {

    private final UserRepository userRepository;
    private final AdminUserRepository adminUserRepository;
    private final RoleRepository roleRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final EmailVerificationTokenRepository verificationTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthMailService mailService;
    private final SessionService sessionService;
    private final long resetTokenHours;
    private final long verificationTokenHours;

    public UserAccountService(UserRepository userRepository,
                              AdminUserRepository adminUserRepository,
                              RoleRepository roleRepository,
                              PasswordResetTokenRepository resetTokenRepository,
                              EmailVerificationTokenRepository verificationTokenRepository,
                              PasswordEncoder passwordEncoder,
                              AuthMailService mailService,
                              SessionService sessionService,
                              @Value("${app.auth.password-reset-token-hours:1}") long resetTokenHours,
                              @Value("${app.auth.email-verification-token-hours:24}") long verificationTokenHours) {
        this.userRepository = userRepository;
        this.adminUserRepository = adminUserRepository;
        this.roleRepository = roleRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.verificationTokenRepository = verificationTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
        this.sessionService = sessionService;
        this.resetTokenHours = resetTokenHours;
        this.verificationTokenHours = verificationTokenHours;
    }

    public User register(RegisterRequest request) {
        String username = UsernamePolicy.validateAndNormalize(request.getUsername());
        String email = request.getEmail() == null ? "" : request.getEmail().trim().toLowerCase();
        validatePassword(request.getPassword());
        // Generic duplicate message; also block collisions with the admin
        // account so login identity is never ambiguous.
        boolean taken = userRepository.existsByUsernameIgnoreCase(username)
                || userRepository.existsByEmailIgnoreCase(email)
                || adminUserRepository.existsByUsername(username)
                || adminUserRepository.existsByEmail(email);
        if (taken) {
            throw new BadRequestException("Username or email is already in use");
        }
        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setDisplayName(request.getDisplayName() != null && !request.getDisplayName().isBlank()
                ? request.getDisplayName().trim() : username);
        user.setStatus(UserStatus.ACTIVE);
        Role userRole = roleRepository.findByName("ROLE_USER").orElseGet(() -> {
            Role role = new Role();
            role.setName("ROLE_USER");
            role.setDescription("Shilp platform user");
            return roleRepository.save(role);
        });
        user.getRoles().add(userRole);
        User saved = userRepository.save(user);
        issueVerificationToken(saved);
        return saved;
    }

    private void issueVerificationToken(User user) {
        String raw = TokenHasher.newOpaqueToken();
        EmailVerificationToken token = new EmailVerificationToken();
        token.setTokenHash(TokenHasher.hash(raw));
        token.setUserId(user.getId());
        token.setExpiresAt(Instant.now().plus(verificationTokenHours, ChronoUnit.HOURS));
        verificationTokenRepository.save(token);
        mailService.sendEmailVerification(user.getEmail(), raw);
    }

    public void verifyEmail(String rawToken) {
        EmailVerificationToken token = verificationTokenRepository
                .findByTokenHash(TokenHasher.hash(rawToken == null ? "" : rawToken.trim()))
                .orElseThrow(() -> new BadRequestException("Invalid or expired verification token"));
        if (!token.isUsable(Instant.now())) {
            throw new BadRequestException("Invalid or expired verification token");
        }
        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new BadRequestException("Invalid or expired verification token"));
        token.setUsedAt(Instant.now());
        verificationTokenRepository.save(token);
        if (user.getEmailVerifiedAt() == null) {
            user.setEmailVerifiedAt(Instant.now());
            userRepository.save(user);
        }
    }

    /** Always succeeds generically — never reveals whether the email exists. */
    public void forgotPassword(String email) {
        if (email == null || email.isBlank()) return;
        userRepository.findByEmailIgnoreCase(email.trim().toLowerCase())
                .filter(User::isActive)
                .ifPresent(user -> {
                    String raw = TokenHasher.newOpaqueToken();
                    PasswordResetToken token = new PasswordResetToken();
                    token.setTokenHash(TokenHasher.hash(raw));
                    token.setUserId(user.getId());
                    token.setExpiresAt(Instant.now().plus(resetTokenHours, ChronoUnit.HOURS));
                    resetTokenRepository.save(token);
                    mailService.sendPasswordReset(user.getEmail(), raw);
                });
    }

    public void resetPassword(String rawToken, String newPassword) {
        validatePassword(newPassword);
        PasswordResetToken token = resetTokenRepository
                .findByTokenHash(TokenHasher.hash(rawToken == null ? "" : rawToken.trim()))
                .orElseThrow(() -> new BadRequestException("Invalid or expired reset token"));
        if (!token.isUsable(Instant.now())) {
            throw new BadRequestException("Invalid or expired reset token");
        }
        User user = userRepository.findById(token.getUserId())
                .filter(User::isActive)
                .orElseThrow(() -> new BadRequestException("Invalid or expired reset token"));
        token.setUsedAt(Instant.now());
        resetTokenRepository.save(token);
        // Invalidate any other outstanding reset tokens for this user.
        resetTokenRepository.findByUserId(user.getId()).forEach(other -> {
            if (other.getUsedAt() == null && other.getRevokedAt() == null) {
                other.setRevokedAt(Instant.now());
                resetTokenRepository.save(other);
            }
        });
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        sessionService.revokeAllForUser(user.getId());
    }

    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        validatePassword(newPassword);
        User user = userRepository.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new UnauthorizedException("Authenticated user not found"));
        if (currentPassword == null
                || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new BadRequestException("Current password does not match");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        // Revoke all refresh tokens; the short-lived access token expires
        // on its own. The client must log in again for a new session.
        sessionService.revokeAllForUser(user.getId());
    }

    /**
     * Phase 13: resend the email-verification link for the signed-in
     * user. Returns true when a new token was issued and mailed;
     * false when the email is already verified (nothing sent).
     * Outstanding tokens are revoked so only the newest link works.
     */
    public boolean resendVerification(UUID userId) {
        User user = userRepository.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new UnauthorizedException("Authenticated user not found"));
        if (user.getEmailVerifiedAt() != null) {
            return false;
        }
        verificationTokenRepository.findByUserId(user.getId()).forEach(other -> {
            if (other.getUsedAt() == null && other.getRevokedAt() == null) {
                other.setRevokedAt(Instant.now());
                verificationTokenRepository.save(other);
            }
        });
        issueVerificationToken(user);
        return true;
    }

    public boolean isEmailVerified(UUID userId) {
        return userRepository.findById(userId)
                .map(user -> user.getEmailVerifiedAt() != null)
                .orElse(false);
    }

    /**
     * Phase 13: change username. Validated by UsernamePolicy and
     * checked against other users and the admin account. Auth is
     * unaffected (JWT subject is the user id, loaded by id), but the
     * public URL moves to /u/{newUsername} immediately and the
     * published snapshot still carries the old username until the
     * owner republishes; the old URL stops resolving once the public
     * cache expires (<=60s). Returns the previous username.
     */
    public String changeUsername(UUID userId, String rawUsername) {
        String username = UsernamePolicy.validateAndNormalize(rawUsername);
        User user = userRepository.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new UnauthorizedException("Authenticated user not found"));
        String previous = user.getUsername();
        if (username.equals(previous)) {
            throw new BadRequestException("That is already your username");
        }
        boolean taken = userRepository.existsByUsernameIgnoreCase(username)
                || adminUserRepository.existsByUsername(username);
        if (taken) {
            throw new BadRequestException("That username is already in use");
        }
        user.setUsername(username);
        userRepository.save(user);
        return previous;
    }

    private void validatePassword(String password) {
        if (password == null || password.length() < 10 || password.length() > 72) {
            throw new BadRequestException("Password must be 10-72 characters");
        }
    }
}
