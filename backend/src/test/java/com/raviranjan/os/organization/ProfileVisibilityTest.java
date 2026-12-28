package com.raviranjan.os.organization;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.Portfolio;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import com.raviranjan.os.domain.enums.ProfileVisibility;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.me.MeProfileDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.*;
import com.raviranjan.os.service.MeService;
import com.raviranjan.os.service.PortfolioService;
import com.raviranjan.os.service.security.ContactModerationService;
import com.raviranjan.os.service.security.ContactRateLimiter;
import com.raviranjan.os.service.security.ContactValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** VEYRA Phase 2: profile coverImageUrl/headline/profileVisibility and
 *  PRIVATE hiding every public read behind a plain 404. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProfileVisibilityTest {
    @Mock UserRepository users;
    @Mock ProfileRepository profiles;
    @Mock ProjectRepository projects;
    @Mock PortfolioRepository portfolios;

    final UUID aliceId = UUID.randomUUID();
    User alice;
    Profile profile;

    @BeforeEach void setUp() {
        alice = new User();
        alice.setId(aliceId);
        alice.setUsername("alice");
        alice.setEmail("alice@example.com");
        alice.setStatus(UserStatus.ACTIVE);
        profile = new Profile();
        profile.setId(UUID.randomUUID());
        profile.setOwnerId(aliceId);
        profile.setFullName("Alice A");
        profile.setHeadline("Backend dev");
        profile.setBio("Builds APIs");
        when(users.findById(aliceId)).thenReturn(Optional.of(alice));
        when(users.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(alice));
        when(profiles.findByOwnerId(aliceId)).thenAnswer(i -> Optional.of(profile));
        when(profiles.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private PortfolioService portfolioService() {
        return new PortfolioService(users, profiles, portfolios,
                mock(PortfolioPublicationRepository.class),
                mock(ContactInquiryRepository.class),
                mock(AnalyticsEventRepository.class),
                null, new ContactValidator(), new ContactRateLimiter(null, 100, 600),
                mock(ContactModerationService.class), null, new ObjectMapper());
    }

    @Test void meProfileCoverHeadlineVisibilityRoundTrip() {
        MeService me = new MeService(users, profiles, projects);
        MeProfileDto dto = me.getProfile(aliceId);
        assertEquals("Backend dev", dto.getHeadline());
        assertEquals(ProfileVisibility.PUBLIC, dto.getProfileVisibility()); // default
        assertNull(dto.getCoverImageUrl());

        MeProfileDto update = new MeProfileDto();
        update.setCoverImageUrl("https://cdn.example.com/cover.png");
        update.setProfileVisibility(ProfileVisibility.PRIVATE);
        MeProfileDto saved = me.updateProfile(aliceId, update);
        assertEquals("https://cdn.example.com/cover.png", saved.getCoverImageUrl());
        assertEquals(ProfileVisibility.PRIVATE, saved.getProfileVisibility());

        MeProfileDto clear = new MeProfileDto();
        clear.setCoverImageUrl("  ");
        assertNull(me.updateProfile(aliceId, clear).getCoverImageUrl());
        // Untouched fields stay: visibility still PRIVATE.
        assertEquals(ProfileVisibility.PRIVATE, me.getProfile(aliceId).getProfileVisibility());
    }

    @Test void coverUrlMustBeHttp() {
        MeService me = new MeService(users, profiles, projects);
        MeProfileDto bad = new MeProfileDto();
        bad.setCoverImageUrl("javascript:alert(1)");
        assertThrows(BadRequestException.class, () -> me.updateProfile(aliceId, bad));
        bad.setCoverImageUrl("data:image/png;base64,AAAA");
        assertThrows(BadRequestException.class, () -> me.updateProfile(aliceId, bad));
    }

    @Test void privateProfilePublicReads404AndLeavesSitemap() {
        profile.setProfileVisibility(ProfileVisibility.PRIVATE);
        PortfolioService svc = portfolioService();
        assertThrows(ResourceNotFoundException.class,
                () -> svc.getPublic("alice", "1.2.3.4", null));
        // publishedSnapshot gates public activity + Ask AI too.
        assertThrows(ResourceNotFoundException.class, () -> svc.publishedSnapshot("alice"));
        assertThrows(ResourceNotFoundException.class,
                () -> svc.submitContact("alice", null, "1.2.3.4", "ua", null));

        Portfolio published = new Portfolio();
        published.setId(UUID.randomUUID());
        published.setOwnerId(aliceId);
        published.setStatus(PortfolioStatus.PUBLISHED);
        when(portfolios.findByStatusOrderByPublishedAtDesc(PortfolioStatus.PUBLISHED))
                .thenReturn(List.of(published));
        when(users.findAllById(any())).thenReturn(List.of(alice));
        when(profiles.findByOwnerIdIn(any())).thenReturn(List.of(profile));
        assertTrue(svc.sitemapUsernames().isEmpty());

        profile.setProfileVisibility(ProfileVisibility.PUBLIC);
        assertEquals(1, svc.sitemapUsernames().size());
    }
}
