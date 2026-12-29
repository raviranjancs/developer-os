package com.raviranjan.os.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ErrorResponse;
import com.raviranjan.os.exception.PortfolioLimitException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.PortfolioContext;
import com.raviranjan.os.service.PortfolioScopeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Set;
import java.util.UUID;

/**
 * VEYRA Phase 4: resolves {@code X-Portfolio-Id} on /api/v1/me content
 * APIs (absent = default portfolio), validates ownership (cross-user
 * = 404), reconciles downgrade locks, blocks writes to LOCKED
 * portfolios with 403 PREMIUM_REQUIRED (reads stay allowed), and
 * publishes the scope via {@link PortfolioContext} for services.
 * Account-level areas (billing, inbox, notifications, integrations,
 * portfolio management itself, ...) are intentionally not scoped.
 */
@Configuration
public class PortfolioScopeInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    public static final String HEADER = "X-Portfolio-Id";

    private static final Set<String> CONTENT_SEGMENTS = Set.of(
            "profile", "projects", "experiences", "education", "skills",
            "achievements", "certifications", "social-links", "articles",
            "lab", "research", "dsa-problems", "dsa-notes", "stories",
            "homepage-sections", "site-settings", "ai-config", "resume-preferences");

    private final org.springframework.beans.factory.ObjectProvider<PortfolioScopeService> scopeService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PortfolioScopeInterceptor(
            org.springframework.beans.factory.ObjectProvider<PortfolioScopeService> scopeService) {
        this.scopeService = scopeService;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/v1/me/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {
        PortfolioContext.clear();
        String segment = segment(request.getRequestURI());
        if (segment == null || !CONTENT_SEGMENTS.contains(segment)) return true;
        UUID ownerId = ownerId();
        if (ownerId == null) return true; // security layer rejects unauthenticated
        PortfolioScopeService resolver = scopeService.getIfAvailable();
        if (resolver == null) return true; // @WebMvcTest slices without services
        boolean write = !"GET".equalsIgnoreCase(request.getMethod())
                && !"HEAD".equalsIgnoreCase(request.getMethod())
                && !"OPTIONS".equalsIgnoreCase(request.getMethod());
        try {
            PortfolioContext.Scope scope =
                    resolver.resolve(ownerId, request.getHeader(HEADER), write);
            PortfolioContext.set(scope);
            if (write) PortfolioContext.requireWritable(ownerId);
            return true;
        } catch (ResourceNotFoundException e) {
            return fail(response, HttpStatus.NOT_FOUND, e.getMessage(), request, null);
        } catch (PortfolioLimitException e) {
            return fail(response, HttpStatus.FORBIDDEN, e.getMessage(), request, e.getCode());
        } catch (BadRequestException e) {
            return fail(response, HttpStatus.BAD_REQUEST, e.getMessage(), request, null);
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        PortfolioContext.clear();
    }

    private boolean fail(HttpServletResponse response, HttpStatus status, String message,
                         HttpServletRequest request, String code) throws Exception {
        PortfolioContext.clear();
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ErrorResponse body = code == null
                ? new ErrorResponse(status.value(), status.getReasonPhrase(), message,
                        request.getRequestURI())
                : new ErrorResponse(status.value(), status.getReasonPhrase(), message,
                        request.getRequestURI(), code);
        objectMapper.writeValue(response.getWriter(), body);
        return false;
    }

    private static String segment(String uri) {
        String prefix = "/api/v1/me/";
        if (uri == null || !uri.startsWith(prefix)) return null;
        String rest = uri.substring(prefix.length());
        int slash = rest.indexOf('/');
        return slash < 0 ? rest : rest.substring(0, slash);
    }

    private static UUID ownerId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal
                && !principal.isAdmin()) {
            return principal.getId();
        }
        return null;
    }
}
