package com.raviranjan.os.config;

import com.raviranjan.os.security.CustomUserDetailsService;
import com.raviranjan.os.security.JwtAuthenticationFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.security.web.header.HeaderWriter;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    /**
     * Comma-separated list of allowed browser origins, e.g.
     * https://app.example.com. Defaults to local dev origins only; a wildcard
     * is treated as a misconfiguration and ignored (see corsConfigurationSource).
     * Property path matches application.yml: app.security.cors.allowed-origins
     * (env CORS_ALLOWED_ORIGINS).
     */
    @Value("${app.security.cors.allowed-origins:http://localhost:3000,http://localhost:8080}")
    private String corsAllowedOrigins;

    private final CustomUserDetailsService userDetailsService;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final Environment environment;

    public SecurityConfig(CustomUserDetailsService userDetailsService,
                          JwtAuthenticationFilter jwtAuthenticationFilter,
                          Environment environment) {
        this.userDetailsService = userDetailsService;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.environment = environment;
    }

    private boolean isProd() {
        return java.util.Arrays.asList(environment.getActiveProfiles()).contains("prod");
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(userDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .headers(headers -> headers
                // API responses are JSON/SSE only: nothing may frame or
                // sniff them, and they need no subresource loads at all.
                // The strict CSP is scoped to /api + /actuator because the
                // legacy static pages and Swagger UI served by this app
                // legitimately load their own scripts/styles.
                .addHeaderWriter(apiContentSecurityPolicy())
                .frameOptions(frame -> frame.deny())
                .contentTypeOptions(contentType -> {})
                .referrerPolicy(referrer -> referrer
                        .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                .httpStrictTransportSecurity(hsts -> hsts
                        .includeSubDomains(true)
                        .maxAgeInSeconds(31536000))
                .permissionsPolicy(permissions -> permissions
                        .policy("camera=(), microphone=(), geolocation=(), payment=()")))
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .authorizeHttpRequests(auth -> {
                // Public & static endpoints
                auth.requestMatchers(
                    "/",
                    "/index.html",
                    "/admin",
                    "/admin_cms.html",
                    "/*.js",
                    "/*.css",
                    "/api",
                    "/error",
                    "/favicon.ico",
                    "/api/v1/auth/login",
                    "/api/v1/auth/register",
                    "/api/v1/auth/refresh",
                    "/api/v1/auth/logout",
                    "/api/v1/auth/verify-email",
                    "/api/v1/auth/forgot-password",
                    "/api/v1/auth/reset-password",
                    "/api/v1/auth/request-otp",
                    "/api/v1/auth/reset-credentials"
                ).permitAll();
                // Legacy public reads are GET-only (Phase 6 hardening:
                // previously every method was permitAll on these prefixes).
                auth.requestMatchers(HttpMethod.GET,
                    "/api/projects/**", "/api/skills/**", "/api/articles/**",
                    "/api/research/**", "/api/lab/**", "/api/experiences/**",
                    "/api/education/**", "/api/achievements/**",
                    "/api/certifications/**", "/api/stories/**",
                    "/api/activity/**", "/api/dsa/**", "/api/coding/**",
                    "/api/profile/**", "/api/settings", "/api/ai/**"
                ).permitAll();
                // Legacy public writes: contact intake, analytics track,
                // Ask AI, and the signature-verified GitHub webhook only.
                auth.requestMatchers(HttpMethod.POST,
                    "/api/contact", "/api/analytics/track", "/api/ai/**",
                    "/api/integrations/webhook/**"
                ).permitAll();
                // Phase 4 public portfolio engine: published snapshots,
                // sitemap usernames and per-user contact intake only.
                auth.requestMatchers(HttpMethod.GET, "/api/v1/public/**").permitAll();
                auth.requestMatchers(HttpMethod.POST, "/api/v1/public/b/*/enquiry").permitAll();
                auth.requestMatchers(HttpMethod.POST, "/api/v1/public/u/*/contact",
                        "/api/v1/public/u/*/*/contact").permitAll();
                // Phase 13 public "Ask AI" chat: published snapshots only,
                // rate-limited in MeAiAgentService; unpublished = 404.
                auth.requestMatchers(HttpMethod.POST, "/api/v1/public/u/*/ai/chat").permitAll();
                // Phase 5 analytics beacon: anonymous, allow-listed event
                // types, no IP/user-agent read or stored (see
                // AnalyticsBeaconService); global rate cap in the service.
                auth.requestMatchers(HttpMethod.POST,
                        "/api/v1/public/analytics/beacon").permitAll();
                // Phase 5 public template catalogue: published templates only
                // (enforced in TemplateService); read-only, GET only.
                auth.requestMatchers(HttpMethod.GET, "/api/v1/templates", "/api/v1/templates/*").permitAll();
                // Phase 6 payment webhooks: providers cannot send a JWT;
                // authenticity is the provider signature over the raw body,
                // verified in BillingService before anything is granted.
                auth.requestMatchers(HttpMethod.POST, "/api/v1/billing/webhooks/*").permitAll();
                // Actuator: only health + k8s-style probes are public
                // (details/components are never shown; see application.yml).
                // Everything else under /actuator is super-admin only and
                // most endpoints are not exposed at all.
                auth.requestMatchers("/actuator/health", "/actuator/health/liveness",
                        "/actuator/health/readiness").permitAll();
                auth.requestMatchers("/actuator/**").hasRole("SUPER_ADMIN");
                // OpenAPI/Swagger: disabled entirely in prod
                // (application-prod.yml); admin-only in every other profile.
                auth.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN");
                // Phase 5 super-admin API: SUPER_ADMIN only (a regular USER
                // principal can never carry that role; see UserPrincipal).
                auth.requestMatchers("/api/v1/super-admin/**").hasRole("SUPER_ADMIN");
                // Admin API: a valid admin JWT is always required. There is no
                // kill-switch; debug login problems with logs, not by opening the API.
                auth.requestMatchers("/api/admin/**").hasAnyRole("SUPER_ADMIN", "ADMIN");
                // User-scoped dashboard API: platform users only. The admin
                // account manages legacy content via /api/admin/**.
                auth.requestMatchers("/api/v1/me", "/api/v1/me/**").hasRole("USER");
                // Default-deny: anything not explicitly public above needs authentication.
                auth.anyRequest().authenticated();
            });

        http.authenticationProvider(authenticationProvider());
        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = java.util.Arrays.stream(corsAllowedOrigins.split(","))
                .map(String::trim).filter(o -> !o.isEmpty()).toList();
        boolean wildcard = origins.isEmpty() || origins.contains("*");
        if (wildcard) {
            if (isProd()) {
                // Fail fast: a wildcard/blank CORS allowlist in prod is a
                // misconfiguration, not something to silently paper over.
                throw new IllegalStateException(
                        "CORS_ALLOWED_ORIGINS must list explicit origins in prod "
                                + "(wildcard/blank is refused)");
            }
            // Never reflect any origin: fall back to local dev origins and make
            // the operator configure CORS_ALLOWED_ORIGINS explicitly for prod.
            log.warn("CORS allowed-origins is wildcard/blank outside prod; "
                    + "falling back to local dev origins");
            origins = List.of("http://localhost:3000", "http://localhost:8080");
        }
        configuration.setAllowedOriginPatterns(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        configuration.setAllowedHeaders(List.of(
                "Authorization", "Content-Type", "Accept", "X-Browser-Hash", "X-Browser-Signal",
                "X-Admin-Token", "Idempotency-Key"));
        configuration.setMaxAge(3600L);
        // Auth uses a Bearer header, not cookies, so credentials are only needed for an explicit origin list.
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    /** Strict CSP for JSON/SSE API + actuator responses only. */
    private HeaderWriter apiContentSecurityPolicy() {
        return (request, response) -> {
            String path = request.getRequestURI();
            if (path != null && (path.startsWith("/api/") || path.startsWith("/actuator"))) {
                response.setHeader("Content-Security-Policy",
                        "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'");
            }
        };
    }
}
