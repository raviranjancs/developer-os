package com.raviranjan.os.service;

import com.raviranjan.os.common.PageResponse;
import com.raviranjan.os.domain.entity.Article;
import com.raviranjan.os.domain.entity.BusinessPortfolio;
import com.raviranjan.os.domain.entity.Organization;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.Project;
import com.raviranjan.os.domain.entity.SocialPost;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.ArticleStatus;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationVisibility;
import com.raviranjan.os.domain.enums.ProfileVisibility;
import com.raviranjan.os.domain.enums.ProjectStatus;
import com.raviranjan.os.domain.enums.SocialEnums.SocialVisibility;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.search.SearchDtos.SearchResultDto;
import com.raviranjan.os.dto.search.SearchDtos.SearchSuggestionDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.repository.ArticleRepository;
import com.raviranjan.os.repository.BusinessPortfolioRepository;
import com.raviranjan.os.repository.OrganizationRepository;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.SocialPostRepository;
import com.raviranjan.os.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * VEYRA Phase 5 public search across people, organizations, businesses,
 * projects, posts and articles.
 *
 * <p>Visibility is enforced in the repository queries, never by
 * filtering after the fact:
 * <ul>
 *   <li>People: ACTIVE users with a PUBLIC profile and no PRIVATE
 *       profile. Private profiles are undiscoverable here.</li>
 *   <li>Organizations: PUBLIC only.</li>
 *   <li>Businesses: published only (publishedAt + snapshot, the same
 *       gate as the public /b/{slug} page); contact fields are not
 *       searchable and never included in results.</li>
 *   <li>Projects/articles: PUBLISHED + non-deleted; owner ACTIVE with
 *       no PRIVATE profile (legacy owner-null rows included, matching
 *       the legacy public APIs).</li>
 *   <li>Posts: PUBLIC for everyone; FOLLOWERS only for the author and
 *       their followers when a viewer is authenticated.</li>
 * </ul>
 *
 * <p>Queries are portable JPQL {@code lower(...) like} with an escaped
 * pattern (no Postgres-only operators), so they run unchanged on H2
 * in tests; migration V24 adds pg_trgm/FTS indexes that accelerate
 * them on Postgres. Ranking: exact username/slug/title, then prefix,
 * then substring; newest first inside a rank. {@code type=all} merges
 * the per-category pages (fetching offset+size from each, which is
 * sufficient for a correctly ordered merged page) and reports the
 * summed total.
 */
@Service
public class SearchService {

    public static final int MAX_QUERY_LENGTH = 100;
    public static final int MAX_PAGE_SIZE = 50;
    public static final int MAX_SUGGESTIONS = 20;
    /** Deep-paging guard for the merged (type=all) fetch. */
    static final int MAX_MERGED_OFFSET = 5000;

    public enum SearchType { ALL, PEOPLE, ORGANIZATIONS, BUSINESSES, PROJECTS, POSTS, ARTICLES }

    private record Ranked(int rank, SearchResultDto dto) {}

    private final UserRepository users;
    private final ProfileRepository profiles;
    private final OrganizationRepository organizations;
    private final BusinessPortfolioRepository businesses;
    private final ProjectRepository projects;
    private final SocialPostRepository posts;
    private final ArticleRepository articles;

    public SearchService(UserRepository users, ProfileRepository profiles,
                         OrganizationRepository organizations,
                         BusinessPortfolioRepository businesses,
                         ProjectRepository projects,
                         SocialPostRepository posts,
                         ArticleRepository articles) {
        this.users = users;
        this.profiles = profiles;
        this.organizations = organizations;
        this.businesses = businesses;
        this.projects = projects;
        this.posts = posts;
        this.articles = articles;
    }

    public static SearchType parseType(String raw) {
        if (raw == null || raw.isBlank()) return SearchType.ALL;
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "ALL" -> SearchType.ALL;
            case "PEOPLE", "PERSON", "USERS", "USER" -> SearchType.PEOPLE;
            case "ORGANIZATIONS", "ORGANISATIONS", "ORGS", "ORG" -> SearchType.ORGANIZATIONS;
            case "BUSINESSES", "BUSINESS" -> SearchType.BUSINESSES;
            case "PROJECTS", "PROJECT" -> SearchType.PROJECTS;
            case "POSTS", "POST" -> SearchType.POSTS;
            case "ARTICLES", "ARTICLE" -> SearchType.ARTICLES;
            default -> throw new BadRequestException(
                    "type must be one of all, people, organizations, businesses, projects, posts, articles.");
        };
    }

    @Transactional(readOnly = true)
    public PageResponse<SearchResultDto> search(UUID viewerId, String rawQuery,
                                                String rawType, int page, int size) {
        SearchType type = parseType(rawType);
        int pageSize = Math.max(1, Math.min(MAX_PAGE_SIZE, size));
        if (page < 0) throw new BadRequestException("page must be >= 0.");
        String query = normalizeQuery(rawQuery);
        if (query == null) {
            return PageResponse.from(new PageImpl<>(List.of(),
                    PageRequest.of(page, pageSize), 0));
        }
        if (type != SearchType.ALL) {
            Page<Ranked> result = fetch(type, viewerId, query,
                    PageRequest.of(page, pageSize));
            return PageResponse.from(result.map(Ranked::dto));
        }
        long offset = (long) page * pageSize;
        if (offset > MAX_MERGED_OFFSET) {
            throw new BadRequestException("page is too deep; refine the search.");
        }
        int fetchSize = (int) offset + pageSize;
        List<Ranked> merged = new ArrayList<>();
        long total = 0;
        for (SearchType category : List.of(SearchType.PEOPLE, SearchType.ORGANIZATIONS,
                SearchType.BUSINESSES, SearchType.PROJECTS, SearchType.POSTS,
                SearchType.ARTICLES)) {
            Page<Ranked> part = fetch(category, viewerId, query,
                    PageRequest.of(0, fetchSize));
            merged.addAll(part.getContent());
            total += part.getTotalElements();
        }
        merged.sort(Comparator.comparingInt(Ranked::rank)
                .thenComparing(r -> r.dto().createdAt() == null
                        ? Instant.EPOCH : r.dto().createdAt(),
                        Comparator.reverseOrder())
                .thenComparing(r -> r.dto().type())
                .thenComparing(r -> r.dto().id().toString()));
        List<SearchResultDto> slice = merged.stream()
                .skip(offset).limit(pageSize).map(Ranked::dto).toList();
        return PageResponse.from(new PageImpl<>(slice,
                PageRequest.of(page, pageSize), total));
    }

    @Transactional(readOnly = true)
    public List<SearchSuggestionDto> suggestions(UUID viewerId, String rawQuery, int limit) {
        int capped = Math.max(1, Math.min(MAX_SUGGESTIONS, limit));
        if (normalizeQuery(rawQuery) == null) return List.of();
        return search(viewerId, rawQuery, "all", 0, capped).getContent().stream()
                .map(r -> new SearchSuggestionDto(r.type(), r.id(), r.title(),
                        r.subtitle(), r.url()))
                .toList();
    }

    // ---------------------------------------------------------------

    private Page<Ranked> fetch(SearchType type, UUID viewerId, String query,
                               PageRequest pageable) {
        String pattern = "%" + escapeLike(query) + "%";
        String prefix = escapeLike(query) + "%";
        return switch (type) {
            case PEOPLE -> people(viewerId, pattern, prefix, query, pageable);
            case ORGANIZATIONS -> organizations(pattern, prefix, query, pageable);
            case BUSINESSES -> businesses(pattern, prefix, query, pageable);
            case PROJECTS -> projects(pattern, prefix, query, pageable);
            case POSTS -> posts(viewerId, pattern, prefix, query, pageable);
            case ARTICLES -> articles(pattern, prefix, query, pageable);
            case ALL -> throw new IllegalStateException("ALL is merged by search()");
        };
    }

    private Page<Ranked> people(UUID viewerId, String pattern, String prefix, String query,
                                PageRequest pageable) {
        Page<User> page = users.searchPublicPeople(viewerId, pattern, prefix, query,
                UserStatus.ACTIVE, ProfileVisibility.PUBLIC,
                ProfileVisibility.PRIVATE, pageable);
        Map<UUID, Profile> profileByOwner = new HashMap<>();
        if (!page.isEmpty()) {
            List<UUID> ids = page.getContent().stream().map(User::getId).toList();
            for (Profile p : profiles.findByOwnerIdIn(ids)) {
                if (p.getProfileVisibility() != ProfileVisibility.PUBLIC) continue;
                profileByOwner.merge(p.getOwnerId(), p, (a, b) ->
                        a.getCreatedAt() != null && b.getCreatedAt() != null
                                && b.getCreatedAt().isBefore(a.getCreatedAt()) ? b : a);
            }
        }
        return page.map(u -> {
            Profile p = profileByOwner.get(u.getId());
            String title = firstNonBlank(p != null ? p.getFullName() : null,
                    u.getDisplayName(), u.getUsername());
            String subtitle = "@" + u.getUsername()
                    + (p != null && !isBlank(p.getHeadline())
                            ? " · " + p.getHeadline().trim() : "");
            return new Ranked(rank(query, u.getUsername(), title),
                    new SearchResultDto("PEOPLE", u.getId(), title, subtitle,
                            truncate(p != null ? p.getBio() : null, 200),
                            "/u/" + u.getUsername(),
                            httpOnly(p != null ? p.getAvatarUrl() : null),
                            u.getCreatedAt()));
        });
    }

    private Page<Ranked> organizations(String pattern, String prefix, String query,
                                       PageRequest pageable) {
        return organizations.searchPublicOrganizations(pattern, prefix, query,
                        OrganizationVisibility.PUBLIC, pageable)
                .map(o -> new Ranked(rank(query, o.getSlug(), o.getName()),
                        new SearchResultDto("ORGANIZATIONS", o.getId(), o.getName(),
                                "@" + o.getSlug()
                                        + (isBlank(o.getLocation())
                                                ? "" : " · " + o.getLocation().trim()),
                                truncate(o.getDescription(), 200),
                                "/org/" + o.getSlug(), httpOnly(o.getLogoUrl()),
                                o.getCreatedAt())));
    }

    private Page<Ranked> businesses(String pattern, String prefix, String query,
                                    PageRequest pageable) {
        return businesses.searchPublicBusinesses(pattern, prefix, query, pageable)
                .map(b -> new Ranked(rank(query, b.getSlug(), b.getName()),
                        new SearchResultDto("BUSINESSES", b.getId(), b.getName(),
                                "@" + b.getSlug()
                                        + (isBlank(b.getTagline())
                                                ? "" : " · " + b.getTagline().trim()),
                                truncate(b.getAbout(), 200),
                                "/b/" + b.getSlug(), null,
                                b.getPublishedAt() != null
                                        ? b.getPublishedAt() : b.getCreatedAt())));
    }

    private Page<Ranked> projects(String pattern, String prefix, String query,
                                  PageRequest pageable) {
        Page<Project> page = projects.searchPublicProjects(pattern, prefix, query,
                ProjectStatus.PUBLISHED, UserStatus.ACTIVE,
                ProfileVisibility.PRIVATE, pageable);
        Map<UUID, String> ownerNames = ownerUsernames(
                page.getContent().stream().map(Project::getOwnerId).toList());
        return page.map(pr -> new Ranked(rank(query, pr.getSlug(), pr.getTitle()),
                new SearchResultDto("PROJECTS", pr.getId(), pr.getTitle(),
                        subtitle(ownerNames.get(pr.getOwnerId()), pr.getCategory()),
                        truncate(pr.getShortSummary(), 200),
                        "/projects/" + pr.getSlug(),
                        httpOnly(pr.getFeaturedImageUrl()), pr.getCreatedAt())));
    }

    private Page<Ranked> posts(UUID viewerId, String pattern, String prefix,
                               String query, PageRequest pageable) {
        Page<SocialPost> page = posts.searchVisiblePosts(pattern, prefix, viewerId,
                UserStatus.ACTIVE, ProfileVisibility.PRIVATE,
                SocialVisibility.PUBLIC, pageable);
        Map<UUID, String> authorNames = ownerUsernames(
                page.getContent().stream().map(SocialPost::getAuthorId).toList());
        return page.map(p -> {
            String body = !isBlank(p.getBody()) ? p.getBody().trim()
                    : !isBlank(p.getCodeBody()) ? p.getCodeBody().trim() : "";
            String author = authorNames.get(p.getAuthorId());
            int rank = body.toLowerCase(Locale.ROOT).startsWith(query) ? 1 : 2;
            return new Ranked(rank, new SearchResultDto("POSTS", p.getId(),
                    truncate(body.isBlank() ? "Post" : body, 120),
                    author == null ? null : "@" + author,
                    truncate(body, 200), "/p/" + p.getId(),
                    httpOnly(p.getImageUrl()), p.getCreatedAt()));
        });
    }

    private Page<Ranked> articles(String pattern, String prefix, String query,
                                  PageRequest pageable) {
        Page<Article> page = articles.searchPublicArticles(pattern, prefix, query,
                ArticleStatus.PUBLISHED, UserStatus.ACTIVE,
                ProfileVisibility.PRIVATE, pageable);
        Map<UUID, String> ownerNames = ownerUsernames(
                page.getContent().stream().map(Article::getOwnerId).toList());
        return page.map(a -> new Ranked(rank(query, a.getSlug(), a.getTitle()),
                new SearchResultDto("ARTICLES", a.getId(), a.getTitle(),
                        subtitle(ownerNames.get(a.getOwnerId()), null),
                        truncate(!isBlank(a.getSummary()) ? a.getSummary() : a.getContent(), 200),
                        "/articles/" + a.getSlug(),
                        httpOnly(a.getCoverImageUrl()), a.getCreatedAt())));
    }

    // ---------------------------------------------------------------

    private Map<UUID, String> ownerUsernames(List<UUID> ownerIds) {
        List<UUID> ids = ownerIds.stream().filter(java.util.Objects::nonNull)
                .distinct().toList();
        Map<UUID, String> names = new HashMap<>();
        if (!ids.isEmpty()) {
            users.findAllById(ids).forEach(u -> names.put(u.getId(), u.getUsername()));
        }
        return names;
    }

    /** Trimmed lower-case query, or null for blank (empty result, not "all"). */
    static String normalizeQuery(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String query = raw.trim().toLowerCase(Locale.ROOT);
        if (query.length() > MAX_QUERY_LENGTH) {
            throw new BadRequestException(
                    "q must be at most " + MAX_QUERY_LENGTH + " characters.");
        }
        return query;
    }

    /** Escape LIKE wildcards for the {@code escape '!'} queries. */
    static String escapeLike(String query) {
        return query.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static int rank(String query, String... keys) {
        int best = 2;
        for (String key : keys) {
            if (key == null) continue;
            String k = key.trim().toLowerCase(Locale.ROOT);
            if (k.equals(query)) return 0;
            if (k.startsWith(query)) best = 1;
        }
        return best;
    }

    private static String subtitle(String username, String extra) {
        String base = username == null ? null : "@" + username;
        if (isBlank(extra)) return base;
        return base == null ? extra.trim() : base + " · " + extra.trim();
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) if (!isBlank(v)) return v.trim();
        return null;
    }

    private static boolean isBlank(String v) { return v == null || v.isBlank(); }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }

    /** Data URLs (uploaded images) are never inlined into search results. */
    private static String httpOnly(String url) {
        if (url == null) return null;
        String trimmed = url.trim();
        return trimmed.startsWith("https://") || trimmed.startsWith("http://")
                ? trimmed : null;
    }
}
