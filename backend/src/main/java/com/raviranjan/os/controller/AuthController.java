package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.dto.auth.*;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.security.AuthRateLimiter;
import com.raviranjan.os.security.ClientIpResolver;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.AuthService;
import com.raviranjan.os.service.SessionService;
import com.raviranjan.os.service.UserAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Shilp user + admin authentication endpoints")
public class AuthController {

    private final AuthService authService;
    private final UserAccountService userAccountService;
    private final SessionService sessionService;
    private final AuthRateLimiter rateLimiter;
    private final ClientIpResolver clientIpResolver;

    public AuthController(AuthService authService, UserAccountService userAccountService,
                          SessionService sessionService, AuthRateLimiter rateLimiter,
                          ClientIpResolver clientIpResolver) {
        this.authService = authService;
        this.userAccountService = userAccountService;
        this.sessionService = sessionService;
        this.rateLimiter = rateLimiter;
        this.clientIpResolver = clientIpResolver;
    }

    @PostMapping("/register")
    @Operation(summary = "Register a Shilp user (always ROLE_USER; client role fields ignored)")
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        rateLimiter.checkAndRecord("register:" + ip(http), 10, 3600);
        User user = userAccountService.register(request);
        AuthResponse response = sessionService.issue(UserPrincipal.create(user));
        response.setEmailVerified(false);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Account created. Please verify your email.", response));
    }

    @PostMapping("/login")
    @Operation(summary = "Log in as a Shilp user or the admin account")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        rateLimiter.checkAndRecord("login:" + ip(http), 30, 900);
        return ResponseEntity.ok(ApiResponse.success("Authentication successful", authService.login(request)));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token and issue a new access token")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            @Valid @RequestBody TokenRefreshRequest request, HttpServletRequest http) {
        rateLimiter.checkAndRecord("refresh:" + ip(http), 60, 900);
        return ResponseEntity.ok(ApiResponse.success("Token refreshed successfully",
                authService.refreshToken(request.getRefreshToken())));
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke the presented refresh token family")
    public ResponseEntity<ApiResponse<Map<String, Object>>> logout(@Valid @RequestBody LogoutRequest request) {
        sessionService.logout(request.getRefreshToken());
        return ResponseEntity.ok(ApiResponse.success("Logged out", Map.of("loggedOut", true)));
    }

    @PostMapping("/verify-email")
    @Operation(summary = "Verify email with the single-use verification token")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyEmail(
            @Valid @RequestBody VerifyEmailRequest request, HttpServletRequest http) {
        rateLimiter.checkAndRecord("verify:" + ip(http), 20, 900);
        userAccountService.verifyEmail(request.getToken());
        return ResponseEntity.ok(ApiResponse.success("Email verified", Map.of("emailVerified", true)));
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Request a password reset email (generic response, no enumeration)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest http) {
        rateLimiter.checkAndRecord("forgot:" + ip(http), 10, 3600);
        rateLimiter.checkAndRecord("forgot:" + request.getEmail().trim().toLowerCase(), 5, 3600);
        userAccountService.forgotPassword(request.getEmail());
        return ResponseEntity.ok(ApiResponse.success(
                "If an account exists for that email, a reset link has been sent",
                Map.of("accepted", true)));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Reset password with the single-use reset token")
    public ResponseEntity<ApiResponse<Map<String, Object>>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request, HttpServletRequest http) {
        rateLimiter.checkAndRecord("reset:" + ip(http), 20, 900);
        userAccountService.resetPassword(request.getToken(), request.getNewPassword());
        return ResponseEntity.ok(ApiResponse.success(
                "Password reset. Please log in again.", Map.of("passwordReset", true)));
    }

    @GetMapping("/me")
    @Operation(summary = "Current authenticated principal (user or admin)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> me(Authentication authentication) {
        UserPrincipal principal = principalOf(authentication);
        if (principal == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", principal.getId());
        data.put("username", principal.getUsername());
        data.put("email", principal.getEmail());
        data.put("principalType", principal.getPrincipalType());
        data.put("roles", principal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).collect(Collectors.toList()));
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @GetMapping("/credential-metadata")
    @Operation(summary = "Admin credential metadata (admin only)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCredentialMetadata(Authentication authentication) {
        UserPrincipal principal = principalOf(authentication);
        if (principal == null || !principal.isAdmin()) {
            return ResponseEntity.status(403).body(ApiResponse.error("Admin access required"));
        }
        return ResponseEntity.ok(ApiResponse.success(authService.getCredentialMetadata()));
    }

    @PostMapping("/request-otp")
    @Operation(summary = "Admin credential-recovery OTP (legacy; users use forgot-password)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> requestOtp(@RequestBody Map<String, String> body) {
        Map<String, Object> result = authService.requestCredentialOtp(
                body.getOrDefault("email", ""), body.getOrDefault("mobileNumber", ""),
                body.getOrDefault("purpose", "UPDATE_CREDENTIALS"));
        return ResponseEntity.ok(ApiResponse.success("OTP generated", result));
    }

    @PostMapping("/reset-credentials")
    @Operation(summary = "Admin credential update via OTP (legacy)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> resetCredentialsWithOtp(@RequestBody Map<String, String> body) {
        Map<String, Object> result = authService.verifyOtpAndUpdateCredentials(
                body.getOrDefault("email", ""), body.getOrDefault("mobileNumber", ""),
                body.getOrDefault("otpCode", ""), body.getOrDefault("newUsername", ""),
                body.getOrDefault("newPassword", ""));
        return ResponseEntity.ok(ApiResponse.success("Admin credentials updated", result));
    }

    @PostMapping("/change-password")
    @Operation(summary = "Change password (authenticated; revokes refresh tokens)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> changePassword(
            @Valid @RequestBody PasswordChangeRequest request, Authentication authentication) {
        if (request.getOtpCode() != null && !request.getOtpCode().isBlank()) {
            Map<String, Object> result = authService.verifyOtpAndUpdateCredentials(
                    request.getEmail(), request.getMobileNumber(), request.getOtpCode(),
                    request.getNewUsername(), request.getNewPassword());
            return ResponseEntity.ok(ApiResponse.success("Admin credentials updated", result));
        }
        UserPrincipal principal = principalOf(authentication);
        if (principal == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        if (principal.isAdmin()) {
            authService.changePassword(principal.getUsername(), request);
            return ResponseEntity.ok(ApiResponse.success(
                    "Password updated. Please log in again.", authService.getCredentialMetadata()));
        }
        if (request.getNewUsername() != null && !request.getNewUsername().isBlank()) {
            throw new BadRequestException("Username changes are not supported yet");
        }
        userAccountService.changePassword(principal.getId(),
                request.getCurrentPassword(), request.getNewPassword());
        return ResponseEntity.ok(ApiResponse.success(
                "Password updated. Please log in again.", Map.of("passwordChanged", true)));
    }

    private UserPrincipal principalOf(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) return null;
        Object principal = authentication.getPrincipal();
        return principal instanceof UserPrincipal up ? up : null;
    }

    private String ip(HttpServletRequest http) {
        String ip = clientIpResolver.resolveClientIp(http);
        return ip != null ? ip : "unknown";
    }
}
