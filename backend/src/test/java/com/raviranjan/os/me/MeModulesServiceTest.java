package com.raviranjan.os.me;

import com.raviranjan.os.domain.entity.Article;
import com.raviranjan.os.domain.entity.IntegrationAccount;
import com.raviranjan.os.domain.enums.ArticleStatus;
import com.raviranjan.os.domain.enums.ProviderType;
import com.raviranjan.os.dto.me.MeArticleDto;
import com.raviranjan.os.dto.me.MeDsaNoteDto;
import com.raviranjan.os.dto.me.MeDsaProblemDto;
import com.raviranjan.os.dto.me.MeIntegrationDto;
import com.raviranjan.os.dto.me.MeLabDto;
import com.raviranjan.os.dto.me.MeResearchDto;
import com.raviranjan.os.dto.me.MeStoryDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.ArticleRepository;
import com.raviranjan.os.repository.ContributionStoryRepository;
import com.raviranjan.os.repository.DsaNoteRepository;
import com.raviranjan.os.repository.DsaProblemRepository;
import com.raviranjan.os.repository.IntegrationAccountRepository;
import com.raviranjan.os.repository.LabExperimentRepository;
import com.raviranjan.os.repository.ResearchRepository;
import com.raviranjan.os.service.MeModulesService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Phase 10 owner-scoped modules: isolation (cross-user = 404) for
 * articles/lab/research/DSA/stories, slug generation + global-uniqueness
 * suffixing, article publish stamping, DSA-note problem ownership, and
 * owner-scoped integration upsert. Service-level Mockito style, like
 * MeContentServiceTest.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MeModulesServiceTest {

    @Mock ArticleRepository articleRepository;
    @Mock LabExperimentRepository labRepository;
    @Mock ResearchRepository researchRepository;
    @Mock DsaProblemRepository dsaProblemRepository;
    @Mock DsaNoteRepository dsaNoteRepository;
    @Mock ContributionStoryRepository storyRepository;
    @Mock IntegrationAccountRepository integrationRepository;

    MeModulesService service;
    UUID aliceId;
    UUID bobId;

    @BeforeEach
    void setUp() {
        service = new MeModulesService(articleRepository, labRepository, researchRepository,
                dsaProblemRepository, dsaNoteRepository, storyRepository, integrationRepository);
        aliceId = UUID.randomUUID();
        bobId = UUID.randomUUID();
    }

    // ---------------------------------------------------------------
    // Isolation: Bob cannot read / update / delete Alice's rows.
    // ---------------------------------------------------------------

    @Test
    void userCannotReadUpdateOrDeleteAnotherUsersArticle() {
        UUID id = UUID.randomUUID();
        when(articleRepository.findByIdAndOwnerIdAndDeletedAtIsNull(id, bobId))
                .thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getArticle(bobId, id));
        assertThrows(ResourceNotFoundException.class,
                () -> service.updateArticle(bobId, id, articleDto()));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteArticle(bobId, id));
        verify(articleRepository, never()).save(any());
        verify(articleRepository, never()).delete(any(Article.class));
    }

    @Test
    void userCannotReadUpdateOrDeleteAnotherUsersLabResearchDsaAndStory() {
        UUID id = UUID.randomUUID();
        when(labRepository.findByIdAndOwnerId(id, bobId)).thenReturn(Optional.empty());
        when(researchRepository.findByIdAndOwnerId(id, bobId)).thenReturn(Optional.empty());
        when(dsaProblemRepository.findByIdAndOwnerId(id, bobId)).thenReturn(Optional.empty());
        when(dsaNoteRepository.findByIdAndOwnerId(id, bobId)).thenReturn(Optional.empty());
        when(storyRepository.findByIdAndOwnerId(id, bobId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.getLab(bobId, id));
        assertThrows(ResourceNotFoundException.class, () -> service.updateLab(bobId, id, labDto()));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteLab(bobId, id));

        assertThrows(ResourceNotFoundException.class, () -> service.getResearch(bobId, id));
        assertThrows(ResourceNotFoundException.class,
                () -> service.updateResearch(bobId, id, researchDto()));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteResearch(bobId, id));

        assertThrows(ResourceNotFoundException.class, () -> service.getDsaProblem(bobId, id));
        assertThrows(ResourceNotFoundException.class,
                () -> service.updateDsaProblem(bobId, id, dsaProblemDto()));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteDsaProblem(bobId, id));

        assertThrows(ResourceNotFoundException.class, () -> service.getDsaNote(bobId, id));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteDsaNote(bobId, id));

        assertThrows(ResourceNotFoundException.class, () -> service.getStory(bobId, id));
        assertThrows(ResourceNotFoundException.class,
                () -> service.updateStory(bobId, id, storyDto()));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteStory(bobId, id));

        verify(labRepository, never()).save(any());
        verify(researchRepository, never()).save(any());
        verify(dsaProblemRepository, never()).save(any());
        verify(storyRepository, never()).save(any());
        verify(labRepository, never()).delete(any());
        verify(researchRepository, never()).delete(any());
        verify(dsaProblemRepository, never()).delete(any());
        verify(storyRepository, never()).delete(any());
    }

    @Test
    void dsaNoteCannotAttachToAnotherUsersProblem() {
        UUID alicesProblemId = UUID.randomUUID();
        when(dsaProblemRepository.findByIdAndOwnerId(alicesProblemId, bobId))
                .thenReturn(Optional.empty());
        MeDsaNoteDto dto = new MeDsaNoteDto(null, alicesProblemId, "Two pointers",
                "O(n)", "O(1)", "code", "why");
        assertThrows(ResourceNotFoundException.class, () -> service.createDsaNote(bobId, dto));
        verify(dsaNoteRepository, never()).save(any());
    }

    // ---------------------------------------------------------------
    // Creation: owner from principal, slug, publish stamping
    // ---------------------------------------------------------------

    @Test
    void createdArticleIsOwnedSlugifiedAndPublishStampsPublishedAt() {
        when(articleRepository.existsBySlug(anyString())).thenReturn(false);
        when(articleRepository.save(any(Article.class))).thenAnswer(inv -> {
            Article a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });
        MeArticleDto dto = new MeArticleDto(null, null, "Hello, Shilp World!", "s",
                "one two three", null, "PUBLISHED", null, null);
        MeArticleDto created = service.createArticle(aliceId, dto);
        assertEquals("hello-shilp-world", created.slug());
        assertEquals("PUBLISHED", created.status());
        assertNotNull(created.publishedAt(), "publishing must stamp publishedAt");
        assertEquals(1, created.readingTimeMinutes());
        ArgumentCaptor<Article> captor = ArgumentCaptor.forClass(Article.class);
        verify(articleRepository).save(captor.capture());
        assertEquals(aliceId, captor.getValue().getOwnerId());
        assertEquals(ArticleStatus.PUBLISHED, captor.getValue().getStatus());
    }

    @Test
    void slugIsSuffixedUntilGloballyFree() {
        when(articleRepository.existsBySlug("hello-world")).thenReturn(true);
        when(articleRepository.existsBySlug("hello-world-2")).thenReturn(true);
        when(articleRepository.existsBySlug("hello-world-3")).thenReturn(false);
        when(articleRepository.save(any(Article.class))).thenAnswer(inv -> inv.getArgument(0));
        MeArticleDto created = service.createArticle(aliceId,
                new MeArticleDto(null, null, "Hello World", null, "body",
                        null, null, null, 5));
        assertEquals("hello-world-3", created.slug());
        assertEquals("DRAFT", created.status(), "status defaults to DRAFT");
        assertNull(created.publishedAt());
    }

    @Test
    void invalidStatusAndProgressAreRejected() {
        assertThrows(BadRequestException.class, () -> service.createArticle(aliceId,
                new MeArticleDto(null, null, "T", null, "b", null, "LIVE", null, null)));
        assertThrows(BadRequestException.class, () -> service.createLab(aliceId,
                new MeLabDto(null, null, "T", null, null, null, null, 101,
                        null, null, null, null, null)));
        verify(articleRepository, never()).save(any());
        verify(labRepository, never()).save(any());
    }

    // ---------------------------------------------------------------
    // Integrations: owner-scoped upsert, provider allowlist, no credentials
    // ---------------------------------------------------------------

    @Test
    void integrationUpsertIsOwnerScopedAndDerivesProfileUrl() {
        when(integrationRepository.findByOwnerIdAndProvider(aliceId, ProviderType.GITHUB))
                .thenReturn(Optional.empty());
        when(integrationRepository.save(any(IntegrationAccount.class))).thenAnswer(inv -> {
            IntegrationAccount a = inv.getArgument(0);
            if (a.getId() == null) a.setId(UUID.randomUUID());
            return a;
        });
        MeIntegrationDto created = service.upsertIntegration(aliceId, "github",
                new MeIntegrationDto.UpsertRequest("https://github.com/alice-dev/", null));
        assertEquals("GITHUB", created.provider());
        assertEquals("alice-dev", created.accountIdentifier());
        assertTrue(created.enabled());
        assertEquals("https://github.com/alice-dev", created.profileUrl());
        ArgumentCaptor<IntegrationAccount> captor =
                ArgumentCaptor.forClass(IntegrationAccount.class);
        verify(integrationRepository).save(captor.capture());
        assertEquals(aliceId, captor.getValue().getOwnerId());
        assertNull(captor.getValue().getCredentialsEncrypted(),
                "upsert must never write credentials");
    }

    @Test
    void integrationUpsertUpdatesOnlyCallersRow() {
        IntegrationAccount bobs = new IntegrationAccount();
        bobs.setId(UUID.randomUUID());
        bobs.setOwnerId(bobId);
        bobs.setProvider(ProviderType.LEETCODE);
        bobs.setAccountIdentifier("bob-lc");
        // Alice has no LeetCode row yet: her upsert creates her own and
        // must not touch Bob's (lookup is owner-scoped).
        when(integrationRepository.findByOwnerIdAndProvider(aliceId, ProviderType.LEETCODE))
                .thenReturn(Optional.empty());
        when(integrationRepository.save(any(IntegrationAccount.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        MeIntegrationDto dto = service.upsertIntegration(aliceId, "LEETCODE",
                new MeIntegrationDto.UpsertRequest("@alice-lc", false));
        assertEquals("alice-lc", dto.accountIdentifier());
        assertFalse(dto.enabled());
        assertEquals("https://leetcode.com/u/alice-lc", dto.profileUrl());
        assertEquals("bob-lc", bobs.getAccountIdentifier(), "Bob's row untouched");
        verify(integrationRepository, never())
                .findByOwnerIdAndProvider(eq(bobId), any());
    }

    @Test
    void integrationRejectsNonConnectableProvidersAndMissingDeleteIs404() {
        assertThrows(BadRequestException.class, () -> service.upsertIntegration(aliceId,
                "WHATSAPP", new MeIntegrationDto.UpsertRequest("x", true)));
        assertThrows(BadRequestException.class, () -> service.upsertIntegration(aliceId,
                "TWITTER", new MeIntegrationDto.UpsertRequest("x", true)));
        when(integrationRepository.findByOwnerIdAndProvider(bobId, ProviderType.GFG))
                .thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> service.deleteIntegration(bobId, "GFG"));
        verify(integrationRepository, never()).save(any());
        verify(integrationRepository, never()).delete(any());
    }

    // ---------------------------------------------------------------
    // DTO fixtures
    // ---------------------------------------------------------------

    private MeArticleDto articleDto() {
        return new MeArticleDto(null, null, "Title", null, "body", null, null, null, null);
    }

    private MeLabDto labDto() {
        return new MeLabDto(null, null, "Lab", "obj", "desc", null, null, null,
                null, null, null, null, null);
    }

    private MeResearchDto researchDto() {
        return new MeResearchDto(null, null, "Paper", "abs", "Alice", null,
                null, null, null, null, null, null, null);
    }

    private MeDsaProblemDto dsaProblemDto() {
        return new MeDsaProblemDto(null, "LEETCODE", "1", "Two Sum", null, "EASY", null);
    }

    private MeStoryDto storyDto() {
        return new MeStoryDto(null, "owner/repo", "Fix", "did", null, "bug",
                null, null, null, null, null, null);
    }
}
