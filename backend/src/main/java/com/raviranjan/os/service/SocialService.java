package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.*;
import com.raviranjan.os.domain.enums.SocialEnums.*;
import com.raviranjan.os.dto.social.SocialDtos.*;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.PlanLimitException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Instant;
import java.util.*;

/**
 * Social Phase A (docs/SOCIAL.md §2): posts + visibility, follows,
 * likes/comments/saves, auto-share settings (opt-in, default OFF;
 * settings only — nothing is auto-posted in this phase).
 *
 * Rules enforced here, server-side (never only in the UI):
 * - Ownership always from the JWT user id passed in by the controller.
 *   Cross-user edit/delete returns 404 so existence is not leaked.
 * - Visibility: PUBLIC = everyone incl. anonymous; FOLLOWERS = author
 *   and followers only. A post the viewer cannot see is a 404 everywhere
 *   (detail, comments, like, save, author post list).
 * - Comments: edit/delete own comment only. A post author may NOT delete
 *   other people's comments on their post (owner decision pending in
 *   docs/SOCIAL.md §8.2 — own-only until decided).
 * - Like/save/follow are idempotent toggles: repeating POST/DELETE is a
 *   no-op. Counters move only when a row is actually inserted/deleted,
 *   in the same transaction. Self-follow is rejected (400).
 * - Saves are private: only GET /me/saved-posts exposes them, and only
 *   posts still visible to the saver are returned.
 * - IMAGE posts (Social Phase E, owner decision): text posts are
 *   always free/unlimited; image upload is Coming Soon for every
 *   plan, so non-GIF images are rejected (400). GIF posts are
 *   Premium-only (free = 403 PREMIUM_REQUIRED): imageUrl is an
 *   https URL whose path ends .gif, or a data:image/gif;base64
 *   URL <= 2MB with GIF magic bytes. Editing a pre-Phase-E image
 *   post without changing its image stays allowed (grandfathered).
 * - PROJECT_LINK posts: projectId must be the author's own (non-deleted)
 *   project and/or linkUrl must be an https URL; at least one required.
 */
@Service
public class SocialService {
    static final int MAX_BODY = 5000;
    static final int MAX_CODE_BODY = 20000;
    static final int MAX_COMMENT_BODY = 2000;
    static final int MAX_IMAGE_BYTES = 2 * 1024 * 1024;
    static final int MAX_URL = 2048;

    private final SocialPostRepository posts;
    private final SocialFollowRepository follows;
    private final SocialLikeRepository likes;
    private final SocialCommentRepository comments;
    private final SocialSaveRepository saves;
    private final SocialAutoshareSettingRepository autoshare;
    private final UserRepository users;
    private final ProfileRepository profiles;
    private final ProjectRepository projects;
    private final UserAvatarRepository userAvatars;
    private final AvatarUrlResolver avatarUrlResolver;
    private final InterestRepository interestRepo;
    private final PostInterestRepository postInterests;

    // Phase C+D, setter-injected so Phase A/B constructors (and their
    // tests) keep working; null = feature off (no blocks/mutes/notifs).
    private SocialBlockRepository blocks;
    private SocialMuteRepository mutes;
    private SocialReportRepository reports;
    private UserInterestRepository userInterests;
    private OwnerNotificationService notifications;
    /** Phase E premium gate; null in legacy tests = free plan. */
    private EntitlementService entitlements;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBlocks(SocialBlockRepository blocks) { this.blocks = blocks; }
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setMutes(SocialMuteRepository mutes) { this.mutes = mutes; }
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setReports(SocialReportRepository reports) { this.reports = reports; }
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setUserInterests(UserInterestRepository userInterests) { this.userInterests = userInterests; }
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setNotifications(OwnerNotificationService notifications) { this.notifications = notifications; }
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setEntitlements(EntitlementService entitlements) { this.entitlements = entitlements; }

    public SocialService(SocialPostRepository posts, SocialFollowRepository follows,
            SocialLikeRepository likes, SocialCommentRepository comments,
            SocialSaveRepository saves, SocialAutoshareSettingRepository autoshare,
            UserRepository users, ProfileRepository profiles, ProjectRepository projects,
            UserAvatarRepository userAvatars, AvatarUrlResolver avatarUrlResolver) {
        this(posts, follows, likes, comments, saves, autoshare, users, profiles,
             projects, userAvatars, avatarUrlResolver, null, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SocialService(SocialPostRepository posts, SocialFollowRepository follows,
            SocialLikeRepository likes, SocialCommentRepository comments,
            SocialSaveRepository saves, SocialAutoshareSettingRepository autoshare,
            UserRepository users, ProfileRepository profiles, ProjectRepository projects,
            UserAvatarRepository userAvatars, AvatarUrlResolver avatarUrlResolver,
            InterestRepository interestRepo, PostInterestRepository postInterests) {
        this.posts = posts; this.follows = follows; this.likes = likes;
        this.comments = comments; this.saves = saves; this.autoshare = autoshare;
        this.users = users; this.profiles = profiles; this.projects = projects;
        this.userAvatars = userAvatars; this.avatarUrlResolver = avatarUrlResolver;
        this.interestRepo = interestRepo; this.postInterests = postInterests;
    }

    /** Phase B: replace a post's interest tags (null request = unchanged
     *  on PATCH, none on create). Slugs must exist in the catalogue. */
    void syncPostInterests(SocialPost p, List<String> slugs, boolean isCreate) {
        if (interestRepo == null || postInterests == null) return;
        if (slugs == null) { if (!isCreate) return; slugs = List.of(); }
        LinkedHashSet<String> wanted = new LinkedHashSet<>();
        for (String raw : slugs) {
            if (raw == null || raw.isBlank()) continue;
            wanted.add(raw.trim().toLowerCase(Locale.ROOT));
        }
        if (wanted.size() > InterestCatalogue.MAX_POST_INTERESTS)
            throw new BadRequestException("A post can have at most "
                + InterestCatalogue.MAX_POST_INTERESTS + " interests.");
        List<Interest> found = wanted.isEmpty() ? List.of()
            : interestRepo.findBySlugInIgnoreCase(wanted);
        if (found.size() != wanted.size())
            throw new BadRequestException("Unknown interest slug.");
        postInterests.deleteById_PostId(p.getId());
        for (Interest i : found)
            postInterests.save(new PostInterest(new PostInterest.Id(p.getId(), i.getId())));
    }

    List<String> interestSlugsOf(UUID postId) {
        if (interestRepo == null || postInterests == null) return List.of();
        List<UUID> ids = postInterests.findById_PostId(postId).stream()
            .map(r -> r.getId().getInterestId()).toList();
        if (ids.isEmpty()) return List.of();
        return interestRepo.findAllById(ids).stream().map(Interest::getSlug).sorted().toList();
    }

    // ---- posts: own CRUD ----
    @Transactional
    public PostDto createPost(UUID authorId, PostRequest req) {
        requireActiveWriter(authorId);
        SocialPost p = new SocialPost();
        p.setAuthorId(authorId);
        apply(p, candidate(null, req), authorId, null);
        SocialPost saved = posts.save(p);
        syncPostInterests(saved, req.interestSlugs(), true);
        notifyMentions(authorId, saved.getBody(), saved.getId(), Set.of());
        return toDto(saved, authorId, new HashMap<>(), null, null);
    }

    @Transactional(readOnly = true)
    public List<PostDto> myPosts(UUID authorId) {
        return toDtos(posts.findByAuthorIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(authorId), authorId);
    }

    @Transactional
    public PostDto updatePost(UUID authorId, UUID postId, PostRequest req) {
        SocialPost p = ownPost(authorId, postId);
        apply(p, candidate(p, req), authorId, p.getImageUrl());
        p.setUpdatedAt(Instant.now());
        SocialPost saved = posts.save(p);
        syncPostInterests(saved, req.interestSlugs(), false);
        return toDto(saved, authorId, new HashMap<>(), null, null);
    }

    @Transactional
    public void deletePost(UUID authorId, UUID postId) {
        SocialPost p = ownPost(authorId, postId);
        p.setDeletedAt(Instant.now());
        p.setUpdatedAt(Instant.now());
        posts.save(p);
    }

    // ---- posts: visibility-checked reads (viewerId null = anonymous) ----
    @Transactional(readOnly = true)
    public PostDto publicPost(UUID viewerId, UUID postId) {
        return toDto(requireVisible(viewerId, postId), viewerId, new HashMap<>(), null, null);
    }

    @Transactional(readOnly = true)
    public List<PostDto> userPosts(UUID viewerId, String username) {
        User author = requireUser(username);
        if (blockedEither(viewerId, author.getId()))
            throw new ResourceNotFoundException("User not found");
        boolean all = viewerId != null && (viewerId.equals(author.getId())
            || follows.existsById_FollowerIdAndId_FolloweeId(viewerId, author.getId()));
        List<SocialPost> list = all
            ? posts.findByAuthorIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(author.getId())
            : posts.findByAuthorIdAndVisibilityAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(
                  author.getId(), SocialVisibility.PUBLIC);
        return toDtos(list, viewerId);
    }

    // ---- follows ----
    @Transactional
    public FollowStateDto follow(UUID followerId, String username) {
        requireActiveWriter(followerId);
        User target = requireUser(username);
        if (target.getId().equals(followerId))
            throw new BadRequestException("You cannot follow yourself.");
        if (blockedEither(followerId, target.getId()))
            throw new ResourceNotFoundException("User not found");
        if (!follows.existsById_FollowerIdAndId_FolloweeId(followerId, target.getId())) {
            follows.save(new SocialFollow(new SocialFollow.Id(followerId, target.getId())));
            notifySocial(target.getId(), followerId, "SOCIAL_FOLLOW",
                "@" + usernameOf(followerId) + " started following you",
                "/u/" + usernameOf(followerId) + "/posts", "USER", followerId.toString());
        }
        return followState(followerId, target);
    }

    @Transactional
    public FollowStateDto unfollow(UUID followerId, String username) {
        User target = requireUser(username);
        follows.deleteById(new SocialFollow.Id(followerId, target.getId()));
        return followState(followerId, target);
    }

    @Transactional(readOnly = true)
    public List<AuthorDto> followers(String username) { return followers(null, username); }
    @Transactional(readOnly = true)
    public List<AuthorDto> followers(UUID viewerId, String username) {
        User u = requireUser(username);
        if (blockedEither(viewerId, u.getId()))
            throw new ResourceNotFoundException("User not found");
        Map<UUID, AuthorDto> cache = new HashMap<>();
        return follows.findById_FolloweeIdOrderByCreatedAtDesc(u.getId()).stream()
            .filter(f -> !blockedEither(viewerId, f.getId().getFollowerId()))
            .map(f -> authorDto(f.getId().getFollowerId(), cache))
            .filter(Objects::nonNull).toList();
    }

    @Transactional(readOnly = true)
    public List<AuthorDto> following(String username) { return following(null, username); }
    @Transactional(readOnly = true)
    public List<AuthorDto> following(UUID viewerId, String username) {
        User u = requireUser(username);
        if (blockedEither(viewerId, u.getId()))
            throw new ResourceNotFoundException("User not found");
        Map<UUID, AuthorDto> cache = new HashMap<>();
        return follows.findById_FollowerIdOrderByCreatedAtDesc(u.getId()).stream()
            .filter(f -> !blockedEither(viewerId, f.getId().getFolloweeId()))
            .map(f -> authorDto(f.getId().getFolloweeId(), cache))
            .filter(Objects::nonNull).toList();
    }

    private FollowStateDto followState(UUID viewerId, User target) {
        return new FollowStateDto(target.getUsername(),
            follows.existsById_FollowerIdAndId_FolloweeId(viewerId, target.getId()),
            follows.countById_FolloweeId(target.getId()),
            follows.countById_FollowerId(target.getId()));
    }

    // ---- likes / saves (idempotent toggles, counters in same tx) ----
    @Transactional
    public PostDto like(UUID userId, UUID postId) {
        requireActiveWriter(userId);
        SocialPost p = requireVisible(userId, postId);
        if (!likes.existsById_UserIdAndId_PostId(userId, postId)) {
            likes.save(new SocialLike(new SocialLike.Id(userId, postId)));
            p.setLikeCount(p.getLikeCount() + 1);
            posts.save(p);
            notifySocial(p.getAuthorId(), userId, "SOCIAL_LIKE",
                "@" + usernameOf(userId) + " liked your post",
                "/p/" + p.getId(), "POST", p.getId().toString());
        }
        return toDto(p, userId, new HashMap<>(), null, null);
    }

    @Transactional
    public PostDto unlike(UUID userId, UUID postId) {
        SocialPost p = requireVisible(userId, postId);
        if (likes.existsById_UserIdAndId_PostId(userId, postId)) {
            likes.deleteById(new SocialLike.Id(userId, postId));
            p.setLikeCount(Math.max(0, p.getLikeCount() - 1));
            posts.save(p);
        }
        return toDto(p, userId, new HashMap<>(), null, null);
    }

    @Transactional
    public PostDto save(UUID userId, UUID postId) {
        requireActiveWriter(userId);
        SocialPost p = requireVisible(userId, postId);
        if (!saves.existsById_UserIdAndId_PostId(userId, postId)) {
            saves.save(new SocialSave(new SocialSave.Id(userId, postId)));
            p.setSaveCount(p.getSaveCount() + 1);
            posts.save(p);
        }
        return toDto(p, userId, new HashMap<>(), null, null);
    }

    @Transactional
    public PostDto unsave(UUID userId, UUID postId) {
        SocialPost p = requireVisible(userId, postId);
        if (saves.existsById_UserIdAndId_PostId(userId, postId)) {
            saves.deleteById(new SocialSave.Id(userId, postId));
            p.setSaveCount(Math.max(0, p.getSaveCount() - 1));
            posts.save(p);
        }
        return toDto(p, userId, new HashMap<>(), null, null);
    }

    /** Private to the saver; posts no longer visible to them are omitted. */
    @Transactional(readOnly = true)
    public List<PostDto> savedPosts(UUID userId) {
        List<SocialPost> list = new ArrayList<>();
        for (SocialSave s : saves.findById_UserIdOrderByCreatedAtDesc(userId)) {
            posts.findByIdAndDeletedAtIsNull(s.getId().getPostId())
                .filter(p -> canView(userId, p)).ifPresent(list::add);
        }
        return toDtos(list, userId);
    }

    // ---- comments ----
    @Transactional(readOnly = true)
    public List<CommentDto> listComments(UUID viewerId, UUID postId) {
        requireVisible(viewerId, postId);
        Map<UUID, AuthorDto> cache = new HashMap<>();
        return comments.findByPostIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(postId)
            .stream()
            .filter(c -> !blockedEither(viewerId, c.getAuthorId())
                      && !mutedBy(viewerId, c.getAuthorId()))
            .map(c -> toDto(c, cache)).toList();
    }

    @Transactional
    public CommentDto addComment(UUID authorId, UUID postId, CommentRequest req) {
        requireActiveWriter(authorId);
        SocialPost p = requireVisible(authorId, postId);
        SocialComment c = new SocialComment();
        c.setPostId(postId); c.setAuthorId(authorId);
        c.setBody(validCommentBody(req));
        CommentDto dto = toDto(comments.save(c), new HashMap<>());
        p.setCommentCount(p.getCommentCount() + 1);
        posts.save(p);
        notifySocial(p.getAuthorId(), authorId, "SOCIAL_COMMENT",
            "@" + usernameOf(authorId) + " commented on your post",
            "/p/" + p.getId(), "POST", p.getId().toString());
        notifyMentions(authorId, c.getBody(), p.getId(), Set.of(p.getAuthorId()));
        return dto;
    }

    @Transactional
    public CommentDto updateComment(UUID authorId, UUID commentId, CommentRequest req) {
        SocialComment c = ownComment(authorId, commentId);
        c.setBody(validCommentBody(req));
        c.setUpdatedAt(Instant.now());
        return toDto(comments.save(c), new HashMap<>());
    }

    @Transactional
    public void deleteComment(UUID authorId, UUID commentId) {
        SocialComment c = ownComment(authorId, commentId);
        c.setDeletedAt(Instant.now());
        c.setUpdatedAt(Instant.now());
        comments.save(c);
        posts.findByIdAndDeletedAtIsNull(c.getPostId()).ifPresent(p -> {
            p.setCommentCount(Math.max(0, p.getCommentCount() - 1));
            posts.save(p);
        });
    }

    // ---- auto-share settings (opt-in, default OFF; settings only) ----
    @Transactional(readOnly = true)
    public AutoshareSettingsDto autoshareSettings(UUID userId) {
        Map<AutoshareSource, Boolean> current = new EnumMap<>(AutoshareSource.class);
        for (SocialAutoshareSetting s : autoshare.findById_UserId(userId))
            current.put(s.getId().getSource(), s.isEnabled());
        return new AutoshareSettingsDto(Arrays.stream(AutoshareSource.values())
            .map(src -> new AutoshareSettingDto(src.name(), current.getOrDefault(src, false)))
            .toList());
    }

    @Transactional
    public AutoshareSettingsDto updateAutoshareSettings(UUID userId, AutoshareSettingsDto req) {
        if (req == null || req.settings() == null)
            throw new BadRequestException("settings is required.");
        // Validate everything before writing anything.
        Map<AutoshareSource, Boolean> wanted = new EnumMap<>(AutoshareSource.class);
        for (AutoshareSettingDto s : req.settings())
            wanted.put(parseEnum(AutoshareSource.class, s.source(), "source"), s.enabled());
        wanted.forEach((source, enabled) -> {
            SocialAutoshareSetting.Id id = new SocialAutoshareSetting.Id(userId, source);
            SocialAutoshareSetting row = autoshare.findById(id)
                .orElseGet(() -> new SocialAutoshareSetting(id));
            row.setEnabled(enabled);
            row.setUpdatedAt(Instant.now());
            autoshare.save(row);
        });
        return autoshareSettings(userId);
    }

    // ---- visibility / ownership helpers ----
    boolean canView(UUID viewerId, SocialPost p) {
        if (p.getDeletedAt() != null) return false;
        if (blockedEither(viewerId, p.getAuthorId())) return false;
        if (p.getVisibility() == SocialVisibility.PUBLIC) return true;
        if (viewerId == null) return false;
        return viewerId.equals(p.getAuthorId())
            || follows.existsById_FollowerIdAndId_FolloweeId(viewerId, p.getAuthorId());
    }

    private SocialPost requireVisible(UUID viewerId, UUID postId) {
        SocialPost p = posts.findByIdAndDeletedAtIsNull(postId)
            .orElseThrow(() -> new ResourceNotFoundException("Post not found"));
        if (!canView(viewerId, p)) throw new ResourceNotFoundException("Post not found");
        return p;
    }

    private SocialPost ownPost(UUID authorId, UUID postId) {
        return posts.findByIdAndAuthorIdAndDeletedAtIsNull(postId, authorId)
            .orElseThrow(() -> new ResourceNotFoundException("Post not found"));
    }

    private SocialComment ownComment(UUID authorId, UUID commentId) {
        return comments.findByIdAndAuthorIdAndDeletedAtIsNull(commentId, authorId)
            .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));
    }

    private User requireUser(String username) {
        if (username == null || username.isBlank())
            throw new ResourceNotFoundException("User not found");
        return users.findByUsernameIgnoreCase(username.trim())
            .filter(User::isActive)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    // ---- post field validation ----
    /** Merged candidate values (PATCH: null request field = keep existing). */
    private record Candidate(SocialPostType type, String body, String imageUrl,
        String codeLanguage, String codeBody, UUID projectId, String linkUrl,
        SocialVisibility visibility) {}

    private Candidate candidate(SocialPost existing, PostRequest req) {
        if (req == null) throw new BadRequestException("Post body is required.");
        SocialPostType type = req.type() != null
            ? parseEnum(SocialPostType.class, req.type(), "type")
            : existing != null ? existing.getType() : SocialPostType.TEXT;
        SocialVisibility visibility = req.visibility() != null
            ? parseEnum(SocialVisibility.class, req.visibility(), "visibility")
            : existing != null ? existing.getVisibility() : SocialVisibility.PUBLIC;
        return new Candidate(type,
            req.body() != null ? req.body() : existing != null ? existing.getBody() : null,
            req.imageUrl() != null ? req.imageUrl() : existing != null ? existing.getImageUrl() : null,
            req.codeLanguage() != null ? req.codeLanguage() : existing != null ? existing.getCodeLanguage() : null,
            req.codeBody() != null ? req.codeBody() : existing != null ? existing.getCodeBody() : null,
            req.projectId() != null ? req.projectId() : existing != null ? existing.getProjectId() : null,
            req.linkUrl() != null ? req.linkUrl() : existing != null ? existing.getLinkUrl() : null,
            visibility);
    }

    /** Validates the candidate, then writes it; fields not belonging to the
     *  post type are cleared so exactly the type's fields are populated. */
    private void apply(SocialPost p, Candidate c, UUID authorId, String existingImageUrl) {
        String body = trimToNull(c.body());
        if (body != null && body.length() > MAX_BODY)
            throw new BadRequestException("body must be at most " + MAX_BODY + " characters.");
        String imageUrl = null, codeLanguage = null, codeBody = null, linkUrl = null;
        UUID projectId = null;
        switch (c.type()) {
            case TEXT -> {
                if (body == null) throw new BadRequestException("body is required for a TEXT post.");
            }
            case IMAGE -> imageUrl = validGifPost(c.imageUrl(), authorId, existingImageUrl);
            case CODE -> {
                codeBody = trimToNull(c.codeBody());
                if (codeBody == null) throw new BadRequestException("codeBody is required for a CODE post.");
                if (codeBody.length() > MAX_CODE_BODY)
                    throw new BadRequestException("codeBody must be at most " + MAX_CODE_BODY + " characters.");
                codeLanguage = trimToNull(c.codeLanguage());
                if (codeLanguage == null)
                    throw new BadRequestException("codeLanguage is required for a CODE post.");
                if (codeLanguage.length() > 50)
                    throw new BadRequestException("codeLanguage must be at most 50 characters.");
            }
            case PROJECT_LINK -> {
                projectId = c.projectId();
                linkUrl = trimToNull(c.linkUrl());
                if (projectId == null && linkUrl == null)
                    throw new BadRequestException(
                        "A PROJECT_LINK post needs your projectId or an https linkUrl.");
                if (projectId != null)
                    projects.findByIdAndOwnerIdAndDeletedAtIsNull(projectId, authorId)
                        .orElseThrow(() -> new BadRequestException(
                            "projectId must be one of your own projects."));
                if (linkUrl != null) linkUrl = validHttpsUrl(linkUrl, "linkUrl");
            }
        }
        p.setType(c.type()); p.setBody(body); p.setImageUrl(imageUrl);
        p.setCodeLanguage(codeLanguage); p.setCodeBody(codeBody);
        p.setProjectId(projectId); p.setLinkUrl(linkUrl);
        p.setVisibility(c.visibility());
    }

    /**
     * Phase E: only GIFs may be attached, and only by Premium.
     * Non-GIF image = 400 (image upload Coming Soon); GIF on free
     * plan = 403 PREMIUM_REQUIRED. An unchanged pre-Phase-E image
     * on edit is grandfathered so old posts stay editable.
     */
    String validGifPost(String raw, UUID authorId, String existingImageUrl) {
        String value = trimToNull(raw);
        if (value == null) throw new BadRequestException(
            "A GIF is required for a GIF post. Image upload is coming soon.");
        if (value.equals(existingImageUrl)) return value;
        if (value.startsWith("data:")) {
            String prefix = "data:image/gif;base64,";
            if (!value.startsWith(prefix)) throw new BadRequestException(
                "Image upload is coming soon. Premium members can post GIFs.");
            byte[] bytes;
            try { bytes = Base64.getDecoder().decode(value.substring(prefix.length())); }
            catch (IllegalArgumentException e) {
                throw new BadRequestException("GIF data URL is not valid base64.");
            }
            if (bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES)
                throw new BadRequestException("GIF must be at most 2MB.");
            if (!magicMatches("image/gif", bytes))
                throw new BadRequestException("GIF content does not match its declared type.");
        } else {
            String url = validHttpsUrl(value, "imageUrl");
            String path = URI.create(url).getPath();
            if (path == null || !path.toLowerCase(Locale.ROOT).endsWith(".gif"))
                throw new BadRequestException(
                    "Image upload is coming soon. Premium members can post GIFs "
                    + "(https URL ending in .gif).");
            value = url;
        }
        if (entitlements == null || !entitlements.canPostGif(authorId))
            throw new PlanLimitException(PlanLimitException.PREMIUM_CODE,
                "GIF posts are a Premium feature. Text posts are always free.");
        return value;
    }

    private static boolean magicMatches(String mime, byte[] b) {
        return switch (mime) {
            case "image/png" -> b.length > 4 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
            case "image/jpeg" -> b.length > 2 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8;
            case "image/gif" -> b.length > 4 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8';
            case "image/webp" -> b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                    && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
            default -> false;
        };
    }

    static String validHttpsUrl(String value, String field) {
        if (value.length() > MAX_URL || value.chars().anyMatch(Character::isWhitespace))
            throw new BadRequestException(field + " must be a valid https URL.");
        URI uri;
        try { uri = URI.create(value); } catch (IllegalArgumentException e) {
            throw new BadRequestException(field + " must be a valid https URL.");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null)
            throw new BadRequestException(field + " must be an https URL.");
        return value;
    }

    private String validCommentBody(CommentRequest req) {
        String body = req == null ? null : trimToNull(req.body());
        if (body == null) throw new BadRequestException("Comment body is required.");
        if (body.length() > MAX_COMMENT_BODY)
            throw new BadRequestException("Comment must be at most " + MAX_COMMENT_BODY + " characters.");
        return body;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> cls, String raw, String field) {
        if (raw != null) {
            try { return Enum.valueOf(cls, raw.trim().toUpperCase(Locale.ROOT)); }
            catch (IllegalArgumentException ignored) { /* fall through */ }
        }
        throw new BadRequestException(field + " must be one of "
            + Arrays.toString(cls.getEnumConstants()) + ".");
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }


    // ---- Phase C+D: safety helpers ----
    /** True when either side blocked the other (viewer null/anon = false). */
    boolean blockedEither(UUID a, UUID b) {
        if (blocks == null || a == null || b == null || a.equals(b)) return false;
        return blocks.existsById_BlockerIdAndId_BlockedId(a, b)
            || blocks.existsById_BlockerIdAndId_BlockedId(b, a);
    }
    boolean mutedBy(UUID viewerId, UUID authorId) {
        return mutes != null && viewerId != null && authorId != null
            && !viewerId.equals(authorId)
            && mutes.existsById_MuterIdAndId_MutedId(viewerId, authorId);
    }
    /** Authors hidden from a viewer's feed/search: blocked either way + muted. */
    public Set<UUID> hiddenAuthorIds(UUID viewerId) {
        Set<UUID> hidden = new HashSet<>();
        if (viewerId == null) return hidden;
        if (blocks != null) {
            blocks.findById_BlockerIdOrderByCreatedAtDesc(viewerId)
                .forEach(b -> hidden.add(b.getId().getBlockedId()));
            blocks.findById_BlockedId(viewerId)
                .forEach(b -> hidden.add(b.getId().getBlockerId()));
        }
        if (mutes != null)
            mutes.findById_MuterIdOrderByCreatedAtDesc(viewerId)
                .forEach(m -> hidden.add(m.getId().getMutedId()));
        hidden.remove(viewerId);
        return hidden;
    }
    /** Suspended/deleted accounts cannot write socially (403). */
    void requireActiveWriter(UUID userId) {
        users.findById(userId).ifPresent(u -> {
            if (!u.isActive())
                throw new org.springframework.security.access.AccessDeniedException(
                    "This account cannot post or interact.");
        });
    }
    private String usernameOf(UUID userId) {
        return users.findById(userId).map(User::getUsername).orElse("someone");
    }
    /** Phase C notification: no self-notify, skipped when the recipient
     *  blocked or muted the actor; preferences respected downstream. */
    void notifySocial(UUID recipientId, UUID actorId, String type, String message,
                      String actionUrl, String relatedType, String relatedId) {
        if (notifications == null || recipientId == null || actorId == null
                || recipientId.equals(actorId)) return;
        if (blockedEither(recipientId, actorId) || mutedBy(recipientId, actorId)) return;
        notifications.notifyOwner(recipientId, actorId, message, message,
            "INFO", "MEDIUM", type, relatedType, relatedId, actionUrl);
    }
    private void notifyMentions(UUID actorId, String body, UUID postId, Set<UUID> alreadyNotified) {
        if (body == null) return;
        for (String name : new LinkedHashSet<>(SocialText.mentions(body))) {
            users.findByUsernameIgnoreCase(name).filter(User::isActive).ifPresent(u -> {
                if (alreadyNotified.contains(u.getId())) return;
                // Only notify when the mentioned user can actually see the post.
                posts.findByIdAndDeletedAtIsNull(postId)
                    .filter(post -> canView(u.getId(), post))
                    .ifPresent(post -> notifySocial(u.getId(), actorId, "SOCIAL_MENTION",
                        "@" + usernameOf(actorId) + " mentioned you",
                        "/p/" + postId, "POST", postId.toString()));
            });
        }
    }

    // ---- Phase C: suggested people ----
    @Transactional(readOnly = true)
    public List<SuggestedPersonDto> suggestedPeople(UUID viewerId, int limit) {
        int lim = Math.max(1, Math.min(20, limit <= 0 ? 8 : limit));
        Set<UUID> followed = new HashSet<>();
        follows.findById_FollowerIdOrderByCreatedAtDesc(viewerId)
            .forEach(f -> followed.add(f.getId().getFolloweeId()));
        Set<UUID> followOfFollow = new HashSet<>();
        for (UUID mid : followed)
            follows.findById_FollowerIdOrderByCreatedAtDesc(mid)
                .forEach(f -> followOfFollow.add(f.getId().getFolloweeId()));
        Map<UUID, String> slugById = new HashMap<>();
        if (interestRepo != null)
            interestRepo.findAll().forEach(i -> slugById.put(i.getId(), i.getSlug()));
        Set<UUID> myInterestIds = new HashSet<>();
        if (userInterests != null)
            userInterests.findById_UserId(viewerId)
                .forEach(r -> myInterestIds.add(r.getId().getInterestId()));
        Set<UUID> hidden = hiddenAuthorIds(viewerId);
        // Candidate pool: follow-of-follow + people sharing an interest.
        Set<UUID> candidateIds = new HashSet<>(followOfFollow);
        Map<UUID, Set<String>> sharedByUser = new HashMap<>();
        if (userInterests != null && !myInterestIds.isEmpty())
            userInterests.findById_InterestIdIn(myInterestIds)
                .forEach(r -> candidateIds.add(r.getId().getUserId()));
        candidateIds.remove(viewerId);
        candidateIds.removeAll(followed);
        candidateIds.removeAll(hidden);
        if (candidateIds.isEmpty()) return List.of();
        if (userInterests != null)
            for (UserInterest r : userInterests.findById_UserIdIn(candidateIds))
                if (myInterestIds.contains(r.getId().getInterestId()))
                    sharedByUser.computeIfAbsent(r.getId().getUserId(), k -> new TreeSet<>())
                        .add(slugById.getOrDefault(r.getId().getInterestId(), ""));
        Map<UUID, AuthorDto> cache = new HashMap<>();
        record Scored(SuggestedPersonDto dto, double score) {}
        return candidateIds.stream()
            .map(id -> users.findById(id).filter(User::isActive).orElse(null))
            .filter(Objects::nonNull)
            .filter(u -> profiles.findByOwnerId(u.getId())
                .map(pf -> pf.getProfileVisibility()
                    != com.raviranjan.os.domain.enums.ProfileVisibility.PRIVATE)
                .orElse(true))
            .map(u -> {
                AuthorDto a = authorDto(u.getId(), cache);
                if (a == null) return null;
                Set<String> shared = sharedByUser.getOrDefault(u.getId(), Set.of());
                boolean fof = followOfFollow.contains(u.getId());
                String reason = !shared.isEmpty() ? "Shared interests"
                    : fof ? "Followed by people you follow" : "Follows you";
                double score = 2.0 * shared.size() + (fof ? 1.0 : 0.0);
                return new Scored(new SuggestedPersonDto(a.username(), a.displayName(),
                    a.avatarUrl(), reason, List.copyOf(shared),
                    follows.countById_FolloweeId(u.getId())), score);
            })
            .filter(Objects::nonNull)
            .sorted(Comparator.comparingDouble(Scored::score).reversed()
                .thenComparing(x -> x.dto().username()))
            .limit(lim).map(Scored::dto).toList();
    }

    // ---- Phase D: block / mute ----
    @Transactional
    public BlockStateDto block(UUID userId, String username) {
        User target = requireUser(username);
        if (target.getId().equals(userId))
            throw new BadRequestException("You cannot block yourself.");
        if (blocks != null && !blocks.existsById_BlockerIdAndId_BlockedId(userId, target.getId()))
            blocks.save(new SocialBlock(new SocialBlock.Id(userId, target.getId())));
        // Blocking removes follow edges both ways.
        follows.deleteById(new SocialFollow.Id(userId, target.getId()));
        follows.deleteById(new SocialFollow.Id(target.getId(), userId));
        return new BlockStateDto(target.getUsername(), true);
    }
    @Transactional
    public BlockStateDto unblock(UUID userId, String username) {
        User target = requireUser(username);
        if (blocks != null) blocks.deleteById(new SocialBlock.Id(userId, target.getId()));
        return new BlockStateDto(target.getUsername(), false);
    }
    @Transactional(readOnly = true)
    public List<AuthorDto> blockedUsers(UUID userId) {
        if (blocks == null) return List.of();
        Map<UUID, AuthorDto> cache = new HashMap<>();
        return blocks.findById_BlockerIdOrderByCreatedAtDesc(userId).stream()
            .map(b -> authorDto(b.getId().getBlockedId(), cache))
            .filter(Objects::nonNull).toList();
    }
    @Transactional
    public MuteStateDto mute(UUID userId, String username) {
        User target = requireUser(username);
        if (target.getId().equals(userId))
            throw new BadRequestException("You cannot mute yourself.");
        if (blockedEither(userId, target.getId()))
            throw new ResourceNotFoundException("User not found");
        if (mutes != null && !mutes.existsById_MuterIdAndId_MutedId(userId, target.getId()))
            mutes.save(new SocialMute(new SocialMute.Id(userId, target.getId())));
        return new MuteStateDto(target.getUsername(), true);
    }
    @Transactional
    public MuteStateDto unmute(UUID userId, String username) {
        User target = requireUser(username);
        if (mutes != null) mutes.deleteById(new SocialMute.Id(userId, target.getId()));
        return new MuteStateDto(target.getUsername(), false);
    }
    @Transactional(readOnly = true)
    public List<AuthorDto> mutedUsers(UUID userId) {
        if (mutes == null) return List.of();
        Map<UUID, AuthorDto> cache = new HashMap<>();
        return mutes.findById_MuterIdOrderByCreatedAtDesc(userId).stream()
            .map(m -> authorDto(m.getId().getMutedId(), cache))
            .filter(Objects::nonNull).toList();
    }

    // ---- Phase D: reports ----
    @Transactional
    public ReportDto report(UUID reporterId, ReportRequest req) {
        requireActiveWriter(reporterId);
        if (req == null) throw new BadRequestException("Report body is required.");
        ReportTargetType targetType = parseEnum(ReportTargetType.class, req.targetType(), "targetType");
        ReportReason reason = parseEnum(ReportReason.class, req.reason(), "reason");
        String details = trimToNull(req.details());
        if (details != null && details.length() > 1000)
            throw new BadRequestException("details must be at most 1000 characters.");
        UUID reportedUserId; UUID postId = null; UUID commentId = null;
        switch (targetType) {
            case POST -> {
                if (req.targetId() == null) throw new BadRequestException("targetId is required.");
                SocialPost post = requireVisible(reporterId, req.targetId());
                postId = post.getId(); reportedUserId = post.getAuthorId();
            }
            case COMMENT -> {
                if (req.targetId() == null) throw new BadRequestException("targetId is required.");
                SocialComment c = comments.findByIdAndDeletedAtIsNull(req.targetId())
                    .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));
                requireVisible(reporterId, c.getPostId());
                if (blockedEither(reporterId, c.getAuthorId()))
                    throw new ResourceNotFoundException("Comment not found");
                commentId = c.getId(); reportedUserId = c.getAuthorId();
            }
            case USER -> {
                User target = requireUser(req.username());
                if (blockedEither(reporterId, target.getId()))
                    throw new ResourceNotFoundException("User not found");
                reportedUserId = target.getId();
            }
            default -> throw new BadRequestException("targetType is invalid.");
        }
        if (reportedUserId.equals(reporterId))
            throw new BadRequestException("You cannot report your own content.");
        if (reports == null) throw new BadRequestException("Reports are not available.");
        Optional<SocialReport> existing = switch (targetType) {
            case POST -> reports.findFirstByReporterIdAndTargetTypeAndPostIdAndStatus(
                reporterId, "POST", postId, "OPEN");
            case COMMENT -> reports.findFirstByReporterIdAndTargetTypeAndCommentIdAndStatus(
                reporterId, "COMMENT", commentId, "OPEN");
            case USER -> reports.findFirstByReporterIdAndTargetTypeAndReportedUserIdAndStatus(
                reporterId, "USER", reportedUserId, "OPEN");
        };
        if (existing.isPresent()) return toReportDto(existing.get(), false);
        SocialReport r = new SocialReport();
        r.setReporterId(reporterId); r.setTargetType(targetType.name());
        r.setPostId(postId); r.setCommentId(commentId);
        r.setReportedUserId(reportedUserId); r.setReason(reason.name());
        r.setDetails(details); r.setStatus("OPEN");
        return toReportDto(reports.save(r), false);
    }
    @Transactional(readOnly = true)
    public List<ReportDto> myReports(UUID reporterId) {
        if (reports == null) return List.of();
        return reports.findByReporterIdOrderByCreatedAtDesc(reporterId).stream()
            .map(r -> toReportDto(r, false)).toList();
    }
    ReportDto toReportDto(SocialReport r, boolean adminView) {
        UUID targetId = "POST".equals(r.getTargetType()) ? r.getPostId()
            : "COMMENT".equals(r.getTargetType()) ? r.getCommentId() : r.getReportedUserId();
        String preview = null;
        if (adminView) {
            if (r.getPostId() != null)
                preview = posts.findById(r.getPostId())
                    .map(post -> truncateText(post.getBody() != null ? post.getBody() : post.getCodeBody()))
                    .orElse(null);
            else if (r.getCommentId() != null)
                preview = comments.findById(r.getCommentId())
                    .map(c -> truncateText(c.getBody())).orElse(null);
        }
        return new ReportDto(r.getId(), r.getTargetType(), targetId,
            usernameOf(r.getReportedUserId()),
            adminView ? usernameOf(r.getReporterId()) : null,
            r.getReason(), adminView ? r.getDetails() : null, preview,
            r.getStatus(), r.getAction(), r.getCreatedAt());
    }
    private static String truncateText(String v) {
        if (v == null) return null;
        String t = v.trim();
        return t.length() > 280 ? t.substring(0, 280) : t;
    }

    // ---- DTO mapping ----
    public List<PostDto> toDtos(List<SocialPost> list, UUID viewerId) {
        Map<UUID, AuthorDto> cache = new HashMap<>();
        Set<UUID> liked = null, saved = null;
        if (viewerId != null && !list.isEmpty()) {
            List<UUID> ids = list.stream().map(SocialPost::getId).toList();
            liked = new HashSet<>();
            for (SocialLike l : likes.findById_UserIdAndId_PostIdIn(viewerId, ids))
                liked.add(l.getId().getPostId());
            saved = new HashSet<>();
            for (SocialSave s : saves.findById_UserIdAndId_PostIdIn(viewerId, ids))
                saved.add(s.getId().getPostId());
        }
        Set<UUID> likedFinal = liked, savedFinal = saved;
        return list.stream().map(p -> toDto(p, viewerId, cache, likedFinal, savedFinal)).toList();
    }

    private PostDto toDto(SocialPost p, UUID viewerId, Map<UUID, AuthorDto> cache,
                          Set<UUID> liked, Set<UUID> saved) {
        boolean likedByMe = viewerId != null && (liked != null
            ? liked.contains(p.getId())
            : likes.existsById_UserIdAndId_PostId(viewerId, p.getId()));
        boolean savedByMe = viewerId != null && (saved != null
            ? saved.contains(p.getId())
            : saves.existsById_UserIdAndId_PostId(viewerId, p.getId()));
        return new PostDto(p.getId(), authorDto(p.getAuthorId(), cache),
            p.getType().name(), p.getBody(), p.getImageUrl(), p.getCodeLanguage(),
            p.getCodeBody(), p.getProjectId(), p.getLinkUrl(), p.getVisibility().name(),
            p.getLikeCount(), p.getCommentCount(), p.getSaveCount(),
            likedByMe, savedByMe, p.getCreatedAt(), p.getUpdatedAt(),
            SocialText.hashtags(p.getBody()), SocialText.mentions(p.getBody()),
            interestSlugsOf(p.getId()));
    }

    private CommentDto toDto(SocialComment c, Map<UUID, AuthorDto> cache) {
        return new CommentDto(c.getId(), c.getPostId(), authorDto(c.getAuthorId(), cache),
            c.getBody(), c.getCreatedAt(), c.getUpdatedAt());
    }

    /** Public author summary; null for a deleted/inactive user (lists skip
     *  them). avatarUrl: uploaded avatar via the public avatar endpoint URL
     *  when SHILP_API_PUBLIC_BASE_URL is set, else an external http(s)
     *  profile URL, else null (never a multi-MB data URL in list payloads). */
    private AuthorDto authorDto(UUID userId, Map<UUID, AuthorDto> cache) {
        if (cache.containsKey(userId)) return cache.get(userId);
        AuthorDto dto = users.findById(userId).filter(User::isActive).map(u -> {
            Profile profile = profiles.findByOwnerId(userId).orElse(null);
            String display = trimToNull(u.getDisplayName());
            if (display == null && profile != null) display = trimToNull(profile.getFullName());
            if (display == null) display = u.getUsername();
            String avatar = null;
            if (userAvatars != null) {
                var row = userAvatars.findByOwnerId(userId);
                if (row.isPresent() && avatarUrlResolver != null)
                    avatar = avatarUrlResolver.publicAvatarUrl(u.getUsername(), row.get().getUpdatedAt());
            }
            if (avatar == null && profile != null) {
                String v = trimToNull(profile.getAvatarUrl());
                if (v != null && (v.startsWith("https://") || v.startsWith("http://"))) avatar = v;
            }
            return new AuthorDto(u.getUsername(), display, avatar);
        }).orElse(null);
        cache.put(userId, dto);
        return dto;
    }
}
