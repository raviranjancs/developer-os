package com.raviranjan.os.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.Role;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.dto.auth.RegisterRequest;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.repository.*;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.AuthMailService;
import com.raviranjan.os.service.SessionService;
import com.raviranjan.os.service.UserAccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserAccountServiceTest {

    @Mock UserRepository userRepository;
    @Mock AdminUserRepository adminUserRepository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordResetTokenRepository resetTokenRepository;
    @Mock EmailVerificationTokenRepository verificationTokenRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock AuthMailService mailService;
    @Mock SessionService sessionService;

    UserAccountService service;

    @BeforeEach
    void setUp() {
        service = new UserAccountService(userRepository, adminUserRepository, roleRepository,
                resetTokenRepository, verificationTokenRepository, passwordEncoder,
                mailService, sessionService, 1, 24);
        when(passwordEncoder.encode(any())).thenReturn("bcrypt-hash");
        Role userRole = new Role();
        userRole.setName("ROLE_USER");
        when(roleRepository.findByName("ROLE_USER")).thenReturn(Optional.of(userRole));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) u.setId(UUID.randomUUID());
            return u;
        });
    }

    private RegisterRequest request(String username, String email) {
        RegisterRequest r = new RegisterRequest();
        r.setUsername(username);
        r.setEmail(email);
        r.setPassword("correct horse battery");
        return r;
    }

    @Test
    void registerAssignsOnlyUserRoleAndNormalizesIdentity() {
        User user = service.register(request("Rahul_Dev", "Rahul@Example.COM"));
        assertEquals("rahul_dev", user.getUsername());
        assertEquals("rahul@example.com", user.getEmail());
        assertEquals("bcrypt-hash", user.getPasswordHash());
        UserPrincipal principal = UserPrincipal.create(user);
        assertTrue(principal.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_USER")));
        assertTrue(principal.getAuthorities().stream()
                .noneMatch(a -> a.getAuthority().contains("ADMIN")));
        verify(mailService).sendEmailVerification(eq("rahul@example.com"), anyString());
    }

    @Test
    void registerIgnoresClientSuppliedRoleField() throws Exception {
        String json = "{\"username\":\"priya\",\"email\":\"priya@example.com\","
                + "\"password\":\"correct horse battery\",\"role\":\"SUPER_ADMIN\","
                + "\"roles\":[\"ROLE_SUPER_ADMIN\"],\"isAdmin\":true}";
        RegisterRequest parsed = new ObjectMapper().readValue(json, RegisterRequest.class);
        User user = service.register(parsed);
        assertTrue(user.getRoles().stream().allMatch(r -> r.getName().equals("ROLE_USER")));
    }

    @Test
    void registerRejectsReservedAndInvalidUsernames() {
        assertThrows(BadRequestException.class, () -> service.register(request("admin", "a@example.com")));
        assertThrows(BadRequestException.class, () -> service.register(request("super-admin", "a@example.com")));
        assertThrows(BadRequestException.class, () -> service.register(request("ab", "a@example.com")));
        assertThrows(BadRequestException.class, () -> service.register(request("Bad Name!", "a@example.com")));
        assertThrows(BadRequestException.class, () -> service.register(request("dashboard", "a@example.com")));
    }

    @Test
    void registerRejectsDuplicateUsernameOrEmail() {
        when(userRepository.existsByUsernameIgnoreCase("rahul")).thenReturn(true);
        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> service.register(request("rahul", "new@example.com")));
        assertEquals("Username or email is already in use", ex.getMessage());

        when(userRepository.existsByUsernameIgnoreCase("rahul")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("taken@example.com")).thenReturn(true);
        assertThrows(BadRequestException.class,
                () -> service.register(request("rahul", "taken@example.com")));
    }

    @Test
    void registerRejectsAdminIdentityCollision() {
        when(adminUserRepository.existsByEmail("boss@example.com")).thenReturn(true);
        assertThrows(BadRequestException.class,
                () -> service.register(request("someone", "boss@example.com")));
    }

    @Test
    void forgotPasswordIsGenericForUnknownEmail() {
        when(userRepository.findByEmailIgnoreCase("ghost@example.com")).thenReturn(Optional.empty());
        assertDoesNotThrow(() -> service.forgotPassword("ghost@example.com"));
        verify(mailService, never()).sendPasswordReset(anyString(), anyString());
    }

    @Test
    void resetPasswordRejectsUnknownToken() {
        when(resetTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());
        assertThrows(BadRequestException.class,
                () -> service.resetPassword("nope", "correct horse battery"));
    }
}
