package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.*;
import com.raviranjan.os.domain.enums.SocialEnums.*;
import com.raviranjan.os.dto.social.SocialDtos.*;
import com.raviranjan.os.exception.BadRequestException;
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
 * - IMAGE posts: imageUrl is either an https URL, or a data URL
 *   data:image/(png|jpeg|webp|gif);base64,... whose decoded size is
 *   <= 2MB (same cap as avatar upload) with matching magic bytes.
 *   Anything else (http, javascript:, other MIME, oversize) is a 400.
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
        SocialPost p = new SocialPost();
        p.setAuthorId(authorId);
        apply(p, candidate(null, req), authorId);
        SocialPost saved = posts.save(p);
        syncPostInterests(saved, req.interestSlugs(), true);
        return toDto(saved, authorId, new HashMap<>(), null, null);
    }

    @Transactional(readOnly = true)
    public List<PostDto> myPosts(UUID authorId) {
        return toDtos(posts.findByAuthorIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(authorId), authorId);
    }

    @Transactional
    public PostDto updatePost(UUID authorId, UUID postId, PostRequest req) {
        SocialPost p = ownPost(authorId, postId);
        apply(p, candidate(p, req), authorId);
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
        User target = requireUser(username);
        if (target.getId().equals(followerId))
            throw new BadRequestException("You cannot follow yourself.");
        if (!follows.existsById_FollowerIdAndId_FolloweeId(followerId, target.getId()))
            follows.save(new SocialFollow(new SocialFollow.Id(followerId, target.getId())));
        return followState(followerId, target);
    }

    @Transactional
    public FollowStateDto unfollow(UUID followerId, String username) {
        User target = requireUser(username);
        follows.deleteById(new SocialFollow.Id(followerId, target.getId()));
        return followState(followerId, target);
    }

    @Transactional(readOnly = true)
    public List<AuthorDto> followers(String username) {
        User u = requireUser(username);
        Map<UUID, AuthorDto> cache = new HashMap<>();
        return follows.findById_FolloweeIdOrderByCreatedAtDesc(u.getId()).stream()
            .map(f -> authorDto(f.getId().getFollowerId(), cache))
            .filter(Objects::nonNull).toList();
    }

    @Transactional(readOnly = true)
    public List<AuthorDto> following(String username) {
        User u = requireUser(username);
        Map<UUID, AuthorDto> cache = new HashMap<>();
        return follows.findById_FollowerIdOrderByCreatedAtDesc(u.getId()).stream()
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
        SocialPost p = requireVisible(userId, postId);
        if (!likes.existsById_UserIdAndId_PostId(userId, postId)) {
            likes.save(new SocialLike(new SocialLike.Id(userId, postId)));
            p.setLikeCount(p.getLikeCount() + 1);
            posts.save(p);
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
            .stream().map(c -> toDto(c, cache)).toList();
    }

    @Transactional
    public CommentDto addComment(UUID authorId, UUID postId, CommentRequest req) {
        SocialPost p = requireVisible(authorId, postId);
        SocialComment c = new SocialComment();
        c.setPostId(postId); c.setAuthorId(authorId);
        c.setBody(validCommentBody(req));
        CommentDto dto = toDto(comments.save(c), new HashMap<>());
        p.setCommentCount(p.getCommentCount() + 1);
        posts.save(p);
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
    private void apply(SocialPost p, Candidate c, UUID authorId) {
        String body = trimToNull(c.body());
        if (body != null && body.length() > MAX_BODY)
            throw new BadRequestException("body must be at most " + MAX_BODY + " characters.");
        String imageUrl = null, codeLanguage = null, codeBody = null, linkUrl = null;
        UUID projectId = null;
        switch (c.type()) {
            case TEXT -> {
                if (body == null) throw new BadRequestException("body is required for a TEXT post.");
            }
            case IMAGE -> imageUrl = validImageUrl(c.imageUrl());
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

    static String validImageUrl(String raw) {
        String value = trimToNull(raw);
        if (value == null) throw new BadRequestException("imageUrl is required for an IMAGE post.");
        if (value.startsWith("data:")) {
            String[] mimes = {"image/png", "image/jpeg", "image/webp", "image/gif"};
            for (String mime : mimes) {
                String prefix = "data:" + mime + ";base64,";
                if (!value.startsWith(prefix)) continue;
                byte[] bytes;
                try { bytes = Base64.getDecoder().decode(value.substring(prefix.length())); }
                catch (IllegalArgumentException e) {
                    throw new BadRequestException("imageUrl data URL is not valid base64.");
                }
                if (bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES)
                    throw new BadRequestException("Image must be at most 2MB.");
                if (!magicMatches(mime, bytes))
                    throw new BadRequestException("Image content does not match its declared type.");
                return value;
            }
            throw new BadRequestException(
                "imageUrl data URL must be a PNG, JPEG, WebP or GIF image up to 2MB.");
        }
        return validHttpsUrl(value, "imageUrl");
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
