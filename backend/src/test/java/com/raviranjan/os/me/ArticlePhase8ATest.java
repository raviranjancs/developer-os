package com.raviranjan.os.me;

import com.raviranjan.os.domain.entity.Article;
import com.raviranjan.os.domain.entity.ArticleTag;
import com.raviranjan.os.domain.entity.Portfolio;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.ArticleStatus;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import com.raviranjan.os.domain.enums.ProfileVisibility;
import com.raviranjan.os.dto.me.MeArticleDto;
import com.raviranjan.os.dto.writing.ArticleResponse;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.mapper.ArticleMapper;
import com.raviranjan.os.repository.ArticleRepository;
import com.raviranjan.os.repository.ArticleTagRepository;
import com.raviranjan.os.repository.PortfolioRepository;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.service.MeModulesService;
import com.raviranjan.os.service.PortfolioContext;
import com.raviranjan.os.service.PublicArticleService;
import com.raviranjan.os.service.impl.ArticleServiceImpl;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Phase 8A articles: tags via the Me payload (create/replace/clear,
 * null = unchanged, validation), draft/publish status, and the public
 * username+slug read (published only, isolation, private/locked 404).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ArticlePhase8ATest {

    @Mock ArticleRepository articleRepository;
    @Mock ArticleTagRepository tagRepository;
    @Mock UserRepository userRepository;
    @Mock ProfileRepository profileRepository;
    @Mock PortfolioRepository portfolioRepository;

    MeModulesService meService;
    PublicArticleService publicService;
    UUID alice;
    UUID bob;
    final Map<String, ArticleTag> tagsBySlug = new HashMap<>();

    @BeforeEach
    void setUp() {
        alice = UUID.randomUUID();
        bob = UUID.randomUUID();
        meService = new MeModulesService(articleRepository, tagRepository,
                null, null, null, null, null, null);
        publicService = new PublicArticleService(userRepository, articleRepository,
                profileRepository, portfolioRepository, new ArticleMapper());
        when(articleRepository.save(any())).thenAnswer(inv -> {
            Article a = inv.getArgument(0);
            if (a.getId() == null) a.setId(UUID.randomUUID());
            return a;
        });
        when(tagRepository.findBySlugIn(any())).thenAnswer(inv -> {
            java.util.Collection<String> slugs = inv.getArgument(0);
            return tagsBySlug.values().stream()
                    .filter(t -> slugs.contains(t.getSlug())).toList();
        });
        when(tagRepository.save(any())).thenAnswer(inv -> {
            ArticleTag t = inv.getArgument(0);
            if (t.getId() == null) t.setId(UUID.randomUUID());
            tagsBySlug.put(t.getSlug(), t);
            return t;
        });
    }

    @AfterEach
    void tearDown() {
        PortfolioContext.clear();
    }

    private MeArticleDto dto(String status, List<String> tags) {
        return new MeArticleDto(null, null, "Hello World", "s", "body text",
                null, status, null, null, tags);
    }

    @Test
    void tagsCreatedDedupedAndReturnedSorted() {
        MeArticleDto created = meService.createArticle(alice,
                dto("DRAFT", List.of(" Java ", "spring boot", "JAVA", "")));
        assertEquals("DRAFT", created.status());
        assertNull(created.publishedAt());
        assertEquals(List.of("Java", "spring boot"), created.tags());
        assertEquals(2, tagsBySlug.size());
        assertTrue(tagsBySlug.containsKey("spring-boot"));
    }

    @Test
    void tagsReplaceClearAndNullKeepsExisting() {
        MeArticleDto created = meService.createArticle(alice,
                dto("PUBLISHED", List.of("java")));
        assertNotNull(created.publishedAt(), "publishing stamps publishedAt");
        Article stored = new Article();
        stored.setId(created.id());
        stored.setOwnerId(alice);
        stored.setSlug(created.slug());
        stored.setTitle("Hello World");
        stored.setContent("body");
        stored.setStatus(ArticleStatus.PUBLISHED);
        stored.setTags(new java.util.HashSet<>(tagsBySlug.values()));
        when(articleRepository.findByIdAndOwnerIdAndDeletedAtIsNull(created.id(), alice))
                .thenReturn(Optional.of(stored));

        // null tags (older client) must not wipe existing tags.
        MeArticleDto kept = meService.updateArticle(alice, created.id(),
                dto("PUBLISHED", null));
        assertEquals(List.of("java"), kept.tags());
        // Replacement reuses the global tag row for an existing slug.
        MeArticleDto replaced = meService.updateArticle(alice, created.id(),
                dto("DRAFT", List.of("Java", "rust")));
        assertEquals(List.of("java", "rust"), replaced.tags());
        assertEquals("DRAFT", replaced.status());
        // Empty list clears.
        MeArticleDto cleared = meService.updateArticle(alice, created.id(),
                dto("DRAFT", List.of()));
        assertEquals(List.of(), cleared.tags());
    }

    @Test
    void tagValidation() {
        assertThrows(BadRequestException.class, () -> meService.createArticle(alice,
                dto("DRAFT", List.of("!!!"))));
        assertThrows(BadRequestException.class, () -> meService.createArticle(alice,
                dto("DRAFT", List.of("x".repeat(51)))));
        List<String> eleven = java.util.stream.IntStream.range(0, 11)
                .mapToObj(i -> "tag" + i).toList();
        assertThrows(BadRequestException.class, () -> meService.createArticle(alice,
                dto("DRAFT", eleven)));
        assertThrows(BadRequestException.class, () -> meService.createArticle(alice,
                dto("LIVE", null)));
    }

    @Test
    void crossUserArticleIs404() {
        UUID id = UUID.randomUUID();
        when(articleRepository.findByIdAndOwnerIdAndDeletedAtIsNull(id, bob))
                .thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> meService.updateArticle(bob, id, dto("PUBLISHED", List.of("x"))));
    }

    // ---------------------------------------------------------------
    // Public username + slug
    // ---------------------------------------------------------------

    private User user(UUID id, String username) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setEmail(username + "@example.com");
        return u;
    }

    private Article article(UUID owner, ArticleStatus status) {
        Article a = new Article();
        a.setId(UUID.randomUUID());
        a.setOwnerId(owner);
        a.setSlug("hello-world");
        a.setTitle("Hello World");
        a.setContent("body");
        a.setStatus(status);
        ArticleTag tag = new ArticleTag();
        tag.setName("java");
        tag.setSlug("java");
        a.setTags(new java.util.HashSet<>(List.of(tag)));
        return a;
    }

    @Test
    void publicArticlePublishedOnlyWithTagsAndAuthor() {
        when(userRepository.findByUsernameIgnoreCase("alice"))
                .thenReturn(Optional.of(user(alice, "alice")));
        when(articleRepository.findByOwnerIdAndSlugIgnoreCaseAndStatusAndDeletedAtIsNull(
                alice, "hello-world", ArticleStatus.PUBLISHED))
                .thenReturn(Optional.of(article(alice, ArticleStatus.PUBLISHED)));
        when(profileRepository.findByOwnerIdOrderByCreatedAtAsc(alice))
                .thenReturn(List.of());

        ArticleResponse response = publicService.getPublished("alice", "hello-world");
        assertEquals("alice", response.getAuthorUsername());
        assertEquals(ArticleStatus.PUBLISHED, response.getStatus());
        assertEquals(java.util.Set.of("java"), response.getTags());
    }

    @Test
    void publicArticleDraftUnknownAndOtherUserAre404() {
        when(userRepository.findByUsernameIgnoreCase("alice"))
                .thenReturn(Optional.of(user(alice, "alice")));
        // Draft: the PUBLISHED-only query finds nothing.
        when(articleRepository.findByOwnerIdAndSlugIgnoreCaseAndStatusAndDeletedAtIsNull(
                eq(alice), eq("hello-world"), eq(ArticleStatus.PUBLISHED)))
                .thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> publicService.getPublished("alice", "hello-world"));
        // Bob's username cannot reach Alice's slug.
        when(userRepository.findByUsernameIgnoreCase("bob"))
                .thenReturn(Optional.of(user(bob, "bob")));
        when(articleRepository.findByOwnerIdAndSlugIgnoreCaseAndStatusAndDeletedAtIsNull(
                eq(bob), eq("hello-world"), eq(ArticleStatus.PUBLISHED)))
                .thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> publicService.getPublished("bob", "hello-world"));
        when(userRepository.findByUsernameIgnoreCase("ghost"))
                .thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> publicService.getPublished("ghost", "hello-world"));
    }

    @Test
    void publicArticlePrivateProfileAndLockedPortfolioAre404() {
        when(userRepository.findByUsernameIgnoreCase("alice"))
                .thenReturn(Optional.of(user(alice, "alice")));
        Article a = article(alice, ArticleStatus.PUBLISHED);
        when(articleRepository.findByOwnerIdAndSlugIgnoreCaseAndStatusAndDeletedAtIsNull(
                alice, "hello-world", ArticleStatus.PUBLISHED))
                .thenReturn(Optional.of(a));
        Profile profile = new Profile();
        profile.setOwnerId(alice);
        profile.setProfileVisibility(ProfileVisibility.PRIVATE);
        when(profileRepository.findByOwnerIdOrderByCreatedAtAsc(alice))
                .thenReturn(List.of(profile));
        assertThrows(ResourceNotFoundException.class,
                () -> publicService.getPublished("alice", "hello-world"));

        profile.setProfileVisibility(ProfileVisibility.PUBLIC);
        UUID portfolioId = UUID.randomUUID();
        a.setPortfolioId(portfolioId);
        Portfolio locked = new Portfolio();
        locked.setId(portfolioId);
        locked.setOwnerId(alice);
        locked.setStatus(PortfolioStatus.LOCKED);
        when(portfolioRepository.findById(portfolioId)).thenReturn(Optional.of(locked));
        assertThrows(ResourceNotFoundException.class,
                () -> publicService.getPublished("alice", "hello-world"));
    }

    @Test
    void legacyPublicSlugAndListNeverExposeDrafts() {
        ArticleServiceImpl legacy = new ArticleServiceImpl(
                articleRepository, null, null, null, new ArticleMapper());
        when(articleRepository.findBySlugAndDeletedAtIsNull("hello-world"))
                .thenReturn(Optional.of(article(alice, ArticleStatus.DRAFT)));
        assertThrows(ResourceNotFoundException.class,
                () -> legacy.getArticleBySlug("hello-world"));
        when(articleRepository.findBySlugAndDeletedAtIsNull("hello-world"))
                .thenReturn(Optional.of(article(alice, ArticleStatus.PUBLISHED)));
        assertEquals("hello-world", legacy.getArticleBySlug("hello-world").getSlug());

        org.springframework.data.domain.Pageable pageable =
                org.springframework.data.domain.PageRequest.of(0, 10);
        when(articleRepository.findByStatusAndDeletedAtIsNull(
                ArticleStatus.PUBLISHED, pageable))
                .thenReturn(org.springframework.data.domain.Page.empty(pageable));
        // Even a caller asking for DRAFT gets the published-only list.
        legacy.getArticles(ArticleStatus.DRAFT, null, pageable);
        org.mockito.Mockito.verify(articleRepository)
                .findByStatusAndDeletedAtIsNull(ArticleStatus.PUBLISHED, pageable);
    }
}
