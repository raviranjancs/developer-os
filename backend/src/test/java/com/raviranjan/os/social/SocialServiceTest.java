package com.raviranjan.os.social;

import com.raviranjan.os.domain.entity.*;
import com.raviranjan.os.dto.social.SocialDtos.*;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.*;
import com.raviranjan.os.service.AvatarUrlResolver;
import com.raviranjan.os.service.SocialService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/** Social Phase A permission matrix: visibility (anon/author/follower/
 *  non-follower), own-only edit/delete, idempotent like/save/follow with
 *  accurate counters, project ownership, image validation, autoshare
 *  default OFF. In-memory mock repositories, existing test style. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SocialServiceTest {
    @Mock SocialPostRepository posts;
    @Mock SocialFollowRepository follows;
    @Mock SocialLikeRepository likes;
    @Mock SocialCommentRepository comments;
    @Mock SocialSaveRepository saves;
    @Mock SocialAutoshareSettingRepository autoshare;
    @Mock UserRepository users;
    @Mock ProfileRepository profiles;
    @Mock ProjectRepository projects;
    @Mock UserAvatarRepository userAvatars;

    final UUID alice = UUID.randomUUID(), bob = UUID.randomUUID(), carol = UUID.randomUUID();
    final Map<UUID, User> userStore = new HashMap<>();
    final Map<UUID, SocialPost> postStore = new LinkedHashMap<>();
    final Map<UUID, SocialComment> commentStore = new LinkedHashMap<>();
    final List<SocialFollow> followList = new ArrayList<>();
    final List<SocialLike> likeList = new ArrayList<>();
    final List<SocialSave> saveList = new ArrayList<>();
    final Map<String, SocialAutoshareSetting> autoshareStore = new HashMap<>();
    final Map<UUID, Project> projectStore = new HashMap<>();
    SocialService svc;

    private User user(UUID id, String name) {
        User u = new User(); u.setId(id); u.setUsername(name);
        u.setDisplayName(name + " D"); u.setEmail(name + "@example.com");
        u.setPasswordHash("x"); userStore.put(id, u); return u;
    }

    @BeforeEach void setUp() {
        user(alice, "alice"); user(bob, "bob"); user(carol, "carol");
        svc = new SocialService(posts, follows, likes, comments, saves, autoshare,
            users, profiles, projects, userAvatars, new AvatarUrlResolver(""));

        when(users.findById(any())).thenAnswer(i -> Optional.ofNullable(userStore.get(i.getArgument(0))));
        when(users.findByUsernameIgnoreCase(any())).thenAnswer(i -> userStore.values().stream()
            .filter(u -> u.getUsername().equalsIgnoreCase(i.getArgument(0))).findFirst());
        when(profiles.findByOwnerId(any())).thenReturn(Optional.empty());
        when(userAvatars.findByOwnerId(any())).thenReturn(Optional.empty());
        when(projects.findByIdAndOwnerIdAndDeletedAtIsNull(any(), any())).thenAnswer(i ->
            Optional.ofNullable(projectStore.get(i.getArgument(0)))
                .filter(p -> p.getOwnerId().equals(i.getArgument(1)) && p.getDeletedAt() == null));

        when(posts.save(any())).thenAnswer(i -> { SocialPost p = i.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID());
            postStore.put(p.getId(), p); return p; });
        when(posts.findByIdAndDeletedAtIsNull(any())).thenAnswer(i ->
            Optional.ofNullable(postStore.get(i.getArgument(0))).filter(p -> p.getDeletedAt() == null));
        when(posts.findByIdAndAuthorIdAndDeletedAtIsNull(any(), any())).thenAnswer(i ->
            Optional.ofNullable(postStore.get(i.getArgument(0)))
                .filter(p -> p.getDeletedAt() == null && p.getAuthorId().equals(i.getArgument(1))));
        when(posts.findByAuthorIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(any())).thenAnswer(i ->
            postStore.values().stream()
                .filter(p -> p.getDeletedAt() == null && p.getAuthorId().equals(i.getArgument(0)))
                .sorted(Comparator.comparing(SocialPost::getCreatedAt).reversed()).toList());
        when(posts.findByAuthorIdAndVisibilityAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(any(), any()))
            .thenAnswer(i -> postStore.values().stream()
                .filter(p -> p.getDeletedAt() == null && p.getAuthorId().equals(i.getArgument(0))
                    && p.getVisibility() == i.getArgument(1))
                .sorted(Comparator.comparing(SocialPost::getCreatedAt).reversed()).toList());

        when(follows.existsById_FollowerIdAndId_FolloweeId(any(), any())).thenAnswer(i ->
            followList.stream().anyMatch(f -> f.getId().getFollowerId().equals(i.getArgument(0))
                && f.getId().getFolloweeId().equals(i.getArgument(1))));
        when(follows.save(any())).thenAnswer(i -> { SocialFollow f = i.getArgument(0);
            if (followList.stream().noneMatch(x -> x.getId().equals(f.getId()))) followList.add(f);
            return f; });
        doAnswer(i -> { followList.removeIf(f -> f.getId().equals(i.getArgument(0))); return null; })
            .when(follows).deleteById(any());
        when(follows.findById_FolloweeIdOrderByCreatedAtDesc(any())).thenAnswer(i ->
            followList.stream().filter(f -> f.getId().getFolloweeId().equals(i.getArgument(0))).toList());
        when(follows.findById_FollowerIdOrderByCreatedAtDesc(any())).thenAnswer(i ->
            followList.stream().filter(f -> f.getId().getFollowerId().equals(i.getArgument(0))).toList());
        when(follows.countById_FolloweeId(any())).thenAnswer(i ->
            followList.stream().filter(f -> f.getId().getFolloweeId().equals(i.getArgument(0))).count());
        when(follows.countById_FollowerId(any())).thenAnswer(i ->
            followList.stream().filter(f -> f.getId().getFollowerId().equals(i.getArgument(0))).count());

        when(likes.existsById_UserIdAndId_PostId(any(), any())).thenAnswer(i ->
            likeList.stream().anyMatch(l -> l.getId().getUserId().equals(i.getArgument(0))
                && l.getId().getPostId().equals(i.getArgument(1))));
        when(likes.save(any())).thenAnswer(i -> { SocialLike l = i.getArgument(0);
            if (likeList.stream().noneMatch(x -> x.getId().equals(l.getId()))) likeList.add(l);
            return l; });
        doAnswer(i -> { likeList.removeIf(l -> l.getId().equals(i.getArgument(0))); return null; })
            .when(likes).deleteById(any());
        when(likes.findById_UserIdAndId_PostIdIn(any(), any())).thenAnswer(i ->
            likeList.stream().filter(l -> l.getId().getUserId().equals(i.getArgument(0))
                && ((Collection<?>) i.getArgument(1)).contains(l.getId().getPostId())).toList());

        when(saves.existsById_UserIdAndId_PostId(any(), any())).thenAnswer(i ->
            saveList.stream().anyMatch(s -> s.getId().getUserId().equals(i.getArgument(0))
                && s.getId().getPostId().equals(i.getArgument(1))));
        when(saves.save(any())).thenAnswer(i -> { SocialSave s = i.getArgument(0);
            if (saveList.stream().noneMatch(x -> x.getId().equals(s.getId()))) saveList.add(s);
            return s; });
        doAnswer(i -> { saveList.removeIf(s -> s.getId().equals(i.getArgument(0))); return null; })
            .when(saves).deleteById(any());
        when(saves.findById_UserIdAndId_PostIdIn(any(), any())).thenAnswer(i ->
            saveList.stream().filter(s -> s.getId().getUserId().equals(i.getArgument(0))
                && ((Collection<?>) i.getArgument(1)).contains(s.getId().getPostId())).toList());
        when(saves.findById_UserIdOrderByCreatedAtDesc(any())).thenAnswer(i ->
            saveList.stream().filter(s -> s.getId().getUserId().equals(i.getArgument(0))).toList());

        when(comments.save(any())).thenAnswer(i -> { SocialComment c = i.getArgument(0);
            if (c.getId() == null) c.setId(UUID.randomUUID());
            commentStore.put(c.getId(), c); return c; });
        when(comments.findByPostIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(any())).thenAnswer(i ->
            commentStore.values().stream()
                .filter(c -> c.getDeletedAt() == null && c.getPostId().equals(i.getArgument(0)))
                .sorted(Comparator.comparing(SocialComment::getCreatedAt)).toList());
        when(comments.findByIdAndAuthorIdAndDeletedAtIsNull(any(), any())).thenAnswer(i ->
            Optional.ofNullable(commentStore.get(i.getArgument(0)))
                .filter(c -> c.getDeletedAt() == null && c.getAuthorId().equals(i.getArgument(1))));

        when(autoshare.findById_UserId(any())).thenAnswer(i -> autoshareStore.values().stream()
            .filter(s -> s.getId().getUserId().equals(i.getArgument(0))).toList());
        when(autoshare.save(any())).thenAnswer(i -> { SocialAutoshareSetting s = i.getArgument(0);
            autoshareStore.put(s.getId().getUserId() + ":" + s.getId().getSource(), s); return s; });
    }

    private PostRequest text(String body, String visibility) {
        return new PostRequest("TEXT", body, null, null, null, null, null, visibility);
    }

    @Test void visibilityMatrixAnonAuthorFollowerNonFollower() {
        PostDto pub = svc.createPost(alice, text("hello public", "PUBLIC"));
        PostDto fol = svc.createPost(alice, text("followers only", "FOLLOWERS"));
        // anonymous: public only
        assertEquals("hello public", svc.publicPost(null, pub.id()).body());
        assertThrows(ResourceNotFoundException.class, () -> svc.publicPost(null, fol.id()));
        assertEquals(1, svc.userPosts(null, "alice").size());
        // non-follower bob: same as anonymous
        assertThrows(ResourceNotFoundException.class, () -> svc.publicPost(bob, fol.id()));
        assertEquals(1, svc.userPosts(bob, "alice").size());
        // author sees own followers post
        assertEquals("followers only", svc.publicPost(alice, fol.id()).body());
        assertEquals(2, svc.userPosts(alice, "alice").size());
        assertEquals(2, svc.myPosts(alice).size());
        // follower bob now sees it; carol still does not
        svc.follow(bob, "alice");
        assertEquals("followers only", svc.publicPost(bob, fol.id()).body());
        assertEquals(2, svc.userPosts(bob, "alice").size());
        assertThrows(ResourceNotFoundException.class, () -> svc.publicPost(carol, fol.id()));
        // author summary present, counters zero, not liked/saved
        assertEquals("alice", pub.author().username());
        assertEquals(0, pub.likeCount()); assertFalse(pub.likedByMe()); assertFalse(pub.savedByMe());
        // unknown user / post = 404
        assertThrows(ResourceNotFoundException.class, () -> svc.userPosts(null, "nobody"));
        assertThrows(ResourceNotFoundException.class, () -> svc.publicPost(null, UUID.randomUUID()));
    }

    @Test void ownOnlyEditDeletePost() {
        PostDto p = svc.createPost(alice, text("mine", "PUBLIC"));
        assertThrows(ResourceNotFoundException.class,
            () -> svc.updatePost(bob, p.id(), text("hijack", "PUBLIC")));
        assertThrows(ResourceNotFoundException.class, () -> svc.deletePost(bob, p.id()));
        assertEquals("mine", svc.publicPost(null, p.id()).body());
        PostDto edited = svc.updatePost(alice, p.id(),
            new PostRequest(null, "edited", null, null, null, null, null, "FOLLOWERS"));
        assertEquals("edited", edited.body());
        assertEquals("FOLLOWERS", edited.visibility());
        assertThrows(ResourceNotFoundException.class, () -> svc.publicPost(null, p.id()));
        svc.deletePost(alice, p.id());
        assertThrows(ResourceNotFoundException.class, () -> svc.publicPost(alice, p.id()));
        assertTrue(svc.myPosts(alice).isEmpty());
        assertThrows(ResourceNotFoundException.class, () -> svc.deletePost(alice, p.id()));
    }

    @Test void commentsOwnOnlyPostAuthorCannotDeleteOthers() {
        PostDto p = svc.createPost(alice, text("post", "PUBLIC"));
        PostDto fol = svc.createPost(alice, text("secret", "FOLLOWERS"));
        // non-follower cannot comment on / read comments of followers post
        assertThrows(ResourceNotFoundException.class,
            () -> svc.addComment(bob, fol.id(), new CommentRequest("hi")));
        assertThrows(ResourceNotFoundException.class, () -> svc.listComments(null, fol.id()));
        CommentDto c = svc.addComment(bob, p.id(), new CommentRequest("nice"));
        svc.addComment(carol, p.id(), new CommentRequest("great"));
        assertEquals(2, svc.publicPost(null, p.id()).commentCount());
        assertEquals(2, svc.listComments(null, p.id()).size());
        assertEquals("bob", c.author().username());
        // other user and post author alike cannot edit/delete bob's comment
        assertThrows(ResourceNotFoundException.class,
            () -> svc.updateComment(carol, c.id(), new CommentRequest("x")));
        assertThrows(ResourceNotFoundException.class, () -> svc.deleteComment(alice, c.id()));
        assertThrows(ResourceNotFoundException.class,
            () -> svc.updateComment(alice, c.id(), new CommentRequest("x")));
        // owner edits and deletes; counter follows
        assertEquals("nicer", svc.updateComment(bob, c.id(), new CommentRequest("nicer")).body());
        svc.deleteComment(bob, c.id());
        assertEquals(1, svc.publicPost(null, p.id()).commentCount());
        assertEquals(1, svc.listComments(null, p.id()).size());
        assertThrows(BadRequestException.class,
            () -> svc.addComment(bob, p.id(), new CommentRequest("  ")));
    }

    @Test void followSelfRejectedDuplicateIdempotentListsPublic() {
        assertThrows(BadRequestException.class, () -> svc.follow(alice, "alice"));
        assertThrows(ResourceNotFoundException.class, () -> svc.follow(alice, "nobody"));
        var s1 = svc.follow(bob, "alice");
        var s2 = svc.follow(bob, "alice");
        assertTrue(s1.following()); assertEquals(1, s1.followerCount());
        assertEquals(1, s2.followerCount());
        svc.follow(carol, "alice");
        assertEquals(List.of("bob", "carol"),
            svc.followers("alice").stream().map(AuthorDto::username).sorted().toList());
        assertEquals(List.of("alice"),
            svc.following("bob").stream().map(AuthorDto::username).toList());
        var u1 = svc.unfollow(bob, "alice");
        var u2 = svc.unfollow(bob, "alice");
        assertFalse(u1.following()); assertEquals(1, u1.followerCount());
        assertEquals(1, u2.followerCount());
    }

    @Test void likeSaveDuplicateIdempotentCountersAndSavedPrivate() {
        PostDto p = svc.createPost(alice, text("like me", "PUBLIC"));
        assertEquals(1, svc.like(bob, p.id()).likeCount());
        PostDto again = svc.like(bob, p.id());
        assertEquals(1, again.likeCount()); assertTrue(again.likedByMe());
        assertEquals(2, svc.like(carol, p.id()).likeCount());
        assertEquals(1, svc.unlike(bob, p.id()).likeCount());
        assertEquals(1, svc.unlike(bob, p.id()).likeCount());

        assertEquals(1, svc.save(bob, p.id()).saveCount());
        PostDto savedAgain = svc.save(bob, p.id());
        assertEquals(1, savedAgain.saveCount()); assertTrue(savedAgain.savedByMe());
        // saves are private to bob
        assertEquals(1, svc.savedPosts(bob).size());
        assertTrue(svc.savedPosts(alice).isEmpty());
        assertTrue(svc.savedPosts(carol).isEmpty());
        assertEquals(0, svc.unsave(bob, p.id()).saveCount());
        assertEquals(0, svc.unsave(bob, p.id()).saveCount());
        assertTrue(svc.savedPosts(bob).isEmpty());

        // saved post that becomes FOLLOWERS-only disappears for non-follower
        svc.save(bob, p.id());
        svc.updatePost(alice, p.id(),
            new PostRequest(null, null, null, null, null, null, null, "FOLLOWERS"));
        assertTrue(svc.savedPosts(bob).isEmpty());
        assertThrows(ResourceNotFoundException.class, () -> svc.like(bob, p.id()));
        assertThrows(ResourceNotFoundException.class, () -> svc.save(carol, p.id()));
    }

    @Test void projectLinkOwnershipAndHttps() {
        Project mine = new Project(); mine.setId(UUID.randomUUID()); mine.setOwnerId(alice);
        projectStore.put(mine.getId(), mine);
        PostDto ok = svc.createPost(alice, new PostRequest("PROJECT_LINK", "shipped",
            null, null, null, mine.getId(), null, "PUBLIC"));
        assertEquals(mine.getId(), ok.projectId());
        // bob cannot link alice's project; unknown project also rejected
        assertThrows(BadRequestException.class, () -> svc.createPost(bob,
            new PostRequest("PROJECT_LINK", null, null, null, null, mine.getId(), null, "PUBLIC")));
        assertThrows(BadRequestException.class, () -> svc.createPost(alice,
            new PostRequest("PROJECT_LINK", null, null, null, null, UUID.randomUUID(), null, "PUBLIC")));
        // https link ok; http / javascript / neither rejected
        assertEquals("https://example.com/x", svc.createPost(bob, new PostRequest(
            "PROJECT_LINK", null, null, null, null, null, "https://example.com/x", "PUBLIC")).linkUrl());
        assertThrows(BadRequestException.class, () -> svc.createPost(bob, new PostRequest(
            "PROJECT_LINK", null, null, null, null, null, "http://example.com", "PUBLIC")));
        assertThrows(BadRequestException.class, () -> svc.createPost(bob, new PostRequest(
            "PROJECT_LINK", null, null, null, null, null, "javascript:alert(1)", "PUBLIC")));
        assertThrows(BadRequestException.class, () -> svc.createPost(bob, new PostRequest(
            "PROJECT_LINK", "nothing", null, null, null, null, null, "PUBLIC")));
    }

    @Test void phaseEImageComingSoonGifPremiumOnly() {
        // Free (no entitlements wired): non-GIF image = Coming Soon 400,
        // GIF = 403 PREMIUM_REQUIRED, text always free.
        assertThrows(BadRequestException.class, () -> svc.createPost(alice, new PostRequest(
            "IMAGE", "cap", "https://cdn.example.com/a.png", null, null, null, null, "PUBLIC")));
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 0};
        String pngUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString(png);
        assertThrows(BadRequestException.class, () -> svc.createPost(alice, new PostRequest(
            "IMAGE", null, pngUrl, null, null, null, null, "PUBLIC")));
        String gifUrl = "data:image/gif;base64,"
            + Base64.getEncoder().encodeToString("GIF89a....".getBytes());
        var premium = assertThrows(com.raviranjan.os.exception.PlanLimitException.class,
            () -> svc.createPost(alice, new PostRequest(
            "IMAGE", null, gifUrl, null, null, null, null, "PUBLIC")));
        assertEquals("PREMIUM_REQUIRED", premium.getCode());
        assertThrows(com.raviranjan.os.exception.PlanLimitException.class,
            () -> svc.createPost(alice, new PostRequest(
            "IMAGE", null, "https://cdn.example.com/a.gif", null, null, null, null, "PUBLIC")));
        assertThrows(BadRequestException.class, () -> svc.createPost(alice, new PostRequest(
            "IMAGE", null, "javascript:alert(1)", null, null, null, null, "PUBLIC")));
        assertThrows(BadRequestException.class, () -> svc.createPost(alice, new PostRequest(
            "IMAGE", null, null, null, null, null, null, "PUBLIC")));
        // Premium: GIF by https .gif URL and by data URL both work;
        // non-GIF still Coming Soon even for Premium.
        var ent = org.mockito.Mockito.mock(com.raviranjan.os.service.EntitlementService.class);
        when(ent.canPostGif(alice)).thenReturn(true);
        svc.setEntitlements(ent);
        assertEquals("https://cdn.example.com/a.gif", svc.createPost(alice, new PostRequest(
            "IMAGE", "cap", "https://cdn.example.com/a.gif", null, null, null, null, "PUBLIC")).imageUrl());
        assertEquals(gifUrl, svc.createPost(alice, new PostRequest(
            "IMAGE", null, gifUrl, null, null, null, null, "PUBLIC")).imageUrl());
        assertThrows(BadRequestException.class, () -> svc.createPost(alice, new PostRequest(
            "IMAGE", null, pngUrl, null, null, null, null, "PUBLIC")));
        String mismatch = "data:image/gif;base64,"
            + Base64.getEncoder().encodeToString(new byte[]{(byte) 0xFF, (byte) 0xD8, 1, 2, 3});
        assertThrows(BadRequestException.class, () -> svc.createPost(alice, new PostRequest(
            "IMAGE", null, mismatch, null, null, null, null, "PUBLIC")));
        byte[] big = new byte[2 * 1024 * 1024 + 1];
        System.arraycopy("GIF89a".getBytes(), 0, big, 0, 6);
        String bigUrl = "data:image/gif;base64," + Base64.getEncoder().encodeToString(big);
        assertThrows(BadRequestException.class, () -> svc.createPost(alice, new PostRequest(
            "IMAGE", null, bigUrl, null, null, null, null, "PUBLIC")));
    }

    @Test void autoshareDefaultOffOptInPerUser() {
        var def = svc.autoshareSettings(alice);
        assertEquals(3, def.settings().size());
        assertTrue(def.settings().stream().noneMatch(AutoshareSettingDto::enabled));
        var updated = svc.updateAutoshareSettings(alice, new AutoshareSettingsDto(
            List.of(new AutoshareSettingDto("GITHUB_ACTIVITY", true))));
        assertTrue(updated.settings().stream()
            .filter(s -> s.source().equals("GITHUB_ACTIVITY")).findFirst().orElseThrow().enabled());
        assertTrue(updated.settings().stream()
            .filter(s -> !s.source().equals("GITHUB_ACTIVITY")).noneMatch(AutoshareSettingDto::enabled));
        // other user unaffected; unknown source rejected without partial write
        assertTrue(svc.autoshareSettings(bob).settings().stream()
            .noneMatch(AutoshareSettingDto::enabled));
        assertThrows(BadRequestException.class, () -> svc.updateAutoshareSettings(alice,
            new AutoshareSettingsDto(List.of(
                new AutoshareSettingDto("PROJECT_UPDATE", true),
                new AutoshareSettingDto("TWITTER", true)))));
        assertTrue(svc.autoshareSettings(alice).settings().stream()
            .filter(s -> s.source().equals("PROJECT_UPDATE")).noneMatch(AutoshareSettingDto::enabled));
        // can turn back off
        var off = svc.updateAutoshareSettings(alice, new AutoshareSettingsDto(
            List.of(new AutoshareSettingDto("GITHUB_ACTIVITY", false))));
        assertTrue(off.settings().stream().noneMatch(AutoshareSettingDto::enabled));
    }

    @Test void typeFieldValidationAndClearing() {
        assertThrows(BadRequestException.class, () -> svc.createPost(alice, text("  ", "PUBLIC")));
        assertThrows(BadRequestException.class, () -> svc.createPost(alice,
            new PostRequest("VIDEO", "x", null, null, null, null, null, "PUBLIC")));
        assertThrows(BadRequestException.class, () -> svc.createPost(alice, text("x", "PRIVATE")));
        assertThrows(BadRequestException.class, () -> svc.createPost(alice, new PostRequest(
            "CODE", null, null, "java", null, null, null, "PUBLIC")));
        assertThrows(BadRequestException.class, () -> svc.createPost(alice, new PostRequest(
            "CODE", null, null, null, "class A{}", null, null, "PUBLIC")));
        // CODE post: irrelevant image/link fields cleared
        PostDto code = svc.createPost(alice, new PostRequest("CODE", "snippet",
            "https://example.com/x.png", "java", "class A{}", null,
            "https://example.com", "PUBLIC"));
        assertEquals("java", code.codeLanguage());
        assertNull(code.imageUrl()); assertNull(code.linkUrl()); assertNull(code.projectId());
        // defaults: type TEXT, visibility PUBLIC
        PostDto d = svc.createPost(alice,
            new PostRequest(null, "plain", null, null, null, null, null, null));
        assertEquals("TEXT", d.type()); assertEquals("PUBLIC", d.visibility());
    }
}
