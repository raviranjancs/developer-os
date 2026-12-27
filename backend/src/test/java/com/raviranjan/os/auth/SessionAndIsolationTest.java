package com.raviranjan.os.auth;

import com.raviranjan.os.controller.MeController;
import com.raviranjan.os.domain.entity.Project;
import com.raviranjan.os.domain.entity.RefreshToken;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.ProjectStatus;
import com.raviranjan.os.dto.auth.AuthResponse;
import com.raviranjan.os.dto.auth.LoginRequest;
import com.raviranjan.os.dto.me.MeProjectDto;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.exception.UnauthorizedException;
import com.raviranjan.os.repository.*;
import com.raviranjan.os.security.JwtTokenProvider;
import com.raviranjan.os.security.TokenHasher;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.AuthService;
import com.raviranjan.os.service.MeService;
import com.raviranjan.os.service.SessionService;
import com.raviranjan.os.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SessionAndIsolationTest {

    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock UserRepository userRepository;
    @Mock AdminUserRepository adminUserRepository;
    @Mock JwtTokenProvider tokenProvider;
    @Mock ProfileRepository profileRepository;
    @Mock ProjectRepository projectRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock AuthenticationManager authenticationManager;

    SessionService sessionService;
    User alice;

    @BeforeEach
    void setUp() {
        sessionService = new SessionService(refreshTokenRepository, userRepository,
                adminUserRepository, tokenProvider, 30);
        when(tokenProvider.generateAccessToken(any())).thenReturn("access-token");
        alice = new User();
        alice.setId(UUID.randomUUID());
        alice.setUsername("alice");
        alice.setEmail("alice@example.com");
        alice.setPasswordHash("hash");
    }

    @Test
    void refreshRotatesAndReuseRevokesFamily() {
        AuthResponse issued = sessionService.issue(UserPrincipal.create(alice));
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        RefreshToken stored = captor.getValue();
        stored.setId(UUID.randomUUID());
        // Raw token is never stored; only its hash.
        assertEquals(TokenHasher.hash(issued.getRefreshToken()), stored.getTokenHash());
        assertNotEquals(issued.getRefreshToken(), stored.getTokenHash());

        when(refreshTokenRepository.findByTokenHash(stored.getTokenHash()))
                .thenReturn(Optional.of(stored));
        when(userRepository.findById(alice.getId())).thenReturn(Optional.of(alice));
        AuthResponse rotated = sessionService.refresh(issued.getRefreshToken());
        assertNotEquals(issued.getRefreshToken(), rotated.getRefreshToken());
        assertNotNull(stored.getRevokedAt(), "old token must be revoked on rotation");

        // Reusing the old (revoked) token kills the whole family.
        assertThrows(UnauthorizedException.class,
                () -> sessionService.refresh(issued.getRefreshToken()));
        verify(refreshTokenRepository).revokeFamily(eq(stored.getFamilyId()), any(Instant.class));
    }

    @Test
    void refreshRejectsUnknownAndExpiredTokens() {
        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());
        assertThrows(UnauthorizedException.class, () -> sessionService.refresh("unknown"));

        RefreshToken expired = new RefreshToken();
        expired.setTokenHash(TokenHasher.hash("old"));
        expired.setUserId(alice.getId());
        expired.setFamilyId(UUID.randomUUID());
        expired.setExpiresAt(Instant.now().minus(1, ChronoUnit.DAYS));
        when(refreshTokenRepository.findByTokenHash(expired.getTokenHash()))
                .thenReturn(Optional.of(expired));
        assertThrows(UnauthorizedException.class, () -> sessionService.refresh("old"));
    }

    @Test
    void loginErrorsAreGenericForUnknownUserAndWrongPassword() {
        AuthService auth = new AuthServiceImpl(authenticationManager, tokenProvider,
                adminUserRepository, passwordEncoder, userRepository, sessionService);
        when(userRepository.findByUsernameIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(adminUserRepository.findAll()).thenReturn(List.of());

        LoginRequest unknown = new LoginRequest();
        unknown.setUsername("ghost");
        unknown.setPassword("whatever-password");
        BadCredentialsException e1 = assertThrows(BadCredentialsException.class,
                () -> auth.login(unknown));

        when(userRepository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(alice));
        when(passwordEncoder.matches(anyString(), eq("hash"))).thenReturn(false);
        LoginRequest wrong = new LoginRequest();
        wrong.setUsername("alice");
        wrong.setPassword("wrong-password");
        BadCredentialsException e2 = assertThrows(BadCredentialsException.class,
                () -> auth.login(wrong));
        assertEquals(e1.getMessage(), e2.getMessage());
    }

    @Test
    void userCannotReadUpdateOrDeleteAnotherUsersProject() {
        MeService me = new MeService(userRepository, profileRepository, projectRepository);
        UUID bobId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        // Owner-scoped query finds nothing for Bob: 404, not 403 (no existence leak).
        when(projectRepository.findByIdAndOwnerIdAndDeletedAtIsNull(projectId, bobId))
                .thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> me.getProject(bobId, projectId));
        MeProjectDto dto = new MeProjectDto();
        dto.setTitle("Hijacked");
        assertThrows(ResourceNotFoundException.class, () -> me.updateProject(bobId, projectId, dto));
        assertThrows(ResourceNotFoundException.class, () -> me.deleteProject(bobId, projectId));
        verify(projectRepository, never()).save(any());
    }

    @Test
    void createdProjectIsOwnedDraftEvenIfClientAsksPublished() {
        MeService me = new MeService(userRepository, profileRepository, projectRepository);
        when(projectRepository.existsByOwnerIdAndSlug(eq(alice.getId()), anyString())).thenReturn(false);
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> {
            Project p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });
        MeProjectDto dto = new MeProjectDto();
        dto.setTitle("My App");
        dto.setStatus("PUBLISHED");
        MeProjectDto created = me.createProject(alice.getId(), dto);
        assertEquals("DRAFT", created.getStatus());
        ArgumentCaptor<Project> captor = ArgumentCaptor.forClass(Project.class);
        verify(projectRepository).save(captor.capture());
        assertEquals(alice.getId(), captor.getValue().getOwnerId());
        assertEquals(ProjectStatus.DRAFT, captor.getValue().getStatus());
    }

    @Test
    void unauthenticatedMeAccessIsRejected() {
        MeController controller = new MeController(
                new MeService(userRepository, profileRepository, projectRepository));
        assertThrows(AccessDeniedException.class, () -> controller.getProfile(null));
        assertThrows(AccessDeniedException.class, () -> controller.listProjects(null));
    }
}
