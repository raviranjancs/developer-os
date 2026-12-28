package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.*;
import com.raviranjan.os.domain.enums.ProfileVisibility;
import com.raviranjan.os.domain.enums.SocialEnums.SocialVisibility;
import com.raviranjan.os.dto.social.SocialDtos.*;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.repository.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Social Phase B feed (docs/SOCIAL.md §3, docs/VEYRA_SOCIAL_B.md).
 *
 * Tabs:
 * - following: posts by followed authors (PUBLIC + FOLLOWERS, since the
 *   viewer follows them), reverse-chronological, cursor (createdAt,id).
 * - latest: all PUBLIC posts, reverse-chronological, cursor (createdAt,id).
 * - for-you: PUBLIC posts from the last 30 days excluding the viewer's own,
 *   ranked by the documented formula below. Pagination uses a snapshot
 *   cursor carrying the scoring instant (asOf) + last (score,createdAt,id),
 *   so pages do not reshuffle while scrolling.
 *
 * Ranking (no ML, no paid boosting, weights are constants here):
 *   score = 3.0 * interestMatch     // |post interests ∩ viewer interests|
 *                                   //   / max(1,|viewer interests|), 0..1;
 *                                   //   hashtag equal to an interest slug
 *                                   //   also counts as a post interest
 *         + 2.0 * followAffinity    // 1 following author, 0.5 follow-of-
 *                                   //   follow, else 0
 *         + 1.5 * recencyDecay      // exp(-ageHours / 48)
 *         + 1.0 * engagementNorm    // log1p(likes + 2*comments + saves)
 *                                   //   / log1p(100), capped at 1
 * Ties: createdAt desc, id desc.
 *
 * Visibility: FOLLOWERS posts never appear in latest/for-you. Authors who
 * are inactive/deleted or whose profile is PRIVATE are excluded from
 * latest/for-you (same rule as Phase 5 search). Candidate window is the
 * newest 500 posts per tab (v1 bound, documented).
 */
@Service
public class FeedService {
    static final int CANDIDATE_WINDOW = 500;
    static final int MAX_LIMIT = 50;
    static final Duration FOR_YOU_WINDOW = Duration.ofDays(30);

    private final SocialPostRepository posts;
    private final SocialFollowRepository follows;
    private final InterestRepository interests;
    private final UserInterestRepository userInterests;
    private final PostInterestRepository postInterests;
    private final UserRepository users;
    private final ProfileRepository profiles;
    private final SocialService social;

    public FeedService(SocialPostRepository posts, SocialFollowRepository follows,
            InterestRepository interests, UserInterestRepository userInterests,
            PostInterestRepository postInterests, UserRepository users,
            ProfileRepository profiles, SocialService social) {
        this.posts = posts; this.follows = follows; this.interests = interests;
        this.userInterests = userInterests; this.postInterests = postInterests;
        this.users = users; this.profiles = profiles; this.social = social;
    }

    // ---- interests ----
    @Transactional
    public List<Interest> catalogue() {
        List<Interest> existing = interests.findAllByOrderBySortOrderAscLabelAsc();
        Set<String> have = new HashSet<>();
        existing.forEach(i -> have.add(i.getSlug()));
        int order = existing.size();
        for (InterestCatalogue.Entry e : InterestCatalogue.ENTRIES) {
            if (have.contains(e.slug())) continue;
            Interest i = new Interest();
            i.setSlug(e.slug()); i.setLabel(e.label()); i.setSortOrder(order++);
            existing.add(interests.save(i));
        }
        return existing;
    }

    @Transactional
    public InterestsDto myInterests(UUID userId) {
        List<Interest> cat = catalogue();
        Map<UUID, String> slugById = new HashMap<>();
        cat.forEach(i -> slugById.put(i.getId(), i.getSlug()));
        List<String> selected = userInterests.findById_UserId(userId).stream()
            .map(r -> slugById.get(r.getId().getInterestId()))
            .filter(Objects::nonNull).sorted().toList();
        return new InterestsDto(
            cat.stream().map(i -> new InterestDto(i.getSlug(), i.getLabel())).toList(),
            selected);
    }

    @Transactional
    public InterestsDto setMyInterests(UUID userId, InterestsRequest req) {
        if (req == null || req.slugs() == null)
            throw new BadRequestException("slugs is required.");
        LinkedHashSet<String> wanted = new LinkedHashSet<>();
        for (String raw : req.slugs())
            if (raw != null && !raw.isBlank()) wanted.add(raw.trim().toLowerCase(Locale.ROOT));
        if (wanted.size() > InterestCatalogue.MAX_USER_INTERESTS)
            throw new BadRequestException("Choose at most "
                + InterestCatalogue.MAX_USER_INTERESTS + " interests.");
        catalogue(); // ensure seeded before lookup
        List<Interest> found = wanted.isEmpty() ? List.of()
            : interests.findBySlugInIgnoreCase(wanted);
        if (found.size() != wanted.size())
            throw new BadRequestException("Unknown interest slug.");
        userInterests.deleteById_UserId(userId);
        for (Interest i : found)
            userInterests.save(new UserInterest(new UserInterest.Id(userId, i.getId())));
        return myInterests(userId);
    }

    // ---- feed ----
    @Transactional(readOnly = true)
    public FeedDto feed(UUID viewerId, String tab, String cursor, int limit) {
        String t = tab == null ? "for-you" : tab.trim().toLowerCase(Locale.ROOT);
        int lim = Math.max(1, Math.min(MAX_LIMIT, limit <= 0 ? 20 : limit));
        return switch (t) {
            case "following" -> {
                if (viewerId == null)
                    throw new BadRequestException("Log in to see your Following feed.");
                yield chronological(viewerId, t, followingCandidates(viewerId), cursor, lim);
            }
            case "latest" -> chronological(viewerId, t, publicCandidates(viewerId, null), cursor, lim);
            case "for-you" -> forYou(viewerId, cursor, lim);
            default -> throw new BadRequestException("tab must be following, for-you or latest.");
        };
    }

    private List<SocialPost> followingCandidates(UUID viewerId) {
        List<UUID> authors = follows.findById_FollowerIdOrderByCreatedAtDesc(viewerId)
            .stream().map(f -> f.getId().getFolloweeId()).toList();
        if (authors.isEmpty()) return List.of();
        Set<UUID> hidden = social.hiddenAuthorIds(viewerId);
        return posts.findByAuthorIdInAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(
            authors, PageRequest.of(0, CANDIDATE_WINDOW)).stream()
            .filter(post -> !hidden.contains(post.getAuthorId())).toList();
    }

    /** PUBLIC posts by active authors without a PRIVATE profile. */
    private List<SocialPost> publicCandidates(UUID viewerId, Instant since) {
        List<SocialPost> raw = posts
            .findByDeletedAtIsNullAndVisibilityOrderByCreatedAtDescIdDesc(
                SocialVisibility.PUBLIC, PageRequest.of(0, CANDIDATE_WINDOW));
        Set<UUID> authorIds = new HashSet<>();
        raw.forEach(p -> authorIds.add(p.getAuthorId()));
        Set<UUID> hidden = hiddenAuthors(authorIds);
        hidden.addAll(social.hiddenAuthorIds(viewerId));
        return raw.stream()
            .filter(p -> !hidden.contains(p.getAuthorId()))
            .filter(p -> since == null || !p.getCreatedAt().isBefore(since))
            .toList();
    }

    private Set<UUID> hiddenAuthors(Collection<UUID> authorIds) {
        Set<UUID> hidden = new HashSet<>();
        if (authorIds.isEmpty()) return hidden;
        Map<UUID, User> byId = new HashMap<>();
        users.findAllById(authorIds).forEach(u -> byId.put(u.getId(), u));
        for (UUID id : authorIds) {
            User u = byId.get(id);
            if (u == null || !u.isActive()) hidden.add(id);
        }
        for (Profile pf : profiles.findByOwnerIdIn(authorIds))
            if (pf.getProfileVisibility() == ProfileVisibility.PRIVATE)
                hidden.add(pf.getOwnerId());
        return hidden;
    }

    private FeedDto chronological(UUID viewerId, String tab, List<SocialPost> candidates,
                                  String cursor, int limit) {
        Cursor c = Cursor.decode(cursor);
        List<SocialPost> sorted = candidates.stream()
            .sorted(Comparator.comparing(SocialPost::getCreatedAt).reversed()
                .thenComparing(p -> p.getId().toString(), Comparator.reverseOrder()))
            .filter(p -> c == null || isAfter(p, c))
            .toList();
        List<SocialPost> page = sorted.stream().limit(limit).toList();
        String next = sorted.size() > limit && !page.isEmpty()
            ? Cursor.chrono(page.get(page.size() - 1)).encode() : null;
        return new FeedDto(tab, social.toDtos(page, viewerId), next);
    }

    private static boolean isAfter(SocialPost p, Cursor c) {
        int byTime = p.getCreatedAt().compareTo(c.createdAt());
        if (byTime != 0) return byTime < 0;
        return p.getId().toString().compareTo(c.id()) < 0;
    }

    private FeedDto forYou(UUID viewerId, String cursor, int limit) {
        Cursor c = Cursor.decode(cursor);
        Instant asOf = c != null && c.asOf() != null ? c.asOf() : Instant.now();
        List<SocialPost> candidates = publicCandidates(viewerId, asOf.minus(FOR_YOU_WINDOW))
            .stream().filter(p -> viewerId == null || !p.getAuthorId().equals(viewerId)).toList();

        Set<UUID> viewerInterestIds = viewerId == null ? Set.of()
            : userInterests.findById_UserId(viewerId).stream()
                .map(r -> r.getId().getInterestId()).collect(java.util.stream.Collectors.toSet());
        Map<UUID, String> slugById = new HashMap<>();
        interests.findAll().forEach(i -> slugById.put(i.getId(), i.getSlug()));
        Set<String> viewerSlugs = new HashSet<>();
        viewerInterestIds.forEach(id -> { String s = slugById.get(id); if (s != null) viewerSlugs.add(s); });

        Map<UUID, Set<UUID>> postInterestIds = new HashMap<>();
        if (!candidates.isEmpty())
            for (PostInterest r : postInterests.findById_PostIdIn(
                    candidates.stream().map(SocialPost::getId).toList()))
                postInterestIds.computeIfAbsent(r.getId().getPostId(), k -> new HashSet<>())
                    .add(r.getId().getInterestId());

        Set<UUID> followed = new HashSet<>(), followOfFollow = new HashSet<>();
        if (viewerId != null) {
            follows.findById_FollowerIdOrderByCreatedAtDesc(viewerId)
                .forEach(f -> followed.add(f.getId().getFolloweeId()));
            for (UUID mid : followed)
                follows.findById_FollowerIdOrderByCreatedAtDesc(mid)
                    .forEach(f -> followOfFollow.add(f.getId().getFolloweeId()));
            followOfFollow.remove(viewerId);
        }

        record Scored(SocialPost post, double score) {}
        List<Scored> scored = candidates.stream().map(p -> {
            Set<String> postSlugs = new HashSet<>();
            postInterestIds.getOrDefault(p.getId(), Set.of())
                .forEach(id -> { String s = slugById.get(id); if (s != null) postSlugs.add(s); });
            postSlugs.addAll(SocialText.hashtags(p.getBody()));
            double interestMatch = viewerSlugs.isEmpty() ? 0
                : (double) postSlugs.stream().filter(viewerSlugs::contains).count()
                    / viewerSlugs.size();
            double affinity = followed.contains(p.getAuthorId()) ? 1.0
                : followOfFollow.contains(p.getAuthorId()) ? 0.5 : 0.0;
            return new Scored(p, score(interestMatch, affinity, p, asOf));
        }).sorted(Comparator.comparingDouble(Scored::score).reversed()
            .thenComparing(s -> s.post().getCreatedAt(), Comparator.reverseOrder())
            .thenComparing(s -> s.post().getId().toString(), Comparator.reverseOrder()))
          .filter(s -> c == null || isAfterScored(s.post(), s.score(), c))
          .toList();

        List<Scored> page = scored.stream().limit(limit).toList();
        String next = scored.size() > limit && !page.isEmpty()
            ? Cursor.scored(page.get(page.size() - 1).post(),
                            page.get(page.size() - 1).score(), asOf).encode() : null;
        return new FeedDto("for-you",
            social.toDtos(page.stream().map(Scored::post).toList(), viewerId), next);
    }

    private static boolean isAfterScored(SocialPost p, double score, Cursor c) {
        if (c.score() == null) return isAfter(p, c);
        int byScore = Double.compare(score, c.score());
        if (byScore != 0) return byScore < 0;
        return isAfter(p, c);
    }

    /** Documented ranking formula (see class javadoc). */
    static double score(double interestMatch, double followAffinity, SocialPost p, Instant asOf) {
        double ageHours = Math.max(0, Duration.between(p.getCreatedAt(), asOf).toMinutes() / 60.0);
        double recency = Math.exp(-ageHours / 48.0);
        double engagement = Math.min(1.0,
            Math.log1p(p.getLikeCount() + 2.0 * p.getCommentCount() + p.getSaveCount())
                / Math.log1p(100));
        return 3.0 * interestMatch + 2.0 * followAffinity + 1.5 * recency + engagement;
    }

    /** Opaque cursor: base64url("v1|createdAt|id|score|asOf"). */
    record Cursor(Instant createdAt, String id, Double score, Instant asOf) {
        static Cursor chrono(SocialPost p) { return new Cursor(p.getCreatedAt(), p.getId().toString(), null, null); }
        static Cursor scored(SocialPost p, double score, Instant asOf) {
            return new Cursor(p.getCreatedAt(), p.getId().toString(), score, asOf);
        }
        String encode() {
            String raw = "v1|" + createdAt + "|" + id + "|"
                + (score == null ? "" : score) + "|" + (asOf == null ? "" : asOf);
            return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        }
        static Cursor decode(String cursor) {
            if (cursor == null || cursor.isBlank()) return null;
            try {
                String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
                String[] parts = raw.split("\\|", -1);
                if (parts.length != 5 || !"v1".equals(parts[0])) throw new IllegalArgumentException();
                return new Cursor(Instant.parse(parts[1]), parts[2],
                    parts[3].isEmpty() ? null : Double.valueOf(parts[3]),
                    parts[4].isEmpty() ? null : Instant.parse(parts[4]));
            } catch (RuntimeException e) {
                throw new BadRequestException("Invalid cursor.");
            }
        }
    }
}
