package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Article;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.ArticleStatus;
import com.raviranjan.os.domain.enums.ProfileVisibility;
import com.raviranjan.os.dto.writing.ArticleResponse;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.mapper.ArticleMapper;
import com.raviranjan.os.repository.ArticleRepository;
import com.raviranjan.os.repository.PortfolioRepository;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Phase 8A public article read by username + slug. Only PUBLISHED,
 * non-deleted articles of an ACTIVE, non-deleted user are visible;
 * a PRIVATE profile (for the article's portfolio when known) or a
 * LOCKED portfolio hides it. Draft/archived, another user's slug,
 * unknown user and unknown slug are all the same 404.
 */
@Service
@Transactional(readOnly = true)
public class PublicArticleService {

    private final UserRepository userRepository;
    private final ArticleRepository articleRepository;
    private final ProfileRepository profileRepository;
    private final PortfolioRepository portfolioRepository;
    private final ArticleMapper articleMapper;

    public PublicArticleService(UserRepository userRepository,
                                ArticleRepository articleRepository,
                                ProfileRepository profileRepository,
                                PortfolioRepository portfolioRepository,
                                ArticleMapper articleMapper) {
        this.userRepository = userRepository;
        this.articleRepository = articleRepository;
        this.profileRepository = profileRepository;
        this.portfolioRepository = portfolioRepository;
        this.articleMapper = articleMapper;
    }

    public ArticleResponse getPublished(String username, String slug) {
        User user = (username == null ? java.util.Optional.<User>empty()
                : userRepository.findByUsernameIgnoreCase(username.trim()))
                .filter(User::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Article not found"));
        Article article = (slug == null ? java.util.Optional.<Article>empty()
                : articleRepository.findByOwnerIdAndSlugIgnoreCaseAndStatusAndDeletedAtIsNull(
                        user.getId(), slug.trim(), ArticleStatus.PUBLISHED))
                .orElseThrow(() -> new ResourceNotFoundException("Article not found"));
        if (article.getPortfolioId() != null
                && portfolioRepository.findById(article.getPortfolioId())
                        .map(p -> p.isLocked() || p.isDeleted()
                                || !user.getId().equals(p.getOwnerId()))
                        .orElse(false)) {
            throw new ResourceNotFoundException("Article not found");
        }
        List<Profile> profiles = profileRepository.findByOwnerIdOrderByCreatedAtAsc(user.getId());
        Profile profile = profiles.stream()
                .filter(p -> article.getPortfolioId() != null
                        && article.getPortfolioId().equals(p.getPortfolioId()))
                .findFirst()
                .orElse(profiles.isEmpty() ? null : profiles.get(0));
        if (profile != null
                && profile.getProfileVisibility() == ProfileVisibility.PRIVATE) {
            throw new ResourceNotFoundException("Article not found");
        }
        ArticleResponse response = articleMapper.toResponse(article);
        response.setAuthorUsername(user.getUsername());
        return response;
    }
}
