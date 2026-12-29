package com.raviranjan.os.me;

import com.raviranjan.os.domain.entity.Portfolio;
import com.raviranjan.os.domain.entity.ResumePreference;
import com.raviranjan.os.dto.me.ResumePreferenceDtos.PreferenceDto;
import com.raviranjan.os.dto.me.ResumePreferenceDtos.UpdateRequest;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.repository.ResumePreferenceRepository;
import com.raviranjan.os.service.PortfolioContext;
import com.raviranjan.os.service.PortfolioScopeService;
import com.raviranjan.os.service.ResumePreferenceService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Phase 8A resume preferences: defaults, validation, per-user and
 * per-portfolio isolation, legacy null-portfolio adoption.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ResumePreferencePhase8ATest {

    @Mock ResumePreferenceRepository repository;
    @Mock PortfolioScopeService scopeService;

    ResumePreferenceService service;
    UUID alice;
    UUID bob;
    UUID aliceDefault;
    UUID aliceSecond;
    final Map<String, ResumePreference> store = new HashMap<>();

    @BeforeEach
    void setUp() {
        service = new ResumePreferenceService(repository, scopeService);
        alice = UUID.randomUUID();
        bob = UUID.randomUUID();
        aliceDefault = UUID.randomUUID();
        aliceSecond = UUID.randomUUID();
        when(repository.findByOwnerIdAndPortfolioId(any(), any())).thenAnswer(inv ->
                Optional.ofNullable(store.get(inv.getArgument(0) + "|" + inv.getArgument(1))));
        when(repository.findByOwnerIdAndPortfolioIdIsNull(any())).thenAnswer(inv ->
                Optional.ofNullable(store.get(inv.getArgument(0) + "|null")));
        when(repository.save(any())).thenAnswer(inv -> {
            ResumePreference row = inv.getArgument(0);
            if (row.getId() == null) row.setId(UUID.randomUUID());
            store.values().removeIf(r -> r == row);
            store.put(row.getOwnerId() + "|" + row.getPortfolioId(), row);
            return row;
        });
        Portfolio def = new Portfolio();
        def.setId(aliceDefault);
        def.setOwnerId(alice);
        def.setDefault(true);
        when(scopeService.defaultPortfolio(alice)).thenReturn(def);
        when(scopeService.defaultPortfolio(bob)).thenReturn(null);
    }

    @AfterEach
    void tearDown() {
        PortfolioContext.clear();
    }

    private void scope(UUID owner, UUID portfolioId, boolean isDefault) {
        PortfolioContext.set(new PortfolioContext.Scope(owner, portfolioId, isDefault, false));
    }

    @Test
    void defaultsWhenUnset() {
        PreferenceDto dto = service.get(alice);
        assertEquals(aliceDefault, dto.portfolioId());
        assertEquals("classic", dto.template());
        assertEquals(ResumePreferenceService.SECTIONS, dto.sectionOrder());
        assertEquals(List.of(), dto.hiddenSections());
        assertEquals(List.of("classic", "modern", "minimal"), dto.availableTemplates());
    }

    @Test
    void updatePersistsAndNormalizes() {
        PreferenceDto dto = service.update(alice, new UpdateRequest(
                " Modern ", List.of("experience", "skills"), List.of("credentials", "summary")));
        assertEquals("modern", dto.template());
        // Omitted sections appended in default order.
        assertEquals(List.of("experience", "skills", "summary", "projects",
                "education", "credentials"), dto.sectionOrder());
        // Hidden returned in canonical section order.
        assertEquals(List.of("summary", "credentials"), dto.hiddenSections());
        assertEquals(dto, service.get(alice));
    }

    @Test
    void nullFieldsResetToDefaults() {
        service.update(alice, new UpdateRequest("minimal",
                List.of("education"), List.of("skills")));
        PreferenceDto dto = service.update(alice, new UpdateRequest(null, null, null));
        assertEquals("classic", dto.template());
        assertEquals(ResumePreferenceService.SECTIONS, dto.sectionOrder());
        assertEquals(List.of(), dto.hiddenSections());
    }

    @Test
    void validationRejectsUnknownAndDuplicates() {
        assertThrows(BadRequestException.class, () -> service.update(alice,
                new UpdateRequest("fancy", null, null)));
        assertThrows(BadRequestException.class, () -> service.update(alice,
                new UpdateRequest(null, List.of("skills", "nope"), null)));
        assertThrows(BadRequestException.class, () -> service.update(alice,
                new UpdateRequest(null, List.of("skills", "Skills"), null)));
        assertThrows(BadRequestException.class, () -> service.update(alice,
                new UpdateRequest(null, null, List.of("hobbies"))));
        assertThrows(BadRequestException.class, () -> service.update(alice,
                new UpdateRequest(null, null, List.of("skills", "skills"))));
        assertTrue(store.isEmpty(), "invalid update must not persist");
    }

    @Test
    void isolationBetweenUsersAndPortfolios() {
        scope(alice, aliceDefault, true);
        service.update(alice, new UpdateRequest("modern", null, List.of("skills")));
        scope(alice, aliceSecond, false);
        PreferenceDto second = service.get(alice);
        assertEquals("classic", second.template());
        assertEquals(List.of(), second.hiddenSections());
        service.update(alice, new UpdateRequest("minimal", null, null));
        scope(alice, aliceDefault, true);
        assertEquals("modern", service.get(alice).template());

        PortfolioContext.clear();
        PreferenceDto bobs = service.get(bob);
        assertEquals("classic", bobs.template());
        assertNull(bobs.portfolioId());
        service.update(bob, new UpdateRequest("minimal", null, List.of("projects")));
        scope(alice, aliceDefault, true);
        assertEquals("modern", service.get(alice).template());
        assertEquals(List.of("skills"), service.get(alice).hiddenSections());
    }

    @Test
    void legacyNullPortfolioRowIsReadAndAdoptedIntoDefault() {
        ResumePreference legacy = new ResumePreference();
        legacy.setId(UUID.randomUUID());
        legacy.setOwnerId(alice);
        legacy.setPortfolioId(null);
        legacy.setTemplate("minimal");
        legacy.setSectionOrder("skills,summary,experience,projects,education,credentials");
        legacy.setHiddenSections("projects");
        store.put(alice + "|null", legacy);

        assertEquals("minimal", service.get(alice).template());
        service.update(alice, new UpdateRequest("modern", null, null));
        assertEquals(1, store.size());
        assertEquals(aliceDefault, legacy.getPortfolioId());
        assertEquals("modern", service.get(alice).template());
    }
}
