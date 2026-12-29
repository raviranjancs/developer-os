package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Article;
import com.raviranjan.os.domain.entity.ArticleTag;
import com.raviranjan.os.domain.entity.ContributionStory;
import com.raviranjan.os.domain.entity.DsaNote;
import com.raviranjan.os.domain.entity.DsaProblem;
import com.raviranjan.os.domain.entity.IntegrationAccount;
import com.raviranjan.os.domain.entity.LabExperiment;
import com.raviranjan.os.domain.entity.Research;
import com.raviranjan.os.domain.enums.ArticleStatus;
import com.raviranjan.os.domain.enums.LabStatus;
import com.raviranjan.os.domain.enums.ProviderType;
import com.raviranjan.os.domain.enums.ResearchStatus;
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
import com.raviranjan.os.repository.ArticleTagRepository;
import com.raviranjan.os.repository.ContributionStoryRepository;
import com.raviranjan.os.repository.DsaNoteRepository;
import com.raviranjan.os.repository.DsaProblemRepository;
import com.raviranjan.os.repository.IntegrationAccountRepository;
import com.raviranjan.os.repository.LabExperimentRepository;
import com.raviranjan.os.repository.ResearchRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Phase 10 dashboard modules: owner-scoped CRUD for articles (Writing),
 * lab experiments, research, DSA problems + notes, contribution stories
 * and coding-platform integrations (GitHub / LeetCode / GFG). The owner
 * id always comes from the authenticated principal; every query is
 * scoped by it, and another user's row is indistinguishable from a
 * missing one (404, never 403), matching {@link MeContentService}.
 *
 * PUT is a full replacement of editable fields. Slugs are auto-generated
 * from the title when blank; article/lab/research slugs are globally
 * unique in the legacy schema, so they are suffixed (-2, -3, ...) until
 * globally free, which also guarantees per-owner uniqueness and keeps
 * legacy slug lookups unambiguous. Integration credentials are never
 * read or written here.
 */
@Service
@Transactional
public class MeModulesService {

    private final ArticleRepository articleRepository;
    private final ArticleTagRepository articleTagRepository;
    private final LabExperimentRepository labRepository;
    private final ResearchRepository researchRepository;
    private final DsaProblemRepository dsaProblemRepository;
    private final DsaNoteRepository dsaNoteRepository;
    private final ContributionStoryRepository storyRepository;
    private final IntegrationAccountRepository integrationRepository;

    @Autowired
    public MeModulesService(ArticleRepository articleRepository,
                            ArticleTagRepository articleTagRepository,
                            LabExperimentRepository labRepository,
                            ResearchRepository researchRepository,
                            DsaProblemRepository dsaProblemRepository,
                            DsaNoteRepository dsaNoteRepository,
                            ContributionStoryRepository storyRepository,
                            IntegrationAccountRepository integrationRepository) {
        this.articleRepository = articleRepository;
        this.articleTagRepository = articleTagRepository;
        this.labRepository = labRepository;
        this.researchRepository = researchRepository;
        this.dsaProblemRepository = dsaProblemRepository;
        this.dsaNoteRepository = dsaNoteRepository;
        this.storyRepository = storyRepository;
        this.integrationRepository = integrationRepository;
    }

    /** Pre-Phase-8A wiring (tests); article tags are read-only there. */
    public MeModulesService(ArticleRepository articleRepository,
                            LabExperimentRepository labRepository,
                            ResearchRepository researchRepository,
                            DsaProblemRepository dsaProblemRepository,
                            DsaNoteRepository dsaNoteRepository,
                            ContributionStoryRepository storyRepository,
                            IntegrationAccountRepository integrationRepository) {
        this(articleRepository, null, labRepository, researchRepository,
                dsaProblemRepository, dsaNoteRepository, storyRepository,
                integrationRepository);
    }

    // ------------------------------------------------------------------
    // Articles (Writing)
    // ------------------------------------------------------------------

    public List<MeArticleDto> listArticles(UUID ownerId) {
        return PortfolioContext.filter(ownerId, articleRepository.findByOwnerIdAndDeletedAtIsNullOrderByCreatedAtDesc(ownerId))
                .stream().map(this::toDto).toList();
    }

    public MeArticleDto getArticle(UUID ownerId, UUID id) {
        return toDto(ownedArticle(ownerId, id));
    }

    @CacheEvict(value = "articles", allEntries = true)
    public MeArticleDto createArticle(UUID ownerId, MeArticleDto dto) {
        Article article = new Article();
        PortfolioContext.requireWritable(ownerId);
        article.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, article);
        apply(dto, article);
        return toDto(articleRepository.save(article));
    }

    @CacheEvict(value = "articles", allEntries = true)
    public MeArticleDto updateArticle(UUID ownerId, UUID id, MeArticleDto dto) {
        PortfolioContext.requireWritable(ownerId);
        Article article = ownedArticle(ownerId, id);
        apply(dto, article);
        return toDto(articleRepository.save(article));
    }

    @CacheEvict(value = "articles", allEntries = true)
    public void deleteArticle(UUID ownerId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        // Soft delete, like owner projects: the row (and its globally
        // unique slug) stays reserved, it just leaves every owner/public
        // query, which all filter deletedAt IS NULL.
        Article article = ownedArticle(ownerId, id);
        article.setDeletedAt(Instant.now());
        articleRepository.save(article);
    }

    private Article ownedArticle(UUID ownerId, UUID id) {
        return PortfolioContext.requireInScope(ownerId, articleRepository.findByIdAndOwnerIdAndDeletedAtIsNull(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Article not found")), "Article");
    }

    private void apply(MeArticleDto dto, Article a) {
        String title = requireText(dto.title(), "Title");
        a.setTitle(title);
        a.setSlug(uniqueSlug(dto.slug(), title, "article",
                slug -> a.getId() == null
                        ? articleRepository.existsBySlug(slug)
                        : articleRepository.existsBySlugAndIdNot(slug, a.getId())));
        a.setSummary(blankToNull(dto.summary()));
        a.setContent(dto.content() == null ? "" : dto.content());
        a.setCoverImageUrl(blankToNull(dto.coverImageUrl()));
        ArticleStatus status = parseStatus(dto.status(), ArticleStatus.class, ArticleStatus.DRAFT);
        a.setStatus(status);
        Instant publishedAt = dto.publishedAt() != null ? dto.publishedAt() : a.getPublishedAt();
        if (status == ArticleStatus.PUBLISHED && publishedAt == null) {
            publishedAt = Instant.now();
        }
        a.setPublishedAt(publishedAt);
        a.setReadingTimeMinutes(dto.readingTimeMinutes() != null
                ? checkedNonNegative(dto.readingTimeMinutes(), "Reading time")
                : estimateReadingTime(a.getContent()));
        applyTags(dto, a);
    }

    /**
     * Phase 8A tags via the article payload: null = unchanged (older
     * clients cannot wipe tags), [] = clear, otherwise full replacement
     * with get-or-create by slug. Tag rows are global (legacy schema);
     * only the article->tag mapping is owner-scoped, via the article.
     */
    private void applyTags(MeArticleDto dto, Article a) {
        if (dto.tags() == null) return;
        java.util.Map<String, String> bySlug = new java.util.LinkedHashMap<>();
        for (String raw : dto.tags()) {
            String name = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
            if (name.isEmpty()) continue;
            if (name.length() > 50) {
                throw new BadRequestException("Tag '" + name + "' is longer than 50 characters");
            }
            String slug = slugify(name, "");
            if (slug.isEmpty()) {
                throw new BadRequestException("Tag '" + name + "' must contain letters or digits");
            }
            bySlug.putIfAbsent(slug, name);
        }
        if (bySlug.size() > 10) {
            throw new BadRequestException("An article can have at most 10 tags");
        }
        if (bySlug.isEmpty()) {
            a.setTags(new java.util.HashSet<>());
            return;
        }
        if (articleTagRepository == null) {
            throw new BadRequestException("Article tags are unavailable");
        }
        java.util.Map<String, ArticleTag> existing = new java.util.HashMap<>();
        for (ArticleTag tag : articleTagRepository.findBySlugIn(bySlug.keySet())) {
            existing.put(tag.getSlug(), tag);
        }
        java.util.Set<ArticleTag> tags = new java.util.HashSet<>();
        bySlug.forEach((slug, name) -> tags.add(existing.computeIfAbsent(slug, s -> {
            ArticleTag tag = new ArticleTag();
            tag.setName(name);
            tag.setSlug(s);
            return articleTagRepository.save(tag);
        })));
        a.setTags(tags);
    }

    private MeArticleDto toDto(Article a) {
        return new MeArticleDto(a.getId(), a.getSlug(), a.getTitle(), a.getSummary(),
                a.getContent(), a.getCoverImageUrl(),
                a.getStatus() != null ? a.getStatus().name() : null,
                a.getPublishedAt(), a.getReadingTimeMinutes(),
                a.getTags() == null ? List.of()
                        : a.getTags().stream().map(ArticleTag::getName)
                                .sorted(String.CASE_INSENSITIVE_ORDER).toList());
    }

    // ------------------------------------------------------------------
    // Lab experiments
    // ------------------------------------------------------------------

    public List<MeLabDto> listLab(UUID ownerId) {
        return PortfolioContext.filter(ownerId, labRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId))
                .stream().map(this::toDto).toList();
    }

    public MeLabDto getLab(UUID ownerId, UUID id) {
        return toDto(ownedLab(ownerId, id));
    }

    public MeLabDto createLab(UUID ownerId, MeLabDto dto) {
        LabExperiment lab = new LabExperiment();
        PortfolioContext.requireWritable(ownerId);
        lab.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, lab);
        apply(dto, lab);
        return toDto(labRepository.save(lab));
    }

    public MeLabDto updateLab(UUID ownerId, UUID id, MeLabDto dto) {
        PortfolioContext.requireWritable(ownerId);
        LabExperiment lab = ownedLab(ownerId, id);
        apply(dto, lab);
        return toDto(labRepository.save(lab));
    }

    public void deleteLab(UUID ownerId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        labRepository.delete(ownedLab(ownerId, id));
    }

    private LabExperiment ownedLab(UUID ownerId, UUID id) {
        return PortfolioContext.requireInScope(ownerId, labRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Lab experiment not found")), "Lab experiment");
    }

    private void apply(MeLabDto dto, LabExperiment e) {
        String title = requireText(dto.title(), "Title");
        e.setTitle(title);
        e.setSlug(uniqueSlug(dto.slug(), title, "experiment",
                slug -> e.getId() == null
                        ? labRepository.existsBySlug(slug)
                        : labRepository.existsBySlugAndIdNot(slug, e.getId())));
        e.setObjective(textOrEmpty(dto.objective()));
        e.setDescription(textOrEmpty(dto.description()));
        e.setTechnologies(blankToNull(dto.technologies()));
        e.setStatus(parseStatus(dto.status(), LabStatus.class, LabStatus.ACTIVE));
        int progress = dto.progress() != null ? dto.progress() : 0;
        if (progress < 0 || progress > 100) {
            throw new BadRequestException("Progress must be between 0 and 100");
        }
        e.setProgress(progress);
        e.setResults(blankToNull(dto.results()));
        e.setGithubUrl(blankToNull(dto.githubUrl()));
        e.setDemoUrl(blankToNull(dto.demoUrl()));
        e.setLessonsLearned(blankToNull(dto.lessonsLearned()));
        e.setConductedAt(dto.conductedAt());
    }

    private MeLabDto toDto(LabExperiment e) {
        return new MeLabDto(e.getId(), e.getSlug(), e.getTitle(), e.getObjective(),
                e.getDescription(), e.getTechnologies(),
                e.getStatus() != null ? e.getStatus().name() : null,
                e.getProgress(), e.getResults(), e.getGithubUrl(), e.getDemoUrl(),
                e.getLessonsLearned(), e.getConductedAt());
    }

    // ------------------------------------------------------------------
    // Research
    // ------------------------------------------------------------------

    public List<MeResearchDto> listResearch(UUID ownerId) {
        return PortfolioContext.filter(ownerId, researchRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId))
                .stream().map(this::toDto).toList();
    }

    public MeResearchDto getResearch(UUID ownerId, UUID id) {
        return toDto(ownedResearch(ownerId, id));
    }

    public MeResearchDto createResearch(UUID ownerId, MeResearchDto dto) {
        Research research = new Research();
        PortfolioContext.requireWritable(ownerId);
        research.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, research);
        apply(dto, research);
        return toDto(researchRepository.save(research));
    }

    public MeResearchDto updateResearch(UUID ownerId, UUID id, MeResearchDto dto) {
        PortfolioContext.requireWritable(ownerId);
        Research research = ownedResearch(ownerId, id);
        apply(dto, research);
        return toDto(researchRepository.save(research));
    }

    public void deleteResearch(UUID ownerId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        researchRepository.delete(ownedResearch(ownerId, id));
    }

    private Research ownedResearch(UUID ownerId, UUID id) {
        return PortfolioContext.requireInScope(ownerId, researchRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Research not found")), "Research");
    }

    private void apply(MeResearchDto dto, Research r) {
        String title = requireText(dto.title(), "Title");
        r.setTitle(title);
        r.setSlug(uniqueSlug(dto.slug(), title, "research",
                slug -> r.getId() == null
                        ? researchRepository.existsBySlug(slug)
                        : researchRepository.existsBySlugAndIdNot(slug, r.getId())));
        r.setAbstractText(textOrEmpty(dto.abstractText()));
        r.setAuthors(textOrEmpty(dto.authors()));
        r.setStatus(parseStatus(dto.status(), ResearchStatus.class, ResearchStatus.IN_PROGRESS));
        r.setPublication(blankToNull(dto.publication()));
        r.setDoi(blankToNull(dto.doi()));
        r.setPdfUrl(blankToNull(dto.pdfUrl()));
        r.setGithubUrl(blankToNull(dto.githubUrl()));
        r.setMethodology(blankToNull(dto.methodology()));
        r.setResults(blankToNull(dto.results()));
        r.setPublishedDate(dto.publishedDate());
    }

    private MeResearchDto toDto(Research r) {
        return new MeResearchDto(r.getId(), r.getSlug(), r.getTitle(), r.getAbstractText(),
                r.getAuthors(), r.getStatus() != null ? r.getStatus().name() : null,
                r.getPublication(), r.getDoi(), r.getPdfUrl(), r.getGithubUrl(),
                r.getMethodology(), r.getResults(), r.getPublishedDate());
    }

    // ------------------------------------------------------------------
    // DSA problems
    // ------------------------------------------------------------------

    public List<MeDsaProblemDto> listDsaProblems(UUID ownerId) {
        return PortfolioContext.filter(ownerId, dsaProblemRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId))
                .stream().map(this::toDto).toList();
    }

    public MeDsaProblemDto getDsaProblem(UUID ownerId, UUID id) {
        return toDto(ownedDsaProblem(ownerId, id));
    }

    public MeDsaProblemDto createDsaProblem(UUID ownerId, MeDsaProblemDto dto) {
        DsaProblem problem = new DsaProblem();
        PortfolioContext.requireWritable(ownerId);
        problem.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, problem);
        apply(dto, problem);
        return toDto(dsaProblemRepository.save(problem));
    }

    public MeDsaProblemDto updateDsaProblem(UUID ownerId, UUID id, MeDsaProblemDto dto) {
        PortfolioContext.requireWritable(ownerId);
        DsaProblem problem = ownedDsaProblem(ownerId, id);
        apply(dto, problem);
        return toDto(dsaProblemRepository.save(problem));
    }

    public void deleteDsaProblem(UUID ownerId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        DsaProblem problem = ownedDsaProblem(ownerId, id);
        // Notes reference the problem; remove the owner's notes first so
        // the foreign key cannot block deletion.
        dsaNoteRepository.deleteAll(dsaNoteRepository.findByProblemIdAndOwnerId(id, ownerId));
        dsaProblemRepository.delete(problem);
    }

    private DsaProblem ownedDsaProblem(UUID ownerId, UUID id) {
        return PortfolioContext.requireInScope(ownerId, dsaProblemRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("DSA problem not found")), "DSA problem");
    }

    private void apply(MeDsaProblemDto dto, DsaProblem p) {
        String title = requireText(dto.title(), "Title");
        p.setTitle(title);
        p.setPlatform(textOrEmpty(dto.platform()).toUpperCase(Locale.ROOT));
        p.setExternalId(blankToNull(dto.externalId()));
        p.setSlug(slugify(notBlank(dto.slug()) ? dto.slug() : title, "problem"));
        p.setDifficulty(textOrEmpty(dto.difficulty()).toUpperCase(Locale.ROOT));
        p.setProblemUrl(blankToNull(dto.problemUrl()));
    }

    private MeDsaProblemDto toDto(DsaProblem p) {
        return new MeDsaProblemDto(p.getId(), p.getPlatform(), p.getExternalId(),
                p.getTitle(), p.getSlug(), p.getDifficulty(), p.getProblemUrl());
    }

    // ------------------------------------------------------------------
    // DSA notes (problem must belong to the caller)
    // ------------------------------------------------------------------

    public List<MeDsaNoteDto> listDsaNotes(UUID ownerId) {
        return PortfolioContext.filter(ownerId, dsaNoteRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId))
                .stream().map(this::toDto).toList();
    }

    public MeDsaNoteDto getDsaNote(UUID ownerId, UUID id) {
        return toDto(ownedDsaNote(ownerId, id));
    }

    public MeDsaNoteDto createDsaNote(UUID ownerId, MeDsaNoteDto dto) {
        DsaNote note = new DsaNote();
        PortfolioContext.requireWritable(ownerId);
        note.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, note);
        apply(ownerId, dto, note);
        return toDto(dsaNoteRepository.save(note));
    }

    public MeDsaNoteDto updateDsaNote(UUID ownerId, UUID id, MeDsaNoteDto dto) {
        PortfolioContext.requireWritable(ownerId);
        DsaNote note = ownedDsaNote(ownerId, id);
        apply(ownerId, dto, note);
        return toDto(dsaNoteRepository.save(note));
    }

    public void deleteDsaNote(UUID ownerId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        dsaNoteRepository.delete(ownedDsaNote(ownerId, id));
    }

    private DsaNote ownedDsaNote(UUID ownerId, UUID id) {
        return PortfolioContext.requireInScope(ownerId, dsaNoteRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("DSA note not found")), "DSA note");
    }

    private void apply(UUID ownerId, MeDsaNoteDto dto, DsaNote note) {
        if (dto.problemId() == null) {
            throw new BadRequestException("Problem is required");
        }
        // Another user's (or a missing) problem is a 404, so notes can
        // never attach to someone else's problem.
        note.setProblem(ownedDsaProblem(ownerId, dto.problemId()));
        note.setPattern(blankToNull(dto.pattern()));
        note.setTimeComplexity(blankToNull(dto.timeComplexity()));
        note.setSpaceComplexity(blankToNull(dto.spaceComplexity()));
        note.setSolutionCode(blankToNull(dto.solutionCode()));
        note.setExplanation(blankToNull(dto.explanation()));
    }

    private MeDsaNoteDto toDto(DsaNote n) {
        return new MeDsaNoteDto(n.getId(),
                n.getProblem() != null ? n.getProblem().getId() : null,
                n.getPattern(), n.getTimeComplexity(), n.getSpaceComplexity(),
                n.getSolutionCode(), n.getExplanation());
    }

    // ------------------------------------------------------------------
    // Contribution stories
    // ------------------------------------------------------------------

    public List<MeStoryDto> listStories(UUID ownerId) {
        return PortfolioContext.filter(ownerId, storyRepository.findByOwnerIdOrderByContributionDateDescCreatedAtDesc(ownerId))
                .stream().map(this::toDto).toList();
    }

    public MeStoryDto getStory(UUID ownerId, UUID id) {
        return toDto(ownedStory(ownerId, id));
    }

    public MeStoryDto createStory(UUID ownerId, MeStoryDto dto) {
        ContributionStory story = new ContributionStory();
        PortfolioContext.requireWritable(ownerId);
        story.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, story);
        apply(dto, story);
        return toDto(storyRepository.save(story));
    }

    public MeStoryDto updateStory(UUID ownerId, UUID id, MeStoryDto dto) {
        PortfolioContext.requireWritable(ownerId);
        ContributionStory story = ownedStory(ownerId, id);
        apply(dto, story);
        return toDto(storyRepository.save(story));
    }

    public void deleteStory(UUID ownerId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        storyRepository.delete(ownedStory(ownerId, id));
    }

    private ContributionStory ownedStory(UUID ownerId, UUID id) {
        return PortfolioContext.requireInScope(ownerId, storyRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Story not found")), "Story");
    }

    private void apply(MeStoryDto dto, ContributionStory s) {
        s.setRepository(textOrEmpty(dto.repository()));
        s.setTitle(requireText(dto.title(), "Title"));
        s.setWhatIContributed(textOrEmpty(dto.whatIContributed()));
        s.setWhyIContributed(blankToNull(dto.whyIContributed()));
        s.setProblem(textOrEmpty(dto.problem()));
        s.setWhatILearned(blankToNull(dto.whatILearned()));
        s.setImpact(blankToNull(dto.impact()));
        s.setTechnologies(blankToNull(dto.technologies()));
        s.setContributionDate(dto.contributionDate() != null
                ? dto.contributionDate() : LocalDate.now());
        s.setPrUrl(blankToNull(dto.prUrl()));
        s.setIssueUrl(blankToNull(dto.issueUrl()));
    }

    private MeStoryDto toDto(ContributionStory s) {
        return new MeStoryDto(s.getId(), s.getRepository(), s.getTitle(),
                s.getWhatIContributed(), s.getWhyIContributed(), s.getProblem(),
                s.getWhatILearned(), s.getImpact(), s.getTechnologies(),
                s.getContributionDate(), s.getPrUrl(), s.getIssueUrl());
    }

    // ------------------------------------------------------------------
    // Integrations (GitHub / LeetCode / GFG only, no credentials)
    // ------------------------------------------------------------------

    public List<MeIntegrationDto> listIntegrations(UUID ownerId) {
        return integrationRepository.findByOwnerIdOrderByProviderAsc(ownerId).stream()
                .filter(a -> IntegrationProfileUrls.isUserConnectable(a.getProvider()))
                .map(this::toDto).toList();
    }

    public MeIntegrationDto upsertIntegration(UUID ownerId, String provider,
                                              MeIntegrationDto.UpsertRequest request) {
        ProviderType type = parseProvider(provider);
        String identifier = normalizeIdentifier(
                requireText(request == null ? null : request.accountIdentifier(),
                        "Account identifier"));
        IntegrationAccount account = integrationRepository
                .findByOwnerIdAndProvider(ownerId, type)
                .orElseGet(() -> {
                    IntegrationAccount created = new IntegrationAccount();
                    created.setOwnerId(ownerId);
                    created.setProvider(type);
                    return created;
                });
        account.setAccountIdentifier(identifier);
        account.setEnabled(request.enabled() == null || request.enabled());
        // credentialsEncrypted is deliberately untouched: this API neither
        // accepts nor returns credentials.
        return toDto(integrationRepository.save(account));
    }

    public void deleteIntegration(UUID ownerId, String provider) {
        PortfolioContext.requireWritable(ownerId);
        ProviderType type = parseProvider(provider);
        IntegrationAccount account = integrationRepository
                .findByOwnerIdAndProvider(ownerId, type)
                .orElseThrow(() -> new ResourceNotFoundException("Integration not found"));
        integrationRepository.delete(account);
    }

    private ProviderType parseProvider(String provider) {
        ProviderType type;
        try {
            type = ProviderType.valueOf(
                    provider == null ? "" : provider.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Provider must be one of GITHUB, LEETCODE, GFG");
        }
        if (!IntegrationProfileUrls.isUserConnectable(type)) {
            throw new BadRequestException("Provider must be one of GITHUB, LEETCODE, GFG");
        }
        return type;
    }

    /** Accept a bare handle, an @handle, or a pasted profile URL. */
    private String normalizeIdentifier(String value) {
        String id = value.trim();
        if (id.contains("://")) {
            id = id.replaceAll("/+$", "");
            int slash = id.lastIndexOf('/');
            if (slash >= 0 && slash + 1 < id.length()) id = id.substring(slash + 1);
        }
        if (id.startsWith("@")) id = id.substring(1);
        if (id.isBlank() || id.contains("/") || id.contains(" ")) {
            throw new BadRequestException("Account identifier must be a username/handle");
        }
        return id;
    }

    private MeIntegrationDto toDto(IntegrationAccount a) {
        return new MeIntegrationDto(a.getId(),
                a.getProvider() != null ? a.getProvider().name() : null,
                a.getAccountIdentifier(), a.isEnabled(),
                IntegrationProfileUrls.profileUrl(a.getProvider(), a.getAccountIdentifier()),
                a.getLastSyncAt());
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private <E extends Enum<E>> E parseStatus(String value, Class<E> type, E fallback) {
        if (!notBlank(value)) return fallback;
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid status '" + value.trim() + "'");
        }
    }

    /**
     * Slug from the supplied value or the title, suffixed until free.
     * {@code taken} must exclude the row being updated.
     */
    private String uniqueSlug(String supplied, String title, String fallback,
                              Predicate<String> taken) {
        String base = slugify(notBlank(supplied) ? supplied : title, fallback);
        if (!taken.test(base)) return base;
        int counter = 2;
        String candidate;
        do {
            candidate = base + "-" + counter++;
        } while (taken.test(candidate));
        return candidate;
    }

    private String slugify(String value, String fallback) {
        String slug = value == null ? "" : value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.isBlank()) slug = fallback;
        // Leave room for a uniqueness suffix within the 150-char column.
        if (slug.length() > 140) slug = slug.substring(0, 140).replaceAll("-+$", "");
        return slug;
    }

    private int estimateReadingTime(String content) {
        if (content == null || content.isBlank()) return 1;
        int words = content.trim().split("\\s+").length;
        return Math.max(1, (int) Math.ceil(words / 200.0));
    }

    private int checkedNonNegative(int value, String label) {
        if (value < 0) throw new BadRequestException(label + " cannot be negative");
        return value;
    }

    private String requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException(label + " is required");
        }
        return value.trim();
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** For NOT NULL columns the dashboard may legitimately leave blank. */
    private String textOrEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
