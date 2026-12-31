package com.raviranjan.os.phase5;

import com.raviranjan.os.common.PageResponse;
import com.raviranjan.os.domain.entity.Article;
import com.raviranjan.os.domain.entity.BusinessPortfolio;
import com.raviranjan.os.domain.entity.Organization;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.Project;
import com.raviranjan.os.domain.entity.SocialFollow;
import com.raviranjan.os.domain.entity.SocialPost;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.ArticleStatus;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationVisibility;
import com.raviranjan.os.domain.enums.ProfileVisibility;
import com.raviranjan.os.domain.enums.ProjectStatus;
import com.raviranjan.os.domain.enums.SocialEnums.SocialPostType;
import com.raviranjan.os.domain.enums.SocialEnums.SocialVisibility;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.search.SearchDtos.SearchResultDto;
import com.raviranjan.os.repository.ArticleRepository;
import com.raviranjan.os.repository.BusinessPortfolioRepository;
import com.raviranjan.os.repository.OrganizationRepository;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.SocialPostRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.service.SearchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 5 search against a real (H2) database: the portable JPQL
 * queries, visibility rules, merged pagination and suggestions.
 * Postgres trigram/FTS indexes (V24) are acceleration only.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:phase5search;DB_CLOSE_DELAY=-1;NON_KEYWORDS=INTERVAL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "spring.jpa.show-sql=false"
})
class SearchRepositoryTest {

    @Autowired TestEntityManager em;
    @Autowired UserRepository users;
    @Autowired ProfileRepository profiles;
    @Autowired OrganizationRepository organizations;
    @Autowired BusinessPortfolioRepository businesses;
    @Autowired ProjectRepository projects;
    @Autowired SocialPostRepository posts;
    @Autowired ArticleRepository articles;

    SearchService search;
    UUID aliceId, bobId, privateId;

    private User user(String username, String displayName, UserStatus status) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(username + "@example.com");
        u.setPasswordHash("x");
        u.setDisplayName(displayName);
        u.setStatus(status);
        em.persist(u);
        return u;
    }

    private void profile(UUID ownerId, String fullName, String headline,
                         ProfileVisibility visibility) {
        Profile p = new Profile();
        p.setOwnerId(ownerId);
        p.setFullName(fullName);
        p.setHeadline(headline);
        p.setBio("Bio of " + fullName + " building search systems");
        p.setProfileVisibility(visibility);
        em.persist(p);
    }

    private void project(UUID ownerId, String slug, String title, ProjectStatus status) {
        Project pr = new Project();
        pr.setOwnerId(ownerId);
        pr.setSlug(slug);
        pr.setTitle(title);
        pr.setShortSummary("Summary of " + title);
        pr.setFullDescription("Description of " + title);
        pr.setStatus(status);
        em.persist(pr);
    }

    private void article(UUID ownerId, String slug, String title, ArticleStatus status) {
        Article a = new Article();
        a.setOwnerId(ownerId);
        a.setSlug(slug);
        a.setTitle(title);
        a.setSummary("Summary of " + title);
        a.setContent("Content of " + title);
        a.setStatus(status);
        em.persist(a);
    }

    private void business(UUID ownerId, String slug, String name,
                          boolean published, boolean snapshot) {
        BusinessPortfolio b = new BusinessPortfolio();
        b.setOwnerId(ownerId);
        b.setSlug(slug);
        b.setName(name);
        b.setTagline("Search services studio");
        b.setAbout("About " + name);
        if (published) b.setPublishedAt(Instant.now());
        if (snapshot) b.setPublishedSnapshot("{}");
        em.persist(b);
    }

    private SocialPost post(UUID authorId, String body, SocialVisibility visibility) {
        SocialPost p = new SocialPost();
        p.setAuthorId(authorId);
        p.setType(SocialPostType.TEXT);
        p.setBody(body);
        p.setVisibility(visibility);
        em.persist(p);
        return p;
    }

    @BeforeEach
    void setUp() {
        search = new SearchService(users, profiles, organizations, businesses, projects, posts, articles);

        User alice = user("alice", "Alice Dev", UserStatus.ACTIVE);
        User bob = user("bob", "Bob Builder", UserStatus.ACTIVE);
        User priv = user("priv", "Private Person", UserStatus.ACTIVE);
        User gone = user("gone", "Gone User", UserStatus.SUSPENDED);
        aliceId = alice.getId(); bobId = bob.getId(); privateId = priv.getId();
        profile(aliceId, "Alice Searcher", "Search engineer", ProfileVisibility.PUBLIC);
        profile(bobId, "Bob Builder", "Java developer", ProfileVisibility.PUBLIC);
        profile(privateId, "Private Searcher", "Search engineer", ProfileVisibility.PRIVATE);
        profile(gone.getId(), "Gone Searcher", "Search engineer", ProfileVisibility.PUBLIC);

        Organization pub = new Organization();
        pub.setSlug("searchly"); pub.setName("Searchly Labs");
        pub.setDescription("Search infrastructure"); pub.setVisibility(OrganizationVisibility.PUBLIC);
        pub.setCreatedById(aliceId); em.persist(pub);
        Organization hidden = new Organization();
        hidden.setSlug("search-secret"); hidden.setName("Search Secret");
        hidden.setVisibility(OrganizationVisibility.PRIVATE);
        hidden.setCreatedById(aliceId); em.persist(hidden);

        // one business per owner (unique owner constraint)
        business(aliceId, "search-studio", "Search Studio", true, true);
        business(bobId, "search-draft-biz", "Search Draft Business", false, false);
        business(privateId, "search-half-biz", "Search Half Business", true, false);

        project(aliceId, "search-engine", "Search Engine", ProjectStatus.PUBLISHED);
        project(aliceId, "search-draft", "Search Draft", ProjectStatus.DRAFT);
        project(privateId, "search-private", "Search Private Project", ProjectStatus.PUBLISHED);
        project(null, "search-legacy", "Search Legacy Project", ProjectStatus.PUBLISHED);

        article(aliceId, "search-guide", "Search Guide", ArticleStatus.PUBLISHED);
        article(aliceId, "search-notes", "Search Notes", ArticleStatus.DRAFT);
        article(privateId, "search-hidden", "Search Hidden Article", ArticleStatus.PUBLISHED);

        post(aliceId, "search tips for everyone", SocialVisibility.PUBLIC);
        post(aliceId, "search secrets for followers", SocialVisibility.FOLLOWERS);
        post(privateId, "search post by private user", SocialVisibility.PUBLIC);

        em.flush();
        em.clear();
    }

    private List<String> titles(PageResponse<SearchResultDto> page) {
        return page.getContent().stream().map(SearchResultDto::title).toList();
    }

    @Test
    void peopleSearchExcludesPrivateAndInactive() {
        PageResponse<SearchResultDto> page = search.search(null, "search", "people", 0, 20);
        // Alice (name/headline) + Bob (bio mentions search); private and
        // suspended users with matching profiles are excluded.
        assertEquals(2, page.getTotalElements());
        assertTrue(titles(page).contains("Alice Searcher"));
        assertFalse(titles(page).contains("Private Searcher"));
        assertFalse(titles(page).contains("Gone Searcher"));
        assertTrue(page.getContent().stream()
                .anyMatch(r -> "/u/alice".equals(r.url())));
        // exact username ranks and finds bob via profile/headline fields too
        assertEquals(List.of("Bob Builder"), titles(search.search(null, "bob", "people", 0, 20)));
        assertTrue(search.search(null, "priv", "people", 0, 20).getContent().isEmpty());
    }

    @Test
    void organizationSearchPublicOnly() {
        PageResponse<SearchResultDto> page =
                search.search(null, "search", "organizations", 0, 20);
        assertEquals(List.of("Searchly Labs"), titles(page));
        assertEquals("/org/searchly", page.getContent().get(0).url());
    }

    @Test
    void businessSearchPublishedOnly() {
        PageResponse<SearchResultDto> page =
                search.search(null, "search", "businesses", 0, 20);
        // published+snapshot only: draft and publishedAt-without-snapshot excluded
        assertEquals(List.of("Search Studio"), titles(page));
        SearchResultDto hit = page.getContent().get(0);
        assertEquals("BUSINESSES", hit.type());
        assertEquals("/b/search-studio", hit.url());
        assertTrue(hit.subtitle().contains("Search services studio"));
        // alias + exact slug, and it joins the merged "all" results/suggestions
        assertEquals(List.of("Search Studio"),
                titles(search.search(null, "search-studio", "business", 0, 20)));
        assertTrue(titles(search.search(null, "search", "all", 0, 20))
                .contains("Search Studio"));
        assertTrue(search.suggestions(null, "search studio", 8).stream()
                .anyMatch(s -> "/b/search-studio".equals(s.url())));
    }

    @Test
    void projectAndArticleSearchPublishedAndOwnerVisibility() {
        List<String> projectTitles = titles(search.search(null, "search", "projects", 0, 20));
        assertTrue(projectTitles.contains("Search Engine"));
        assertTrue(projectTitles.contains("Search Legacy Project"));
        assertFalse(projectTitles.contains("Search Draft"));
        assertFalse(projectTitles.contains("Search Private Project"));

        List<String> articleTitles = titles(search.search(null, "search", "articles", 0, 20));
        assertEquals(List.of("Search Guide"), articleTitles);
    }

    @Test
    void postSearchVisibilityAnonymousFollowerAuthor() {
        // anonymous + non-follower: public post only, private author's excluded
        assertEquals(1, search.search(null, "search", "posts", 0, 20).getTotalElements());
        assertEquals(1, search.search(bobId, "search", "posts", 0, 20).getTotalElements());
        // author sees own followers post
        assertEquals(2, search.search(aliceId, "search", "posts", 0, 20).getTotalElements());
        // follower sees it too
        em.persist(new SocialFollow(new SocialFollow.Id(bobId, aliceId)));
        em.flush(); em.clear();
        PageResponse<SearchResultDto> followerPage =
                search.search(bobId, "search", "posts", 0, 20);
        assertEquals(2, followerPage.getTotalElements());
        assertTrue(titles(followerPage).stream()
                .anyMatch(t -> t.contains("secrets for followers")));
    }

    @Test
    void mergedSearchPaginationAndSuggestions() {
        PageResponse<SearchResultDto> first = search.search(null, "search", "all", 0, 3);
        PageResponse<SearchResultDto> second = search.search(null, "search", "all", 1, 3);
        // 2 people + searchly + search studio + 2 projects + 1 post + 1 article = 8
        assertEquals(8, first.getTotalElements());
        assertEquals(3, first.getContent().size());
        assertEquals(3, second.getContent().size());
        assertEquals(3, first.getTotalPages());
        List<UUID> firstIds = first.getContent().stream().map(SearchResultDto::id).toList();
        assertTrue(second.getContent().stream().map(SearchResultDto::id)
                .noneMatch(firstIds::contains));

        var suggestions = search.suggestions(null, "search", 4);
        assertEquals(4, suggestions.size());
        assertTrue(suggestions.stream().allMatch(s -> s.url() != null && s.label() != null));
        assertTrue(search.suggestions(null, "  ", 4).isEmpty());
        assertEquals(0, search.search(null, "", "all", 0, 20).getTotalElements());
    }

    @Test
    void likeWildcardsAreEscapedNotInterpreted() {
        // '%' must not act as a wildcard matching everything
        assertEquals(0, search.search(null, "%", "all", 0, 20).getTotalElements());
        assertEquals(0, search.search(null, "_earch", "people", 0, 20).getTotalElements());
    }
}
