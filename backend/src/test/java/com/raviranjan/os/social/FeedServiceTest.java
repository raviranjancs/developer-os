package com.raviranjan.os.social;

import com.raviranjan.os.domain.entity.*;
import com.raviranjan.os.domain.enums.ProfileVisibility;
import com.raviranjan.os.domain.enums.SocialEnums.SocialPostType;
import com.raviranjan.os.domain.enums.SocialEnums.SocialVisibility;
import com.raviranjan.os.dto.social.SocialDtos.*;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.repository.*;
import com.raviranjan.os.service.FeedService;
import com.raviranjan.os.service.SocialService;
import com.raviranjan.os.service.SocialText;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** Phase B: feed visibility (followers/private never leak), cursor
 *  pagination stability, ranking order, interests validation,
 *  hashtag/mention extraction. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FeedServiceTest {
    @Mock SocialPostRepository posts;
    @Mock SocialFollowRepository follows;
    @Mock InterestRepository interests;
    @Mock UserInterestRepository userInterests;
    @Mock PostInterestRepository postInterests;
    @Mock UserRepository users;
    @Mock ProfileRepository profiles;
    @Mock SocialService social;

    final UUID alice = UUID.randomUUID(), bob = UUID.randomUUID(),
               carol = UUID.randomUUID(), dave = UUID.randomUUID();
    final List<SocialPost> postStore = new ArrayList<>();
    final List<SocialFollow> followList = new ArrayList<>();
    final Map<UUID, User> userStore = new HashMap<>();
    final List<Interest> catalogue = new ArrayList<>();
    final List<UserInterest> userInterestList = new ArrayList<>();
    final List<PostInterest> postInterestList = new ArrayList<>();
    FeedService svc;

    private User user(UUID id, String name) {
        User u = new User(); u.setId(id); u.setUsername(name);
        u.setDisplayName(name); u.setEmail(name + "@example.com");
        u.setPasswordHash("x"); userStore.put(id, u); return u;
    }
    private SocialPost post(UUID author, String body, SocialVisibility vis, Instant at) {
        SocialPost p = new SocialPost();
        p.setId(UUID.randomUUID()); p.setAuthorId(author);
        p.setType(SocialPostType.TEXT); p.setBody(body); p.setVisibility(vis);
        p.setCreatedAt(at); p.setUpdatedAt(at);
        postStore.add(p); return p;
    }
    private Interest interest(String slug) {
        Interest i = new Interest(); i.setId(UUID.randomUUID());
        i.setSlug(slug); i.setLabel(slug); catalogue.add(i); return i;
    }

    @BeforeEach void setUp() {
        user(alice, "alice"); user(bob, "bob"); user(carol, "carol"); user(dave, "dave");
        svc = new FeedService(posts, follows, interests, userInterests,
            postInterests, users, profiles, social);

        when(posts.findByDeletedAtIsNullAndVisibilityOrderByCreatedAtDescIdDesc(any(), any()))
            .thenAnswer(i -> postStore.stream()
                .filter(p -> p.getDeletedAt() == null && p.getVisibility() == i.getArgument(0))
                .sorted(Comparator.comparing(SocialPost::getCreatedAt).reversed()).toList());
        when(posts.findByAuthorIdInAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(any(), any()))
            .thenAnswer(i -> postStore.stream()
                .filter(p -> p.getDeletedAt() == null
                    && ((Collection<?>) i.getArgument(0)).contains(p.getAuthorId()))
                .sorted(Comparator.comparing(SocialPost::getCreatedAt).reversed()).toList());
        when(follows.findById_FollowerIdOrderByCreatedAtDesc(any())).thenAnswer(i ->
            followList.stream().filter(f -> f.getId().getFollowerId().equals(i.getArgument(0))).toList());
        when(users.findAllById(any())).thenAnswer(i -> {
            List<User> out = new ArrayList<>();
            ((Iterable<UUID>) i.getArgument(0)).forEach(id -> {
                User u = userStore.get(id); if (u != null) out.add(u); });
            return out;
        });
        when(profiles.findByOwnerIdIn(any())).thenReturn(List.of());
        when(interests.findAllByOrderBySortOrderAscLabelAsc()).thenAnswer(i -> new ArrayList<>(catalogue));
        when(interests.findAll()).thenAnswer(i -> new ArrayList<>(catalogue));
        when(interests.save(any())).thenAnswer(i -> {
            Interest x = i.getArgument(0);
            if (x.getId() == null) x.setId(UUID.randomUUID());
            catalogue.add(x); return x; });
        when(interests.findBySlugInIgnoreCase(any())).thenAnswer(i -> catalogue.stream()
            .filter(x -> ((Collection<?>) i.getArgument(0)).contains(x.getSlug())).toList());
        when(userInterests.findById_UserId(any())).thenAnswer(i -> userInterestList.stream()
            .filter(r -> r.getId().getUserId().equals(i.getArgument(0))).toList());
        when(userInterests.save(any())).thenAnswer(i -> {
            UserInterest r = i.getArgument(0); userInterestList.add(r); return r; });
        org.mockito.Mockito.doAnswer(i -> {
            userInterestList.removeIf(r -> r.getId().getUserId().equals(i.getArgument(0)));
            return null; }).when(userInterests).deleteById_UserId(any());
        when(postInterests.findById_PostIdIn(any())).thenAnswer(i -> postInterestList.stream()
            .filter(r -> ((Collection<?>) i.getArgument(0)).contains(r.getId().getPostId())).toList());
        // DTO mapping stub: id + body only matter here
        when(social.toDtos(any(), any())).thenAnswer(i ->
            ((List<SocialPost>) i.getArgument(0)).stream().map(p -> new PostDto(
                p.getId(), new AuthorDto("u", "U", null), "TEXT", p.getBody(), null,
                null, null, null, null, p.getVisibility().name(), p.getLikeCount(),
                p.getCommentCount(), p.getSaveCount(), false, false,
                p.getCreatedAt(), p.getUpdatedAt(), List.of(), List.of(), List.of())).toList());
    }

    @Test void latestAndForYouExcludeFollowersAndPrivateAndOwn() {
        Instant now = Instant.now();
        post(bob, "bob public", SocialVisibility.PUBLIC, now.minus(1, ChronoUnit.HOURS));
        post(bob, "bob secret", SocialVisibility.FOLLOWERS, now);
        post(alice, "own public", SocialVisibility.PUBLIC, now);
        post(carol, "carol public", SocialVisibility.PUBLIC, now.minus(2, ChronoUnit.HOURS));
        // carol profile PRIVATE -> hidden from latest/for-you
        Profile pf = new Profile(); pf.setOwnerId(carol);
        pf.setProfileVisibility(ProfileVisibility.PRIVATE);
        when(profiles.findByOwnerIdIn(any())).thenReturn(List.of(pf));

        var latest = svc.feed(alice, "latest", null, 20);
        assertEquals(List.of("own public", "bob public"),
            latest.items().stream().map(PostDto::body).toList());
        var forYou = svc.feed(alice, "for-you", null, 20);
        assertEquals(List.of("bob public"),
            forYou.items().stream().map(PostDto::body).toList());
        // anonymous latest works, following requires login
        assertEquals(2, svc.feed(null, "latest", null, 20).items().size());
        assertThrows(BadRequestException.class, () -> svc.feed(null, "following", null, 20));
        assertThrows(BadRequestException.class, () -> svc.feed(alice, "bogus", null, 20));
        assertThrows(BadRequestException.class, () -> svc.feed(alice, "latest", "not-a-cursor", 20));
    }

    @Test void followingShowsFollowedAuthorsBothVisibilities() {
        Instant now = Instant.now();
        followList.add(new SocialFollow(new SocialFollow.Id(alice, bob)));
        post(bob, "bob public", SocialVisibility.PUBLIC, now.minus(1, ChronoUnit.HOURS));
        post(bob, "bob followers", SocialVisibility.FOLLOWERS, now);
        post(carol, "carol public", SocialVisibility.PUBLIC, now);
        var feed = svc.feed(alice, "following", null, 20);
        assertEquals(List.of("bob followers", "bob public"),
            feed.items().stream().map(PostDto::body).toList());
        // dave follows nobody -> empty, no leak
        assertTrue(svc.feed(dave, "following", null, 20).items().isEmpty());
    }

    @Test void cursorPaginationStableNoDuplicates() {
        Instant base = Instant.now();
        for (int i = 0; i < 5; i++)
            post(bob, "p" + i, SocialVisibility.PUBLIC, base.minus(i, ChronoUnit.HOURS));
        var page1 = svc.feed(alice, "latest", null, 2);
        assertEquals(List.of("p0", "p1"), page1.items().stream().map(PostDto::body).toList());
        assertNotNull(page1.nextCursor());
        var page2 = svc.feed(alice, "latest", page1.nextCursor(), 2);
        assertEquals(List.of("p2", "p3"), page2.items().stream().map(PostDto::body).toList());
        var page3 = svc.feed(alice, "latest", page2.nextCursor(), 2);
        assertEquals(List.of("p4"), page3.items().stream().map(PostDto::body).toList());
        assertNull(page3.nextCursor());
    }

    @Test void forYouRanksInterestAndFollowAbovePlainRecency() {
        Instant now = Instant.now();
        Interest backend = interest("backend");
        userInterestList.add(new UserInterest(new UserInterest.Id(alice, backend.getId())));
        followList.add(new SocialFollow(new SocialFollow.Id(alice, bob)));
        SocialPost plain = post(carol, "plain newest", SocialVisibility.PUBLIC, now);
        SocialPost tagged = post(dave, "tagged older", SocialVisibility.PUBLIC,
            now.minus(10, ChronoUnit.HOURS));
        postInterestList.add(new PostInterest(new PostInterest.Id(tagged.getId(), backend.getId())));
        post(bob, "followed older", SocialVisibility.PUBLIC, now.minus(20, ChronoUnit.HOURS));
        var feed = svc.feed(alice, "for-you", null, 20);
        List<String> bodies = feed.items().stream().map(PostDto::body).toList();
        assertEquals("tagged older", bodies.get(0));
        assertTrue(bodies.indexOf("followed older") < bodies.indexOf("plain newest"),
            bodies.toString());
        // hashtag matching an interest slug also boosts
        post(carol, "hashtag #backend post", SocialVisibility.PUBLIC, now.minus(30, ChronoUnit.HOURS));
        var feed2 = svc.feed(alice, "for-you", null, 20);
        assertTrue(feed2.items().stream().map(PostDto::body).toList()
            .indexOf("hashtag #backend post") < 2);
    }

    @Test void interestsValidationAndRoundTrip() {
        var dto = svc.setMyInterests(alice, new InterestsRequest(List.of("backend", "ai-ml")));
        assertEquals(List.of("ai-ml", "backend"), dto.selected());
        assertEquals(12, dto.catalogue().size());
        assertThrows(BadRequestException.class,
            () -> svc.setMyInterests(alice, new InterestsRequest(List.of("nope"))));
        assertThrows(BadRequestException.class, () -> svc.setMyInterests(alice,
            new InterestsRequest(java.util.stream.IntStream.range(0, 11)
                .mapToObj(i -> "x" + i).toList())));
        // replacing clears previous selection
        assertEquals(List.of("data"),
            svc.setMyInterests(alice, new InterestsRequest(List.of("data"))).selected());
    }

    @Test void hashtagMentionExtraction() {
        assertEquals(List.of("java", "spring-boot"),
            SocialText.hashtags("Love #Java and #spring-boot, not a#b or ##double"));
        assertEquals(List.of("alice_1", "bob"),
            SocialText.mentions("hi @alice_1 and @bob, mail a@b.com no"));
        assertTrue(SocialText.hashtags(null).isEmpty());
        assertTrue(SocialText.mentions("").isEmpty());
    }
}
