package com.raviranjan.os.social;

import com.raviranjan.os.domain.entity.*;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.social.SocialDtos.*;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.*;
import com.raviranjan.os.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Social Phase C+D: notifications, suggested people, block/mute
 *  visibility, reports + moderation, suspended writers, account
 *  deletion. In-memory mock repositories, existing test style. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SocialSafetyTest {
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
    @Mock SocialBlockRepository blocks;
    @Mock SocialMuteRepository mutes;
    @Mock SocialReportRepository reports;
    @Mock UserInterestRepository userInterests;
    @Mock InterestRepository interestRepo;
    @Mock OwnerNotificationService notifications;
    @Mock SessionService sessions;

    final UUID alice = UUID.randomUUID(), bob = UUID.randomUUID(),
               carol = UUID.randomUUID(), dave = UUID.randomUUID();
    final Map<UUID, User> userStore = new HashMap<>();
    final Map<UUID, SocialPost> postStore = new LinkedHashMap<>();
    final Map<UUID, SocialComment> commentStore = new LinkedHashMap<>();
    final List<SocialFollow> followList = new ArrayList<>();
    final List<SocialBlock> blockList = new ArrayList<>();
    final List<SocialMute> muteList = new ArrayList<>();
    final Map<UUID, SocialReport> reportStore = new LinkedHashMap<>();
    final List<String> notified = new ArrayList<>(); // recipient:type
    SocialService svc;

    private User user(UUID id, String name) {
        User u = new User(); u.setId(id); u.setUsername(name);
        u.setDisplayName(name + " D"); u.setEmail(name + "@example.com");
        u.setPasswordHash(new BCryptPasswordEncoder().encode("password-123"));
        userStore.put(id, u); return u;
    }

    @BeforeEach void setUp() {
        user(alice, "alice"); user(bob, "bob"); user(carol, "carol"); user(dave, "dave");
        svc = new SocialService(posts, follows, likes, comments, saves, autoshare,
            users, profiles, projects, userAvatars, new AvatarUrlResolver(""));
        svc.setBlocks(blocks); svc.setMutes(mutes); svc.setReports(reports);
        svc.setUserInterests(userInterests); svc.setNotifications(notifications);

        when(users.findById(any())).thenAnswer(i -> Optional.ofNullable(userStore.get(i.getArgument(0))));
        when(users.findByUsernameIgnoreCase(any())).thenAnswer(i -> userStore.values().stream()
            .filter(u -> u.getUsername().equalsIgnoreCase(i.getArgument(0))).findFirst());
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
        when(profiles.findByOwnerId(any())).thenReturn(Optional.empty());
        when(userAvatars.findByOwnerId(any())).thenReturn(Optional.empty());

        when(posts.save(any())).thenAnswer(i -> { SocialPost p = i.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID());
            postStore.put(p.getId(), p); return p; });
        when(posts.findById(any())).thenAnswer(i -> Optional.ofNullable(postStore.get(i.getArgument(0))));
        when(posts.findByIdAndDeletedAtIsNull(any())).thenAnswer(i ->
            Optional.ofNullable(postStore.get(i.getArgument(0))).filter(p -> p.getDeletedAt() == null));
        when(posts.findByAuthorIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(any())).thenAnswer(i ->
            postStore.values().stream().filter(p -> p.getDeletedAt() == null
                && p.getAuthorId().equals(i.getArgument(0))).toList());

        when(follows.existsById_FollowerIdAndId_FolloweeId(any(), any())).thenAnswer(i ->
            followList.stream().anyMatch(f -> f.getId().getFollowerId().equals(i.getArgument(0))
                && f.getId().getFolloweeId().equals(i.getArgument(1))));
        when(follows.save(any())).thenAnswer(i -> { SocialFollow f = i.getArgument(0);
            if (followList.stream().noneMatch(x -> x.getId().equals(f.getId()))) followList.add(f);
            return f; });
        doAnswer(i -> { followList.removeIf(f -> f.getId().equals(i.getArgument(0))); return null; })
            .when(follows).deleteById(any());
        when(follows.findById_FollowerIdOrderByCreatedAtDesc(any())).thenAnswer(i ->
            followList.stream().filter(f -> f.getId().getFollowerId().equals(i.getArgument(0))).toList());
        when(follows.findById_FolloweeIdOrderByCreatedAtDesc(any())).thenAnswer(i ->
            followList.stream().filter(f -> f.getId().getFolloweeId().equals(i.getArgument(0))).toList());
        when(follows.countById_FolloweeId(any())).thenAnswer(i ->
            followList.stream().filter(f -> f.getId().getFolloweeId().equals(i.getArgument(0))).count());

        when(likes.existsById_UserIdAndId_PostId(any(), any())).thenReturn(false);
        when(likes.save(any())).thenAnswer(i -> i.getArgument(0));
        when(likes.findById_UserId(any())).thenReturn(List.of());
        when(saves.findById_UserIdOrderByCreatedAtDesc(any())).thenReturn(List.of());

        when(comments.save(any())).thenAnswer(i -> { SocialComment c = i.getArgument(0);
            if (c.getId() == null) c.setId(UUID.randomUUID());
            commentStore.put(c.getId(), c); return c; });
        when(comments.findById(any())).thenAnswer(i -> Optional.ofNullable(commentStore.get(i.getArgument(0))));
        when(comments.findByIdAndDeletedAtIsNull(any())).thenAnswer(i ->
            Optional.ofNullable(commentStore.get(i.getArgument(0))).filter(c -> c.getDeletedAt() == null));
        when(comments.findByPostIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(any())).thenAnswer(i ->
            commentStore.values().stream().filter(c -> c.getDeletedAt() == null
                && c.getPostId().equals(i.getArgument(0))).toList());
        when(comments.findByAuthorIdAndDeletedAtIsNull(any())).thenAnswer(i ->
            commentStore.values().stream().filter(c -> c.getDeletedAt() == null
                && c.getAuthorId().equals(i.getArgument(0))).toList());

        when(blocks.existsById_BlockerIdAndId_BlockedId(any(), any())).thenAnswer(i ->
            blockList.stream().anyMatch(b -> b.getId().getBlockerId().equals(i.getArgument(0))
                && b.getId().getBlockedId().equals(i.getArgument(1))));
        when(blocks.save(any())).thenAnswer(i -> { SocialBlock b = i.getArgument(0);
            if (blockList.stream().noneMatch(x -> x.getId().equals(b.getId()))) blockList.add(b);
            return b; });
        doAnswer(i -> { blockList.removeIf(b -> b.getId().equals(i.getArgument(0))); return null; })
            .when(blocks).deleteById(any());
        when(blocks.findById_BlockerIdOrderByCreatedAtDesc(any())).thenAnswer(i ->
            blockList.stream().filter(b -> b.getId().getBlockerId().equals(i.getArgument(0))).toList());
        when(blocks.findById_BlockedId(any())).thenAnswer(i ->
            blockList.stream().filter(b -> b.getId().getBlockedId().equals(i.getArgument(0))).toList());

        when(mutes.existsById_MuterIdAndId_MutedId(any(), any())).thenAnswer(i ->
            muteList.stream().anyMatch(m -> m.getId().getMuterId().equals(i.getArgument(0))
                && m.getId().getMutedId().equals(i.getArgument(1))));
        when(mutes.save(any())).thenAnswer(i -> { SocialMute m = i.getArgument(0);
            if (muteList.stream().noneMatch(x -> x.getId().equals(m.getId()))) muteList.add(m);
            return m; });
        doAnswer(i -> { muteList.removeIf(m -> m.getId().equals(i.getArgument(0))); return null; })
            .when(mutes).deleteById(any());
        when(mutes.findById_MuterIdOrderByCreatedAtDesc(any())).thenAnswer(i ->
            muteList.stream().filter(m -> m.getId().getMuterId().equals(i.getArgument(0))).toList());

        when(reports.save(any())).thenAnswer(i -> { SocialReport r = i.getArgument(0);
            if (r.getId() == null) r.setId(UUID.randomUUID());
            reportStore.put(r.getId(), r); return r; });
        when(reports.findById(any())).thenAnswer(i -> Optional.ofNullable(reportStore.get(i.getArgument(0))));
        when(reports.findByStatusOrderByCreatedAtAsc(any())).thenAnswer(i ->
            reportStore.values().stream().filter(r -> r.getStatus().equals(i.getArgument(0))).toList());
        when(reports.findFirstByReporterIdAndTargetTypeAndPostIdAndStatus(any(), any(), any(), any()))
            .thenAnswer(i -> reportStore.values().stream().filter(r ->
                r.getReporterId().equals(i.getArgument(0)) && r.getTargetType().equals(i.getArgument(1))
                && Objects.equals(r.getPostId(), i.getArgument(2))
                && r.getStatus().equals(i.getArgument(3))).findFirst());

        when(userInterests.findById_UserId(any())).thenReturn(List.of());
        when(userInterests.findById_UserIdIn(any())).thenReturn(List.of());
        when(userInterests.findById_InterestIdIn(any())).thenReturn(List.of());
        when(interestRepo.findAll()).thenReturn(List.of());

        when(notifications.notifyOwner(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
            .thenAnswer(i -> { notified.add(i.getArgument(0) + ":" + i.getArgument(6)); return null; });
    }

    private PostRequest text(String body) {
        return new PostRequest("TEXT", body, null, null, null, null, null, "PUBLIC");
    }

    @Test void notificationsFollowLikeCommentMentionNoSelf() {
        svc.follow(bob, "alice");
        PostDto p = svc.createPost(alice, text("hello @carol and @alice"));
        svc.like(bob, p.id());
        svc.addComment(carol, p.id(), new CommentRequest("nice @dave"));
        svc.like(alice, p.id()); // self-like: no notification
        assertTrue(notified.contains(alice + ":SOCIAL_FOLLOW"));
        assertTrue(notified.contains(carol + ":SOCIAL_MENTION"));
        assertTrue(notified.contains(alice + ":SOCIAL_LIKE"));
        assertTrue(notified.contains(alice + ":SOCIAL_COMMENT"));
        assertTrue(notified.contains(dave + ":SOCIAL_MENTION"));
        assertEquals(1, notified.stream().filter(n -> n.equals(alice + ":SOCIAL_LIKE")).count());
        assertFalse(notified.contains(alice + ":SOCIAL_MENTION"));
    }

    @Test void blockHidesBothWaysRemovesFollowsAndRejectsSelf() {
        PostDto p = svc.createPost(alice, text("alice post"));
        svc.follow(bob, "alice"); svc.follow(alice, "bob");
        assertThrows(BadRequestException.class, () -> svc.block(alice, "alice"));
        svc.block(alice, "bob");
        // bob cannot see alice, alice cannot see bob's posts either
        assertThrows(ResourceNotFoundException.class, () -> svc.publicPost(bob, p.id()));
        assertThrows(ResourceNotFoundException.class, () -> svc.userPosts(bob, "alice"));
        assertThrows(ResourceNotFoundException.class, () -> svc.follow(bob, "alice"));
        assertTrue(followList.isEmpty());
        assertEquals(List.of("bob"),
            svc.blockedUsers(alice).stream().map(AuthorDto::username).toList());
        assertTrue(svc.hiddenAuthorIds(bob).contains(alice));
        svc.unblock(alice, "bob");
        assertEquals("alice post", svc.publicPost(bob, p.id()).body());
    }

    @Test void muteHidesFromFeedSetAndSuppressesNotificationsButDirectViewOk() {
        PostDto p = svc.createPost(bob, text("bob post"));
        svc.mute(alice, "bob");
        assertTrue(svc.hiddenAuthorIds(alice).contains(bob));
        assertEquals("bob post", svc.publicPost(alice, p.id()).body()); // direct view still works
        notified.clear();
        svc.follow(bob, "alice");
        assertFalse(notified.contains(alice + ":SOCIAL_FOLLOW"));
        assertEquals(List.of("bob"),
            svc.mutedUsers(alice).stream().map(AuthorDto::username).toList());
        svc.unmute(alice, "bob");
        assertFalse(svc.hiddenAuthorIds(alice).contains(bob));
    }

    @Test void reportDuplicateOwnRejectedAndModerationActions() {
        PostDto p = svc.createPost(bob, text("spammy"));
        assertThrows(BadRequestException.class, () -> svc.report(bob,
            new ReportRequest("POST", p.id(), null, "SPAM", null)));
        ReportDto r1 = svc.report(alice, new ReportRequest("POST", p.id(), null, "SPAM", "ads"));
        ReportDto r2 = svc.report(alice, new ReportRequest("POST", p.id(), null, "SPAM", null));
        assertEquals(r1.id(), r2.id()); // duplicate open returns existing
        assertEquals("OPEN", r1.status());

        SocialModerationService mod = new SocialModerationService(
            reports, posts, comments, users, svc, notifications);
        assertEquals(1, mod.queue("OPEN").size());
        assertEquals("spammy", mod.queue("OPEN").get(0).preview());
        ReportDto done = mod.act("admin", r1.id(), "REMOVE_CONTENT");
        assertEquals("ACTIONED", done.status());
        assertThrows(ResourceNotFoundException.class, () -> svc.publicPost(null, p.id()));
        assertThrows(BadRequestException.class, () -> mod.act("admin", r1.id(), "DISMISS"));

        // suspend + dismiss paths
        ReportDto r3 = svc.report(alice, new ReportRequest("USER", null, "carol", "HARASSMENT", null));
        mod.act("admin", r3.id(), "SUSPEND_USER");
        assertEquals(UserStatus.SUSPENDED, userStore.get(carol).getStatus());
        assertThrows(AccessDeniedException.class, () -> svc.createPost(carol, text("hi")));
        ReportDto r4 = svc.report(alice, new ReportRequest("USER", null, "dave", "OTHER", null));
        assertEquals("DISMISSED", mod.act("admin", r4.id(), "DISMISS").status());
    }

    @Test void suggestedExcludesFollowedBlockedSelf() {
        svc.follow(alice, "bob");
        svc.follow(bob, "carol"); svc.follow(bob, "dave");
        var suggested = svc.suggestedPeople(alice, 8);
        assertEquals(List.of("carol", "dave"),
            suggested.stream().map(SuggestedPersonDto::username).sorted().toList());
        svc.block(alice, "carol");
        assertEquals(List.of("dave"),
            svc.suggestedPeople(alice, 8).stream().map(SuggestedPersonDto::username).toList());
    }

    @Test void accountDeletionWrongPasswordNoChangeThenSuccessScrubs() {
        PostDto mine = svc.createPost(alice, text("mine"));
        PostDto bobs = svc.createPost(bob, text("bobs"));
        svc.addComment(alice, bobs.id(), new CommentRequest("hi"));
        assertEquals(1, postStore.get(bobs.id()).getCommentCount());
        AccountDeletionService del = new AccountDeletionService(users, posts, comments,
            likes, saves, follows, blocks, mutes, userInterests,
            new BCryptPasswordEncoder(), sessions);
        assertThrows(BadRequestException.class,
            () -> del.deleteAccount(alice, "wrong-password", "alice"));
        assertThrows(BadRequestException.class,
            () -> del.deleteAccount(alice, "password-123", "bob"));
        assertTrue(userStore.get(alice).isActive());
        del.deleteAccount(alice, "password-123", "alice");
        User gone = userStore.get(alice);
        assertEquals(UserStatus.DELETED, gone.getStatus());
        assertTrue(gone.getEmail().endsWith("@deleted.invalid"));
        assertNull(gone.getDisplayName());
        assertEquals("alice", gone.getUsername()); // reserved
        assertNotNull(postStore.get(mine.id()).getDeletedAt());
        assertEquals(0, postStore.get(bobs.id()).getCommentCount());
        verify(sessions).revokeAllForUser(alice);
    }
}
